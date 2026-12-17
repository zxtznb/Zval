package com.zval.lineups.data.transfer

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.zval.lineups.data.db.CustomTagEntity
import com.zval.lineups.data.db.LineupEntity
import com.zval.lineups.data.db.ZvalDatabase
import com.zval.lineups.data.media.MediaStorageManager
import com.zval.lineups.model.CURRENT_SCHEMA_VERSION
import com.zval.lineups.model.ImportConflictPolicy
import com.zval.lineups.model.ImportSummary
import com.zval.lineups.model.MediaFileEntry
import com.zval.lineups.model.MediaRole
import com.zval.lineups.model.MediaType
import com.zval.lineups.model.SourceUrlSanitizer
import com.zval.lineups.model.ZipLineupDto
import com.zval.lineups.model.ZipManifest
import com.zval.lineups.model.ZvalJson
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

data class ExportPackResult(
    val outputFile: File,
    val lineupCount: Int,
    val sizeBytes: Long,
    val warning: String? = null,
)

/**
 * Pure-File ZIP export/import engine (zero Android Context/Uri dependency) for reliable JVM testing.
 */
object ZipPackEngine {
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    const val MAX_SINGLE_ENTRY_BYTES = 100L * 1024L * 1024L
    const val EXPORT_SIZE_WARNING_BYTES = 100L * 1024L * 1024L

    fun hasValidZipMagic(file: File): Boolean {
        if (!file.isFile || file.length() < 4L) return false
        val header = ByteArray(4)
        FileInputStream(file).use { fis ->
            if (fis.read(header) != 4) return false
        }
        return header.contentEquals(ZIP_MAGIC)
    }

    fun resolveSafeChild(rootDir: File, relativeEntryName: String): File {
        val canonicalRoot = rootDir.canonicalPath
        val candidate = File(rootDir, relativeEntryName)
        val canonicalDest = candidate.canonicalPath
        if (canonicalDest != canonicalRoot && !canonicalDest.startsWith(canonicalRoot + File.separator)) {
            throw SecurityException("Zip Slip blocked: $relativeEntryName")
        }
        return candidate
    }

