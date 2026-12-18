package com.zval.lineups.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.zval.lineups.model.MediaWarning
import java.io.File
import java.io.FileOutputStream

data class ImportedClipResult(
    val clipFile: File,
    val aimFile: File,
    val durationMs: Long,
    val warnings: List<MediaWarning>,
)

data class StorageStats(
    val totalBytes: Long,
    val lineupDirCount: Int,
    val orphanDirs: List<File>,
)

/**
 * Zero-transcode private media storage manager (filesDir/media/<uuid>/).
 * Pure File helpers can be unit-tested on JVM without Android runtime.
 */
class MediaStorageManager(
    val mediaRoot: File,
) {
    constructor(context: Context) : this(File(context.filesDir, "media"))

    fun lineupDir(uuid: String): File = File(mediaRoot, uuid)

    fun mediaFile(uuid: String, fileName: String): File = File(lineupDir(uuid), fileName)

    fun deleteLineupMedia(uuid: String): Boolean {
        val dir = lineupDir(uuid)
        return if (dir.exists()) dir.deleteRecursively() else true
    }

    /**
     * Atomically assemble the final media directory for [targetUuid] from [sourceFiles]
     * (each pair maps source File -> destination file name inside targetUuid/) and swap via
     * [replaceDirSafely], ensuring edit drafts never mutate live media until Save and stale
     * removed slots are pruned.
     */
    fun commitLineupMedia(targetUuid: String, sourceFiles: List<Pair<File, String>>) {
        val staging = File(mediaRoot.parentFile ?: mediaRoot, ".staging_commit_$targetUuid")
        if (staging.exists()) staging.deleteRecursively()
        staging.mkdirs()
        try {
            for ((src, destName) in sourceFiles) {
                if (!src.exists()) continue
                val dest = File(staging, destName)
                src.inputStream().use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output, bufferSize = 65536) }
                }
            }
            replaceDirSafely(lineupDir(targetUuid), staging)
        } catch (t: Throwable) {
            staging.deleteRecursively()
            throw t
        }
    }

    fun inspectStorage(knownUuids: Set<String>): StorageStats {
        if (!mediaRoot.exists()) {
            return StorageStats(totalBytes = 0L, lineupDirCount = 0, orphanDirs = emptyList())
        }
        val children = mediaRoot.listFiles()?.filter { it.isDirectory } ?: emptyList()
        val orphans = children.filter { it.name !in knownUuids && !it.name.endsWith(".bak") }
        val totalBytes = mediaRoot.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return StorageStats(
            totalBytes = totalBytes,
            lineupDirCount = children.size - orphans.size,
            orphanDirs = orphans,
        )
    }

    fun cleanOrphanMedia(knownUuids: Set<String>): Int {
        val stats = inspectStorage(knownUuids)
        var cleaned = 0
        for (dir in stats.orphanDirs) {
            if (dir.deleteRecursively()) cleaned++
        }
        // Also remove any leftover .bak directories from interrupted replaces
        mediaRoot.listFiles()?.filter { it.isDirectory && it.name.endsWith(".bak") }?.forEach {
            it.deleteRecursively()
        }
        return cleaned
    }

    /**
     * Zero-transcode copy of user-trimmed gallery clip + single aim.jpg extraction.
     * Strictly uses try/finally release() instead of .use{} for API 26-28 compatibility.
     */
    fun importVideoClip(
        context: Context,
        sourceUri: Uri,
        lineupUuid: String,
        aimTimeMs: Long? = null,
    ): ImportedClipResult {
        val staging = File(mediaRoot.parentFile ?: mediaRoot, ".staging_$lineupUuid")
        if (staging.exists()) staging.deleteRecursively()
        staging.mkdirs()

        try {
            val clipFile = File(staging, "clip.mp4")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(clipFile).use { output -> input.copyTo(output, bufferSize = 65536) }
            } ?: error("无法读取所选视频流")

            val durationMs = extractDurationMs(clipFile)
            val targetMs = (aimTimeMs ?: (durationMs / 2L)).coerceIn(0L, durationMs.coerceAtLeast(0L))
            val aimFile = File(staging, "aim.jpg")
            extractAimFrame(clipFile, targetMs, aimFile)

            val warnings = evaluateClipWarnings(durationMs, clipFile.length())
            val finalDir = lineupDir(lineupUuid)
            replaceDirSafely(finalDir, staging)
            return ImportedClipResult(
                clipFile = File(finalDir, "clip.mp4"),
                aimFile = File(finalDir, "aim.jpg"),
                durationMs = durationMs,
                warnings = warnings,
            )
        } catch (t: Throwable) {
            staging.deleteRecursively()
            throw t
        }
    }

    /**
     * Copy 1-3 static screenshots preserving PNG or JPEG >= 92 quality up to 2560px longest edge.
     */
    fun importStaticImage(
        context: Context,
        sourceUri: Uri,
        lineupUuid: String,
        targetBaseName: String,
    ): File {
        val destDir = lineupDir(lineupUuid).apply { mkdirs() }
        val mime = context.contentResolver.getType(sourceUri).orEmpty().lowercase()
        val rawBytes = context.contentResolver.openInputStream(sourceUri)?.use { it.readBytes() }
            ?: error("无法读取图片流")

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val maxEdge = maxOf(bounds.outWidth, bounds.outHeight)
        val isPng = mime.contains("png")

        if (maxEdge <= MAX_STATIC_IMAGE_EDGE && maxEdge > 0) {
            val ext = if (isPng) "png" else "jpg"
            val out = File(destDir, "$targetBaseName.$ext")
            out.writeBytes(rawBytes)
            return out
        }

        val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_STATIC_IMAGE_EDGE)
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: error("图片解码失败")

        val scaled = scaleBitmapIfNeeded(decoded, MAX_STATIC_IMAGE_EDGE)
        val ext = if (isPng) "png" else "jpg"
        val out = File(destDir, "$targetBaseName.$ext")
        FileOutputStream(out).use { fos ->
            if (isPng) {
                scaled.compress(Bitmap.CompressFormat.PNG, 100, fos)
            } else {
                scaled.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
        }
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        return out
    }

    fun extractDurationMs(videoFile: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            retriever.release()
        }
    }

    /**
     * Extract a single static aim frame using OPTION_CLOSEST with explicit try/finally release().
     */
    fun extractAimFrame(videoFile: File, timeMs: Long, outputJpg: File): Boolean {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(videoFile.absolutePath)
            val bmp = retriever.getFrameAtTime(timeMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: return false
            outputJpg.parentFile?.mkdirs()
            FileOutputStream(outputJpg).use { fos ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 92, fos)
            }
            bmp.recycle()
            outputJpg.exists() && outputJpg.length() > 0L
        } finally {
            retriever.release()
        }
    }

    companion object {
        const val MAX_RECOMMENDED_CLIP_MS = 30_000L
        const val MAX_RECOMMENDED_CLIP_BYTES = 15L * 1024L * 1024L
        const val MAX_STATIC_IMAGE_EDGE = 2560

        fun evaluateClipWarnings(durationMs: Long, bytes: Long): List<MediaWarning> {
            val warnings = mutableListOf<MediaWarning>()
            if (durationMs > MAX_RECOMMENDED_CLIP_MS) {
                warnings += MediaWarning(
                    code = "CLIP_TOO_LONG",
                    message = "视频时长 ${durationMs / 1000}s 超过建议 30s，长合集建议使用 PC 端批量切片工具。",
                )
            }
            if (bytes > MAX_RECOMMENDED_CLIP_BYTES) {
                val mb = bytes / (1024.0 * 1024.0)
                warnings += MediaWarning(
                    code = "CLIP_TOO_LARGE",
                    message = "视频体积 ${"%.1f".format(mb)}MB 超过建议 15MB，建议压缩后再导入。",
                )
            }
            return warnings
        }

        /**
         * Three-step safe directory replacement protocol (Android File.renameTo cannot overwrite non-empty dirs).
         * 1) target -> target.bak
         * 2) staging -> target (if fails, restore target.bak -> target)
         * 3) delete target.bak
         */
        fun replaceDirSafely(target: File, staging: File) {
            require(staging.exists() && staging.isDirectory) { "Staging directory missing: $staging" }
            target.parentFile?.mkdirs()
            val backup = File(target.parentFile, "${target.name}.bak")
            if (backup.exists()) backup.deleteRecursively()

            val hadExisting = target.exists()
            if (hadExisting) {
                if (!target.renameTo(backup)) {
                    throw IllegalStateException("无法备份原媒体目录: ${target.absolutePath}")
                }
            }
            val moved = staging.renameTo(target)
            if (!moved) {
                if (hadExisting && backup.exists()) {
                    backup.renameTo(target)
                }
                throw IllegalStateException("无法替换目标媒体目录: ${target.absolutePath}")
            }
            if (hadExisting && backup.exists()) {
                backup.deleteRecursively()
            }
        }

        private fun computeInSampleSize(width: Int, height: Int, maxEdge: Int): Int {
            var sample = 1
            var longest = maxOf(width, height)
            while (longest / 2 >= maxEdge) {
                sample *= 2
                longest /= 2
            }
            return sample
        }

        private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxEdge: Int): Bitmap {
            val longest = maxOf(bitmap.width, bitmap.height)
            if (longest <= maxEdge) return bitmap
            val ratio = maxEdge.toFloat() / longest.toFloat()
            return Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1),
                true,
            )
        }
    }
}
