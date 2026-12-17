package com.zval.lineups

import com.zval.lineups.data.db.LineupEntity
import com.zval.lineups.data.transfer.DiagLogger
import com.zval.lineups.data.transfer.ZipPackEngine
import com.zval.lineups.model.ImportConflictPolicy
import com.zval.lineups.model.MediaFileEntry
import com.zval.lineups.model.MediaRole
import com.zval.lineups.model.ZvalJson
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZipPackTransferTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun sampleLineup(uuid: String, updatedAt: Long, title: String = "A大双封毒幕"): LineupEntity {
        val files = listOf(
            MediaFileEntry("clip.mp4", MediaRole.CLIP),
            MediaFileEntry("aim.jpg", MediaRole.AIM_FRAME),
        )
        return LineupEntity(
            uuid = uuid,
            title = title,
            mapUuid = "map-ascent",
            agentUuid = "agent-viper",
            abilityId = "agent-viper_Ability2",
            side = "ATTACK",
            areaTag = "A点",
            actionTagsJson = """["站投","左键"]""",
            note = "准星贴裂缝",
            sourceUrl = "https://www.bilibili.com/video/BV1test",
            mediaType = "VIDEO",
            mediaFilesJson = ZvalJson.encodeToString(ListSerializer(MediaFileEntry.serializer()), files),
            durationMs = 8200L,
            aimTimestampMs = 3600L,
            aimFocusX = 0.52f,
            aimFocusY = 0.44f,
            targetType = "WALL",
            standX = 0.41f,
            standY = 0.78f,
            landX = 0.36f,
            landY = 0.52f,
            wallEndX = 0.54f,
            wallEndY = 0.31f,
            createdAt = 1000L,
            updatedAt = updatedAt,
        )
    }

    @Test
    fun roundTripExportAndImportWithRenamedZip1Extension() = runTest {
        val srcMedia = tmp.newFolder("src_media")
        val lu = sampleLineup("uuid-1", updatedAt = 2000L)
        val dir = File(srcMedia, lu.uuid).apply { mkdirs() }
        File(dir, "clip.mp4").writeBytes("FAKE_MP4_DATA".toByteArray())
        File(dir, "aim.jpg").writeBytes("FAKE_JPG_DATA".toByteArray())

        // Simulate WeChat renaming to .zip.1
        val exported = File(tmp.root, "pack.zip.1")
        val expRes = ZipPackEngine.exportToFile(
            lineups = listOf(lu),
            mediaRoot = srcMedia,
            destZip = exported,
            snapshotRevision = "2026-12-18",
            scope = "ALL",
        )
        assertEquals(1, expRes.lineupCount)
        assertTrue(ZipPackEngine.hasValidZipMagic(exported))

        val dstMedia = tmp.newFolder("dst_media")
        val stage = tmp.newFolder("stage")
        val persisted = mutableMapOf<String, LineupEntity>()
        val summary = ZipPackEngine.importFromFile(
            zipFile = exported,
            mediaRoot = dstMedia,
            stagingParent = stage,
            policy = ImportConflictPolicy.KEEP_LOCAL_SKIP,
            existingByUuid = emptyMap(),
            persistLineup = { entity, _, _ -> persisted[entity.uuid] = entity },
        )

        assertEquals(1, summary.added)
        assertEquals(0, summary.failed)
        assertEquals("WALL", persisted["uuid-1"]?.targetType)
        assertEquals(0.54f, persisted["uuid-1"]?.wallEndX ?: 0f, 1e-4f)
        assertTrue(File(dstMedia, "uuid-1/clip.mp4").isFile)
        assertTrue(File(dstMedia, "uuid-1/aim.jpg").isFile)
    }

    @Test
    fun rejectsNonZipMagicTruncatedAndMissingManifest() {
        val fake = tmp.newFile("fake.zip")
        fake.writeText("NOT_A_ZIP")
        assertFalse(ZipPackEngine.hasValidZipMagic(fake))
        try {
            ZipPackEngine.inspectManifest(fake)
            fail("Expected invalid magic exception")
        } catch (_: IllegalArgumentException) {
            // expected
        }

        val noManifest = tmp.newFile("no_manifest.zip")
        ZipOutputStream(FileOutputStream(noManifest), StandardCharsets.UTF_8).use { zos ->
            zos.putNextEntry(ZipEntry("hello.txt"))
            zos.write("hi".toByteArray())
            zos.closeEntry()
        }
        try {
            ZipPackEngine.inspectManifest(noManifest)
            fail("Expected missing manifest exception")
        } catch (_: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun blocksZipSlipEntries() = runTest {
        val evilZip = tmp.newFile("evil.zip")
        ZipOutputStream(FileOutputStream(evilZip), StandardCharsets.UTF_8).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write("""{"schemaVersion":2,"lineups":[]}""".toByteArray())
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("../../escaped.txt"))
            zos.write("evil".toByteArray())
            zos.closeEntry()
        }
        try {
            ZipPackEngine.importFromFile(
                zipFile = evilZip,
                mediaRoot = tmp.newFolder("m"),
                stagingParent = tmp.newFolder("s"),
                policy = ImportConflictPolicy.KEEP_LOCAL_SKIP,
                existingByUuid = emptyMap(),
                persistLineup = { _, _, _ -> },
            )
            fail("Expected SecurityException for Zip Slip")
        } catch (_: SecurityException) {
            // expected
        }
    }

    @Test
    fun rejectsHigherSchemaVersionAndSupportsV1MissingAimAndLegacyGifSkip() = runTest {
        val futureZip = tmp.newFile("v99.zip")
        ZipOutputStream(FileOutputStream(futureZip), StandardCharsets.UTF_8).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write("""{"schemaVersion":99,"lineups":[]}""".toByteArray())
            zos.closeEntry()
        }
        try {
            ZipPackEngine.inspectManifest(futureZip)
            fail("Expected schemaVersion > 2 rejection")
        } catch (_: IllegalStateException) {
            // expected
        }

        // v1 pack with 1 legacy GIF (should skip), 1 VIDEO missing aim.jpg (should synthesize), 1 missing media (fail only that item)
        val v1Zip = tmp.newFile("v1.zip")
        val manifestJson = """
            {
              "schemaVersion": 1,
              "lineups": [
                {"uuid":"gif-1","title":"旧GIF","mapUuid":"m","agentUuid":"a","abilityId":"ab","mediaType":"GIF","mediaFiles":[{"file":"anim.gif","role":"CLIP"}]},
                {"uuid":"vid-1","title":"V1视频","mapUuid":"m","agentUuid":"a","abilityId":"ab","mediaType":"VIDEO","mediaFiles":[{"file":"clip.mp4","role":"CLIP"}]},
                {"uuid":"broken-1","title":"缺文件","mapUuid":"m","agentUuid":"a","abilityId":"ab","mediaType":"VIDEO","mediaFiles":[{"file":"missing.mp4","role":"CLIP"}]}
              ]
            }
        """.trimIndent()
        ZipOutputStream(FileOutputStream(v1Zip), StandardCharsets.UTF_8).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifestJson.toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("media/vid-1/clip.mp4"))
            zos.write("CLIP_BYTES".toByteArray())
            zos.closeEntry()
        }

        val mediaRoot = tmp.newFolder("v1_media")
        val persisted = mutableMapOf<String, LineupEntity>()
        val logger = DiagLogger(File(tmp.root, "diag.log"), deviceHeaderProvider = { "JVM" })

        val summary = ZipPackEngine.importFromFile(
            zipFile = v1Zip,
            mediaRoot = mediaRoot,
            stagingParent = tmp.newFolder("v1_stage"),
            policy = ImportConflictPolicy.KEEP_LOCAL_SKIP,
            existingByUuid = emptyMap(),
            persistLineup = { e, _, _ -> persisted[e.uuid] = e },
            extractMissingAimFrame = { _, aimOut ->
                aimOut.writeBytes("SYNTH_AIM".toByteArray())
                true
            },
            diagLogger = logger,
        )

        assertEquals(1, summary.added)
        assertEquals(1, summary.skipped)
        assertEquals(1, summary.failed)
        assertTrue(File(mediaRoot, "vid-1/aim.jpg").isFile)
        assertTrue(persisted["vid-1"]?.mediaFilesJson?.contains("AIM_FRAME") == true)
    }

    @Test
    fun enforcesAllThreeConflictPolicies() = runTest {
        val srcMedia = tmp.newFolder("c_src")
        val incoming = sampleLineup("u-conflict", updatedAt = 5000L, title = "新标题")
        File(srcMedia, incoming.uuid).apply {
            mkdirs()
            File(this, "clip.mp4").writeBytes("NEW".toByteArray())
            File(this, "aim.jpg").writeBytes("NEW".toByteArray())
        }
        val zip = File(tmp.root, "conflict.zip")
        ZipPackEngine.exportToFile(listOf(incoming), srcMedia, zip, "2026-12-18", "ALL")

        val olderLocal = sampleLineup("u-conflict", updatedAt = 1000L, title = "旧标题")
        val newerLocal = sampleLineup("u-conflict", updatedAt = 9000L, title = "更新的本地")

        // 1. KEEP_LOCAL_SKIP -> skipped
        val s1 = ZipPackEngine.importFromFile(
            zip, tmp.newFolder("m1"), tmp.newFolder("st1"),
            ImportConflictPolicy.KEEP_LOCAL_SKIP, mapOf("u-conflict" to olderLocal), { _, _, _ -> },
        )
        assertEquals(1, s1.skipped)
        assertEquals(0, s1.updated)

        // 2. OVERWRITE_IF_NEWER against older local -> updated
        val s2 = ZipPackEngine.importFromFile(
            zip, tmp.newFolder("m2"), tmp.newFolder("st2"),
            ImportConflictPolicy.OVERWRITE_IF_NEWER, mapOf("u-conflict" to olderLocal), { _, _, _ -> },
        )
        assertEquals(1, s2.updated)

        // 3. OVERWRITE_IF_NEWER against newer local -> skipped
        val s3 = ZipPackEngine.importFromFile(
            zip, tmp.newFolder("m3"), tmp.newFolder("st3"),
            ImportConflictPolicy.OVERWRITE_IF_NEWER, mapOf("u-conflict" to newerLocal), { _, _, _ -> },
        )
        assertEquals(1, s3.skipped)

        // 4. FORCE_OVERWRITE against newer local -> updated
        val s4 = ZipPackEngine.importFromFile(
            zip, tmp.newFolder("m4"), tmp.newFolder("st4"),
            ImportConflictPolicy.FORCE_OVERWRITE, mapOf("u-conflict" to newerLocal), { _, _, _ -> },
        )
        assertEquals(1, s4.updated)
    }
}