    fun exportToFile(
        lineups: List<LineupEntity>,
        mediaRoot: File,
        destZip: File,
        snapshotRevision: String,
        scope: String,
        appVersion: String = "1.0.0",
    ): ExportPackResult {
        destZip.parentFile?.mkdirs()
        val nowMs = System.currentTimeMillis()
        val dtos = mutableListOf<ZipLineupDto>()

        ZipOutputStream(FileOutputStream(destZip), StandardCharsets.UTF_8).use { zos ->
            for (lu in lineups) {
                val files = decodeMediaFiles(lu.mediaFilesJson)
                val luDir = File(mediaRoot, lu.uuid)
                val writtenFiles = mutableListOf<MediaFileEntry>()
                for (mf in files) {
                    val f = File(luDir, mf.file)
                    if (f.isFile) {
                        zos.putNextEntry(ZipEntry("media/${lu.uuid}/${mf.file}"))
                        FileInputStream(f).use { it.copyTo(zos, bufferSize = 65536) }
                        zos.closeEntry()
                        writtenFiles += mf
                    }
                }
                if (writtenFiles.isEmpty()) continue
                dtos += lu.toZipDto(writtenFiles)
            }

            val manifest = ZipManifest(
                schemaVersion = CURRENT_SCHEMA_VERSION,
                snapshotRevision = snapshotRevision,
                exportedAt = nowMs,
                appVersion = appVersion,
                scope = scope,
                lineups = dtos,
            )
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(ZvalJson.encodeToString(ZipManifest.serializer(), manifest).toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }

        val size = destZip.length()
        val warning = if (size > EXPORT_SIZE_WARNING_BYTES) {
            "导出包体积 ${"%.1f".format(size / (1024.0 * 1024.0))}MB 超过 100MB，微信转发建议改用“导出当前地图/英雄”分包。"
        } else {
            null
        }
        return ExportPackResult(destZip, dtos.size, size, warning)
    }

    fun inspectManifest(zipFile: File): ZipManifest {
        if (!hasValidZipMagic(zipFile)) {
            throw IllegalArgumentException("文件不是有效的 ZIP 点位包（魔数校验失败）")
        }
        ZipFile(zipFile, StandardCharsets.UTF_8).use { zf ->
            val manifestEntry = zf.getEntry("manifest.json")
                ?: throw IllegalArgumentException("点位包缺少 manifest.json")
            val raw = zf.getInputStream(manifestEntry).bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            val manifest = ZvalJson.decodeFromString(ZipManifest.serializer(), raw)
            if (manifest.schemaVersion > CURRENT_SCHEMA_VERSION) {
                throw IllegalStateException(
                    "点位包版本 (v${manifest.schemaVersion}) 高于当前 Zval 支持版本 (v$CURRENT_SCHEMA_VERSION)，请先升级 App。",
                )
            }
            if (manifest.schemaVersion < 1) {
                throw IllegalArgumentException("无效的点位包 schemaVersion=${manifest.schemaVersion}")
            }
            return manifest
        }
    }

    /**
     * Core import pipeline using Central Directory ZipFile + Zip Slip guard + three-step dir replace.
     * Callers provide existing lookup, persist callback, and optional aim.jpg fallback extractor.
     */
    suspend fun importFromFile(
        zipFile: File,
        mediaRoot: File,
        stagingParent: File,
        policy: ImportConflictPolicy,
        existingByUuid: Map<String, LineupEntity>,
        persistLineup: suspend (LineupEntity, List<String>, String?) -> Unit,
        extractMissingAimFrame: ((clipFile: File, aimFile: File) -> Boolean)? = null,
        diagLogger: DiagLogger? = null,
    ): ImportSummary {
        val manifest = inspectManifest(zipFile)
        var added = 0
        var updated = 0
        var skipped = 0
        var failed = 0
        val warnings = mutableListOf<String>()

        ZipFile(zipFile, StandardCharsets.UTF_8).use { zf ->
            // Pre-validate every entry name against Zip Slip up front
            val enumEntries = zf.entries()
            while (enumEntries.hasMoreElements()) {
                val entry = enumEntries.nextElement()
                resolveSafeChild(stagingParent, entry.name)
            }

            for (dto in manifest.lineups) {
                if (dto.uuid.isBlank() || dto.mapUuid.isBlank() || dto.agentUuid.isBlank()) {
                    failed++
                    diagLogger?.log("IMPORT", "Skipped malformed lineup missing required UUIDs")
                    continue
                }
                if (dto.mediaType.equals("GIF", ignoreCase = true)) {
                    skipped++
                    warnings += "已跳过旧版不支持的 GIF 点位: ${dto.title.ifBlank { dto.uuid }}"
                    continue
                }
                val parsedMediaType = runCatching { MediaType.valueOf(dto.mediaType.uppercase()) }.getOrNull()
                if (parsedMediaType == null) {
                    failed++
                    diagLogger?.log("IMPORT", "Unsupported mediaType=${dto.mediaType} uuid=${dto.uuid}")
                    continue
                }

                val existing = existingByUuid[dto.uuid]
                val isUpdate = existing != null
                if (existing != null) {
                    val shouldOverwrite = when (policy) {
                        ImportConflictPolicy.KEEP_LOCAL_SKIP -> false
                        ImportConflictPolicy.OVERWRITE_IF_NEWER -> dto.updatedAt > existing.updatedAt
                        ImportConflictPolicy.FORCE_OVERWRITE -> true
                    }
                    if (!shouldOverwrite) {
                        skipped++
                        continue
                    }
                }

                val itemStaging = File(stagingParent, "stage_${dto.uuid}_${System.nanoTime()}")
                itemStaging.mkdirs()
                try {
                    val expectedFiles = dto.mediaFiles.toMutableList()
                    if (expectedFiles.isEmpty()) {
                        throw IllegalArgumentException("媒体文件清单为空")
                    }
                    for (mf in expectedFiles) {
                        if (mf.file.isBlank() || mf.file.contains("/") || mf.file.contains("\\") || mf.file.contains("..")) {
                            throw SecurityException("非法媒体文件名: ${mf.file}")
                        }
                        val zipEntry = zf.getEntry("media/${dto.uuid}/${mf.file}")
                            ?: throw IllegalArgumentException("压缩包缺失媒体文件: media/${dto.uuid}/${mf.file}")
                        val dest = resolveSafeChild(itemStaging, mf.file)
                        copyWithLimit(zf.getInputStream(zipEntry), dest, MAX_SINGLE_ENTRY_BYTES)
                    }

                    // v1 / legacy VIDEO compatibility: synthesize aim.jpg from frame 0 if missing
                    if (parsedMediaType == MediaType.VIDEO && expectedFiles.none { it.role == MediaRole.AIM_FRAME }) {
                        val clipFile = File(itemStaging, expectedFiles.first { it.role == MediaRole.CLIP }.file)
                        val aimFile = File(itemStaging, "aim.jpg")
                        if (extractMissingAimFrame != null && extractMissingAimFrame(clipFile, aimFile)) {
                            expectedFiles += MediaFileEntry(file = "aim.jpg", role = MediaRole.AIM_FRAME)
                        }
                    }

                    val entity = dto.toEntity(parsedMediaType, expectedFiles)
                    val targetDir = File(mediaRoot, dto.uuid)
                    // Persist DB first; if DB fails, targetDir is untouched. If dir swap fails, backup restores.
                    MediaStorageManager.replaceDirSafely(targetDir, itemStaging)
                    try {
                        persistLineup(entity, dto.actionTags, dto.areaTag)
                    } catch (dbErr: Throwable) {
                        diagLogger?.log("IMPORT", "DB persist failed for uuid=${dto.uuid}", dbErr)
                        throw dbErr
                    }

                    if (isUpdate) updated++ else added++
                } catch (t: Throwable) {
                    itemStaging.deleteRecursively()
                    failed++
                    diagLogger?.log("IMPORT", "Failed lineup uuid=${dto.uuid}", t)
                }
            }
        }

        return ImportSummary(
            added = added,
            updated = updated,
            skipped = skipped,
            failed = failed,
            warnings = warnings,
        )
    }

    private fun copyWithLimit(input: java.io.InputStream, dest: File, maxBytes: Long) {
        dest.parentFile?.mkdirs()
        var total = 0L
        val buffer = ByteArray(65536)
        input.use { ins ->
            FileOutputStream(dest).use { out ->
                while (true) {
                    val read = ins.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        throw IllegalArgumentException("单个解压文件超过上限 ${maxBytes / (1024 * 1024)}MB")
                    }
                    out.write(buffer, 0, read)
                }
            }
        }
    }

