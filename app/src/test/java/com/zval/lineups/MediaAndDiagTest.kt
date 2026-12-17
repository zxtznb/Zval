package com.zval.lineups

import com.zval.lineups.data.media.MediaStorageManager
import com.zval.lineups.data.transfer.DiagLogger
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaAndDiagTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun replaceDirSafelyReplacesNonEmptyDirAndCleansBackup() {
        val mediaRoot = tmp.newFolder("media")
        val target = File(mediaRoot, "u1").apply { mkdirs() }
        File(target, "clip.mp4").writeText("OLD_CLIP")

        val staging = File(tmp.root, "stage_u1").apply { mkdirs() }
        File(staging, "clip.mp4").writeText("NEW_CLIP")
        File(staging, "aim.jpg").writeText("NEW_AIM")

        MediaStorageManager.replaceDirSafely(target, staging)

        assertEquals("NEW_CLIP", File(target, "clip.mp4").readText())
        assertTrue(File(target, "aim.jpg").isFile)
        assertFalse(File(mediaRoot, "u1.bak").exists())
    }

    @Test
    fun cleansOrphanMediaDirectoriesAndEvaluatesClipWarnings() {
        val mediaRoot = tmp.newFolder("media_clean")
        val storage = MediaStorageManager(mediaRoot)
        File(mediaRoot, "keep-1").apply { mkdirs(); File(this, "clip.mp4").writeBytes(ByteArray(100)) }
        File(mediaRoot, "orphan-1").apply { mkdirs(); File(this, "clip.mp4").writeBytes(ByteArray(200)) }

        val stats = storage.inspectStorage(setOf("keep-1"))
        assertEquals(1, stats.lineupDirCount)
        assertEquals(1, stats.orphanDirs.size)

        val cleaned = storage.cleanOrphanMedia(setOf("keep-1"))
        assertEquals(1, cleaned)
        assertTrue(File(mediaRoot, "keep-1").isDirectory)
        assertFalse(File(mediaRoot, "orphan-1").exists())

        val warns = MediaStorageManager.evaluateClipWarnings(durationMs = 45_000L, bytes = 20L * 1024L * 1024L)
        assertEquals(2, warns.size)
        assertEquals(0, MediaStorageManager.evaluateClipWarnings(10_000L, 2L * 1024L * 1024L).size)
    }

    @Test
    fun diagLoggerRotatesWhenExceedingMaxBytes() {
        val logFile = File(tmp.root, "logs/zval_diag.log")
        val logger = DiagLogger(
            logFile = logFile,
            maxBytes = 1024L,
            keepBytes = 512L,
            deviceHeaderProvider = { "TestPhone API 35" },
        )
        repeat(60) { i ->
            logger.log("TEST", "Entry number $i with padding payload 0123456789abcdef")
        }
        assertTrue(logFile.length() <= 1024L)
        val content = logger.readAll()
        assertTrue(content.contains("Rotated"))
        assertTrue(content.contains("Entry number 59"))
    }
}