    fun decodeMediaFiles(json: String): List<MediaFileEntry> =
        runCatching { ZvalJson.decodeFromString(ListSerializer(MediaFileEntry.serializer()), json) }
            .getOrDefault(emptyList())

    fun decodeActionTags(json: String): List<String> =
        runCatching { ZvalJson.decodeFromString(ListSerializer(String.serializer()), json) }
            .getOrDefault(emptyList())

    private fun LineupEntity.toZipDto(files: List<MediaFileEntry>): ZipLineupDto = ZipLineupDto(
        uuid = uuid,
        title = title,
        mapUuid = mapUuid,
        agentUuid = agentUuid,
        abilityId = abilityId,
        side = runCatching { com.zval.lineups.model.Side.valueOf(side) }.getOrDefault(com.zval.lineups.model.Side.ANY),
        areaTag = areaTag,
        actionTags = decodeActionTags(actionTagsJson),
        note = note,
        sourceUrl = sourceUrl,
        mediaType = mediaType,
        mediaFiles = files,
        durationMs = durationMs,
        aimTimestampMs = aimTimestampMs,
        aimFocusX = aimFocusX,
        aimFocusY = aimFocusY,
        targetType = runCatching { com.zval.lineups.model.TargetType.valueOf(targetType) }
            .getOrDefault(com.zval.lineups.model.TargetType.POINT),
        standX = standX,
        standY = standY,
        landX = landX,
        landY = landY,
        wallEndX = wallEndX,
        wallEndY = wallEndY,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun ZipLineupDto.toEntity(
        parsedMediaType: MediaType,
        files: List<MediaFileEntry>,
    ): LineupEntity = LineupEntity(
        uuid = uuid,
        title = title,
        mapUuid = mapUuid,
        agentUuid = agentUuid,
        abilityId = abilityId,
        side = side.name,
        areaTag = areaTag?.takeIf { it.isNotBlank() },
        actionTagsJson = ZvalJson.encodeToString(ListSerializer(String.serializer()), actionTags),
        note = note,
        sourceUrl = SourceUrlSanitizer.extractCleanUrl(sourceUrl),
        mediaType = parsedMediaType.name,
        mediaFilesJson = ZvalJson.encodeToString(ListSerializer(MediaFileEntry.serializer()), files),
        durationMs = durationMs,
        aimTimestampMs = aimTimestampMs,
        aimFocusX = aimFocusX.coerceIn(0f, 1f),
        aimFocusY = aimFocusY.coerceIn(0f, 1f),
        targetType = targetType.name,
        standX = standX?.coerceIn(0f, 1f),
        standY = standY?.coerceIn(0f, 1f),
        landX = landX?.coerceIn(0f, 1f),
        landY = landY?.coerceIn(0f, 1f),
        wallEndX = if (targetType == com.zval.lineups.model.TargetType.WALL) wallEndX?.coerceIn(0f, 1f) else null,
        wallEndY = if (targetType == com.zval.lineups.model.TargetType.WALL) wallEndY?.coerceIn(0f, 1f) else null,
        createdAt = if (createdAt > 0L) createdAt else System.currentTimeMillis(),
        updatedAt = if (updatedAt > 0L) updatedAt else System.currentTimeMillis(),
    )
}

/**
 * Android-layer thin wrapper bridging SAF / ACTION_VIEW / ACTION_SEND content:// URIs with ZipPackEngine & Room.
 */
class ZipPackTransfer(
    private val context: Context,
    private val database: ZvalDatabase,
    private val mediaStorage: MediaStorageManager,
    private val diagLogger: DiagLogger,
) {
    suspend fun stageExternalUri(uri: Uri): File = withContext(Dispatchers.IO) {
        val stageFile = File(context.cacheDir, "import_stage_${System.currentTimeMillis()}.zip")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(stageFile).use { output -> input.copyTo(output, bufferSize = 65536) }
        } ?: error("无法读取所选点位包（权限可能已失效）")
        stageFile
    }

    suspend fun inspectStagedZip(stageFile: File): ZipManifest = withContext(Dispatchers.IO) {
        ZipPackEngine.inspectManifest(stageFile)
    }

    suspend fun importStagedZip(
        stageFile: File,
        policy: ImportConflictPolicy,
    ): ImportSummary = withContext(Dispatchers.IO) {
        val stagingParent = File(context.cacheDir, "import_work_${System.currentTimeMillis()}").apply { mkdirs() }
        try {
            val existingMap = database.lineupDao().getAll().associateBy { it.uuid }
            ZipPackEngine.importFromFile(
                zipFile = stageFile,
                mediaRoot = mediaStorage.mediaRoot,
                stagingParent = stagingParent,
                policy = policy,
                existingByUuid = existingMap,
                persistLineup = { entity, actionTags, areaTag ->
                    database.withTransaction {
                        database.lineupDao().upsert(entity)
                        val tags = mutableListOf<CustomTagEntity>()
                        if (!areaTag.isNullOrBlank()) {
                            tags += CustomTagEntity(category = "AREA", label = areaTag.trim())
                        }
                        for (act in actionTags) {
                            if (act.isNotBlank()) tags += CustomTagEntity(category = "ACTION", label = act.trim())
                        }
                        if (tags.isNotEmpty()) database.customTagDao().insertAllIgnore(tags)
                    }
                },
                extractMissingAimFrame = { clip, aim -> mediaStorage.extractAimFrame(clip, 0L, aim) },
                diagLogger = diagLogger,
            )
        } finally {
            stagingParent.deleteRecursively()
            stageFile.delete()
        }
    }

    suspend fun exportToUri(
        destUri: Uri,
        lineups: List<LineupEntity>,
        snapshotRevision: String,
        scope: String,
    ): ExportPackResult = withContext(Dispatchers.IO) {
        val tempZip = File(context.cacheDir, "exports/zval_export_${System.currentTimeMillis()}.zip")
        try {
            val result = ZipPackEngine.exportToFile(
                lineups = lineups,
                mediaRoot = mediaStorage.mediaRoot,
                destZip = tempZip,
                snapshotRevision = snapshotRevision,
                scope = scope,
            )
            context.contentResolver.openOutputStream(destUri)?.use { out ->
                FileInputStream(tempZip).use { ins -> ins.copyTo(out, bufferSize = 65536) }
            } ?: error("无法写入目标导出文件")
            result
        } finally {
            tempZip.delete()
        }
    }
}
