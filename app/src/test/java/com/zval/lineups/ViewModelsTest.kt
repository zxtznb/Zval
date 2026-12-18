package com.zval.lineups

import androidx.media3.common.Player
import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.AgentEntity
import com.zval.lineups.data.db.CustomTagEntity
import com.zval.lineups.data.db.LineupEntity
import com.zval.lineups.data.db.MapEntity
import com.zval.lineups.data.media.ImportedClipResult
import com.zval.lineups.data.media.MediaStorageManager
import com.zval.lineups.data.prefs.ZvalPrefsSnapshot
import com.zval.lineups.data.transfer.DiagLogger
import com.zval.lineups.data.transfer.ExportPackResult
import com.zval.lineups.model.MediaType
import com.zval.lineups.model.PresetsDto
import com.zval.lineups.model.Side
import com.zval.lineups.model.TargetType
import com.zval.lineups.ui.LineupPresentation
import com.zval.lineups.ui.components.Point2D
import com.zval.lineups.ui.detail.DetailDataSource
import com.zval.lineups.ui.detail.DetailViewModel
import com.zval.lineups.ui.detail.PlaybackControl
import com.zval.lineups.ui.editor.EditorDataSource
import com.zval.lineups.ui.editor.EditorViewModel
import com.zval.lineups.ui.lookup.LookupDataSource
import com.zval.lineups.ui.lookup.LookupViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class ViewModelsTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun detailViewModelTogglesAimFreezeAndLogsElapsedMs() = runTest(testDispatcher) {
        val mediaRoot = tmp.newFolder("detail_media")
        val clip = File(mediaRoot, "lu-1/clip.mp4").apply { parentFile?.mkdirs(); writeText("clip") }
        File(mediaRoot, "lu-1/aim.jpg").writeText("aim")
        val logFile = File(tmp.root, "logs/diag.log")
        val diagLogger = DiagLogger(logFile = logFile, deviceHeaderProvider = { "TestDevice" })
        val playback = FakePlaybackControl()

        var nowMs = 1_000L
        val entity = LineupEntity(
            uuid = "lu-1",
            title = "A大双封毒幕",
            mapUuid = "map-ascent",
            agentUuid = "agent-viper",
            abilityId = "agent-viper_Ability2",
            side = Side.ATTACK.name,
            mediaType = MediaType.VIDEO.name,
            mediaFilesJson = """[{"file":"clip.mp4","role":"CLIP"},{"file":"aim.jpg","role":"AIM_FRAME"}]""",
            durationMs = 8200L,
            aimTimestampMs = 3600L,
            aimFocusX = 0.52f,
            aimFocusY = 0.44f,
            targetType = TargetType.WALL.name,
        )

        val vm = DetailViewModel(
            lineupUuid = "lu-1",
            source = FakeDetailDataSource(entity, mediaRoot),
            playback = playback,
            diagLogger = diagLogger,
            clockMs = { nowMs },
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()
        vm.attach()
        assertEquals(clip.absolutePath, playback.loadedClip?.absolutePath)

        // Tap Aim Freeze 2x
        vm.toggleAimFreeze()
        assertTrue(vm.uiState.value.isAimFrozen)
        assertEquals(2.0f, vm.uiState.value.aimZoom, 1e-4f)
        assertEquals(3600L, playback.lastSeekExactMs)

        // Overlay presented 14ms later -> logged to DiagLogger
        nowMs += 14L
        vm.onAimOverlayPresented()
        advanceUntilIdle()
        assertEquals(14L, vm.uiState.value.lastFreezeElapsedMs)
        val logText = diagLogger.readAll()
        assertTrue(logText.contains("[AIM_FREEZE]"))
        assertTrue(logText.contains("elapsedMs=14"))

        // Second tap restores 1x loop
        vm.toggleAimFreeze()
        assertFalse(vm.uiState.value.isAimFrozen)
        assertEquals(1.0f, vm.uiState.value.aimZoom, 1e-4f)
        assertEquals(1, playback.resumeCount)

        // Slow motion + detach
        vm.toggleSlowMotion()
        assertEquals(0.5f, vm.uiState.value.speed, 1e-4f)
        assertEquals(0.5f, playback.lastSpeed, 1e-4f)

        vm.detach()
        assertEquals(1, playback.stopCount)
    }

    @Test
    fun lookupViewModelIncludesSideAnyAndHandlesUnknownAgentGracefully() = runTest(testDispatcher) {
        val mediaRoot = tmp.newFolder("lookup_media")
        val maps = listOf(MapEntity("map-ascent", "亚海悬城", "Ascent"))
        val agents = listOf(AgentEntity("agent-viper", "蝰蛇", "Viper"))
        val abilities = listOf(
            AbilityEntity("agent-viper_Ability2", "agent-viper", "Ability2", sortOrder = 2, keyHint = "E", displayName = "毒幕"),
            AbilityEntity("agent-viper_Passive", "agent-viper", "Passive", sortOrder = 5, keyHint = null, displayName = "被动"),
        )
        val lineups = listOf(
            LineupEntity("lu-atk", "进攻毒幕", "map-ascent", "agent-viper", "agent-viper_Ability2", Side.ATTACK.name),
            LineupEntity("lu-def", "防守毒幕", "map-ascent", "agent-viper", "agent-viper_Ability2", Side.DEFENSE.name),
            LineupEntity("lu-any", "通用毒幕", "map-ascent", "agent-viper", "agent-viper_Ability2", Side.ANY.name),
        )
        val source = FakeLookupDataSource(
            mapsFlow = MutableStateFlow(maps),
            agentsFlow = MutableStateFlow(agents),
            prefsFlow = MutableStateFlow(ZvalPrefsSnapshot(selectedMapUuid = "map-ascent", selectedAgentUuid = "agent-viper")),
            abilitiesByAgent = mapOf("agent-viper" to abilities),
            lineupsList = lineups,
            mediaRoot = mediaRoot,
        )
        val vm = LookupViewModel(source)
        val collectJob = backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        // Passive slot is hidden from filter bar
        assertEquals(listOf("agent-viper_Ability2"), vm.uiState.value.abilities.map { it.id })
        // Side == null -> all 3
        assertEquals(setOf("lu-atk", "lu-def", "lu-any"), vm.uiState.value.lineups.map { it.uuid }.toSet())

        // Side == ATTACK -> ATTACK + ANY
        vm.setSide(Side.ATTACK)
        advanceUntilIdle()
        assertEquals(setOf("lu-atk", "lu-any"), vm.uiState.value.lineups.map { it.uuid }.toSet())

        // Side == DEFENSE -> DEFENSE + ANY
        vm.setSide(Side.DEFENSE)
        advanceUntilIdle()
        assertEquals(setOf("lu-def", "lu-any"), vm.uiState.value.lineups.map { it.uuid }.toSet())

        // Unknown agent UUID from imported newer pack -> graceful fallback, no crash
        source.selectAgent("agent-future-999")
        advanceUntilIdle()
        assertTrue(vm.uiState.value.selectedAgentUnknown)
        assertEquals("未知英雄", vm.uiState.value.agentLabel)
        assertTrue(vm.uiState.value.lineups.all { !it.agentKnown && it.agentLabel == LineupPresentation.UNKNOWN_AGENT_LABEL })

        collectJob.cancel()
    }

    @Test
    fun editorViewModelValidatesWallThreeAnchorsAndClampsAimFocus() = runTest(testDispatcher) {
        val mediaRoot = tmp.newFolder("editor_media")
        val source = FakeEditorDataSource(mediaRoot)
        val vm = EditorViewModel(
            existingUuid = null,
            initialMapUuid = "map-ascent",
            initialAgentUuid = "agent-viper",
            source = source,
            ioDispatcher = testDispatcher,
            aimDebounceMs = 0L,
        )
        advanceUntilIdle()

        // Clamp aimFocusX / aimFocusY into [0f, 1f]
        vm.setAimFocus(-0.42f, 1.75f)
        assertEquals(0f, vm.uiState.value.aimFocusX, 1e-5f)
        assertEquals(1f, vm.uiState.value.aimFocusY, 1e-5f)

        // WALL mode missing wallEnd fails validation
        assertNotNull(
            EditorViewModel.validateMinimap(
                targetType = TargetType.WALL,
                stand = Point2D(0.4f, 0.8f),
                land = Point2D(0.35f, 0.5f),
                wallEnd = null,
                requireAny = true,
            ),
        )
        // WALL mode with land + wallEnd passes (stand optional or provided)
        assertNull(
            EditorViewModel.validateMinimap(
                targetType = TargetType.WALL,
                stand = Point2D(0.4f, 0.8f),
                land = Point2D(0.35f, 0.5f),
                wallEnd = Point2D(0.55f, 0.3f),
                requireAny = true,
            ),
        )
        assertNull(
            EditorViewModel.validateMinimap(
                targetType = TargetType.WALL,
                stand = null,
                land = Point2D(0.35f, 0.5f),
                wallEnd = Point2D(0.55f, 0.3f),
                requireAny = true,
            ),
        )

        // End-to-end save validation + persistence check
        val clip = File(mediaRoot, "${vm.uiState.value.draftUuid}/clip.mp4").apply {
            parentFile?.mkdirs()
            writeText("fake_mp4")
        }
        val aim = File(clip.parentFile, "aim.jpg").apply { writeText("fake_jpg") }
        source.nextImportedClip = ImportedClipResult(clip, aim, durationMs = 7000L, warnings = emptyList())
        vm.importVideoClip("content://test/clip.mp4")
        advanceUntilIdle()

        // Setting incomplete WALL blocks save()
        vm.setMinimapCoordinates(
            targetType = TargetType.WALL,
            stand = Point2D(0.41f, 0.78f),
            land = Point2D(0.36f, 0.52f),
            wallEnd = null,
        )
        vm.save()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.errorMessage)
        assertNull(source.savedEntity)

        // Completing 3rd anchor + clamping out-of-range coordinates + sanitizing share URL succeeds
        vm.setMinimapCoordinates(
            targetType = TargetType.WALL,
            stand = Point2D(0.41f, 0.78f),
            land = Point2D(0.36f, 0.52f),
            wallEnd = Point2D(1.4f, -0.2f),
        )
        vm.setSourceUrl("【蝰蛇毒幕教学】https://www.bilibili.com/video/BV1xx411c7mD 快来学")
        vm.save()
        advanceUntilIdle()

        val saved = requireNotNull(source.savedEntity)
        assertEquals(TargetType.WALL.name, saved.targetType)
        assertEquals(1.0f, saved.wallEndX!!, 1e-5f)
        assertEquals(0.0f, saved.wallEndY!!, 1e-5f)
        assertEquals("https://www.bilibili.com/video/BV1xx411c7mD", saved.sourceUrl)
        assertEquals(0f, saved.aimFocusX, 1e-5f)
        assertEquals(1f, saved.aimFocusY, 1e-5f)
    }

    @Test
    fun editorEditModeIsolatesDraftMediaUntilSaveAndProtectsOriginalOnCancel() = runTest(testDispatcher) {
        val mediaRoot = tmp.newFolder("editor_edit_isolation")
        val origDir = File(mediaRoot, "lu-edit").apply { mkdirs() }
        val origClip = File(origDir, "clip.mp4").apply { writeText("ORIG_CLIP") }
        val origAim = File(origDir, "aim.jpg").apply { writeText("ORIG_AIM") }
        val existing = LineupEntity(
            uuid = "lu-edit",
            title = "原毒幕",
            mapUuid = "map-ascent",
            agentUuid = "agent-viper",
            abilityId = "agent-viper_Ability2",
            side = Side.ATTACK.name,
            mediaType = MediaType.VIDEO.name,
            mediaFilesJson = """[{"file":"clip.mp4","role":"CLIP"},{"file":"aim.jpg","role":"AIM_FRAME"}]""",
            durationMs = 8000L,
            aimTimestampMs = 3000L,
        )
        val source = FakeEditorDataSource(mediaRoot, existingLineups = mapOf("lu-edit" to existing))
        val vm = EditorViewModel(
            existingUuid = "lu-edit",
            initialMapUuid = null,
            initialAgentUuid = null,
            source = source,
            ioDispatcher = testDispatcher,
            aimDebounceMs = 0L,
        )
        advanceUntilIdle()

        // Import replacement clip & scrub aim timestamp inside edit mode
        vm.importVideoClip("content://test/new_clip.mp4")
        advanceUntilIdle()
        vm.setAimTimestampMs(5200L)
        advanceUntilIdle()

        // Before Save, original live directory must remain completely untouched
        assertEquals("ORIG_CLIP", origClip.readText())
        assertEquals("ORIG_AIM", origAim.readText())

        // Cancel discards isolated draft directory without harming live media
        vm.discardDraftIfNew()
        advanceUntilIdle()
        assertEquals("ORIG_CLIP", origClip.readText())
        assertEquals("ORIG_AIM", origAim.readText())
        val leftoverEditDirs = mediaRoot.listFiles()?.filter { it.name.startsWith(".edit_") }.orEmpty()
        assertTrue("Expected isolated edit draft dir to be cleaned up", leftoverEditDirs.isEmpty())
    }

    @Test
    fun editorSaveWithinAimDebounceWindowForcesFreshAimExtraction() = runTest(testDispatcher) {
        val mediaRoot = tmp.newFolder("editor_aim_debounce")
        val source = FakeEditorDataSource(mediaRoot)
        val vm = EditorViewModel(
            existingUuid = null,
            initialMapUuid = "map-ascent",
            initialAgentUuid = "agent-viper",
            source = source,
            ioDispatcher = testDispatcher,
            aimDebounceMs = 220L,
        )
        advanceUntilIdle()

        vm.importVideoClip("content://test/clip.mp4")
        advanceUntilIdle()
        assertEquals(3500L, vm.uiState.value.aimTimestampMs)

        // Move aim slider and immediately tap Save BEFORE the 220ms debounce elapses
        vm.setAimTimestampMs(6400L)
        vm.save()
        advanceUntilIdle()

        val saved = requireNotNull(source.savedEntity)
        assertEquals(6400L, saved.aimTimestampMs)
        assertTrue("Expected save() to re-extract aim.jpg at 6400ms", 6400L in source.extractedAimTimes)
        val finalAim = File(File(mediaRoot, saved.uuid), "aim.jpg")
        assertEquals("aim@6400", finalAim.readText())
    }

    @Test
    fun unknownDataBannerDistinguishesUnknownMapAndAgent() {
        assertEquals(LineupPresentation.UNKNOWN_MAP_LABEL, LineupPresentation.unknownDataBannerLabel(unknownMap = true, unknownAgent = false))
        assertEquals(LineupPresentation.UNKNOWN_AGENT_LABEL, LineupPresentation.unknownDataBannerLabel(unknownMap = false, unknownAgent = true))
        assertEquals(LineupPresentation.UNKNOWN_MAP_AND_AGENT_LABEL, LineupPresentation.unknownDataBannerLabel(unknownMap = true, unknownAgent = true))
    }

    @Test
    fun detailViewModelIgnoresAimFreezeInImagesMode() = runTest(testDispatcher) {
        val mediaRoot = tmp.newFolder("detail_images")
        val logFile = File(tmp.root, "logs/diag_img.log")
        val diagLogger = DiagLogger(logFile = logFile, deviceHeaderProvider = { "TestDevice" })
        val playback = FakePlaybackControl()
        val entity = LineupEntity(
            uuid = "lu-img",
            title = "三联图点位",
            mapUuid = "map-ascent",
            agentUuid = "agent-viper",
            abilityId = "agent-viper_Ability2",
            side = Side.ATTACK.name,
            mediaType = MediaType.IMAGES.name,
            mediaFilesJson = """[{"file":"img_1_stand.jpg","role":"STAND"}]""",
        )
        val vm = DetailViewModel(
            lineupUuid = "lu-img",
            source = FakeDetailDataSource(entity, mediaRoot),
            playback = playback,
            diagLogger = diagLogger,
            ioDispatcher = testDispatcher,
        )
        advanceUntilIdle()
        vm.toggleAimFreeze()
        assertFalse(vm.uiState.value.isAimFrozen)
        assertNull(playback.lastSeekExactMs)
    }
}

private class FakePlaybackControl : PlaybackControl {
    override val player: Player? = null
    var loadedClip: File? = null
    var lastSeekExactMs: Long? = null
    var resumeCount = 0
    var lastSpeed = 1f
    var stopCount = 0

    override fun load(clip: File) {
        loadedClip = clip
    }

    override fun play() = Unit
    override fun pause() = Unit

    override fun seekExactAndPause(positionMs: Long) {
        lastSeekExactMs = positionMs
    }

    override fun resumeLoop() {
        resumeCount++
    }

    override fun setSpeed(speed: Float) {
        lastSpeed = speed
    }

    override fun stopAndClear() {
        stopCount++
    }
}

private class FakeDetailDataSource(
    private val entity: LineupEntity,
    private val mediaRoot: File,
) : DetailDataSource {
    override fun observeLineup(uuid: String): Flow<LineupEntity?> = flowOf(if (uuid == entity.uuid) entity else null)
    override val maps: Flow<List<MapEntity>> = flowOf(listOf(MapEntity("map-ascent", "亚海悬城")))
    override val agents: Flow<List<AgentEntity>> = flowOf(listOf(AgentEntity("agent-viper", "蝰蛇")))
    override fun abilities(agentUuid: String): Flow<List<AbilityEntity>> = flowOf(
        listOf(AbilityEntity("agent-viper_Ability2", "agent-viper", "Ability2", 2, "E", "毒幕")),
    )
    override val keepScreenOn: Flow<Boolean> = flowOf(true)
    override fun mediaFile(uuid: String, name: String): File = File(File(mediaRoot, uuid), name)
    override suspend fun delete(uuid: String) = Unit
    override suspend fun exportSingle(destUri: String, lineup: LineupEntity): ExportPackResult =
        ExportPackResult(File(mediaRoot, "out.zip"), 1, 100L)
}

private class FakeLookupDataSource(
    private val mapsFlow: MutableStateFlow<List<MapEntity>>,
    private val agentsFlow: MutableStateFlow<List<AgentEntity>>,
    private val prefsFlow: MutableStateFlow<ZvalPrefsSnapshot>,
    private val abilitiesByAgent: Map<String, List<AbilityEntity>>,
    private val lineupsList: List<LineupEntity>,
    private val mediaRoot: File,
) : LookupDataSource {
    override val maps: Flow<List<MapEntity>> = mapsFlow
    override val agents: Flow<List<AgentEntity>> = agentsFlow
    override val prefs: Flow<ZvalPrefsSnapshot> = prefsFlow
    override fun abilities(agentUuid: String): Flow<List<AbilityEntity>> = flowOf(abilitiesByAgent[agentUuid].orEmpty())
    override fun lineups(mapUuid: String, agentUuid: String): Flow<List<LineupEntity>> = flowOf(lineupsList)
    override suspend fun selectMap(uuid: String) {
        prefsFlow.value = prefsFlow.value.copy(selectedMapUuid = uuid)
    }
    override suspend fun selectAgent(uuid: String) {
        prefsFlow.value = prefsFlow.value.copy(selectedAgentUuid = uuid)
    }
    override suspend fun setShowCallouts(enabled: Boolean) {
        prefsFlow.value = prefsFlow.value.copy(showMinimapCallouts = enabled)
    }
    override fun mediaFile(uuid: String, name: String): File = File(File(mediaRoot, uuid), name)
}

private class FakeEditorDataSource(
    private val mediaRoot: File,
    private val existingLineups: Map<String, LineupEntity> = emptyMap(),
) : EditorDataSource {
    private val storage = MediaStorageManager(mediaRoot)
    var nextImportedClip: ImportedClipResult? = null
    var savedEntity: LineupEntity? = null
    val extractedAimTimes = mutableListOf<Long>()

    override val maps: Flow<List<MapEntity>> = flowOf(listOf(MapEntity("map-ascent", "亚海悬城")))
    override val agents: Flow<List<AgentEntity>> = flowOf(listOf(AgentEntity("agent-viper", "蝰蛇")))
    override fun abilities(agentUuid: String): Flow<List<AbilityEntity>> = flowOf(
        listOf(AbilityEntity("agent-viper_Ability2", "agent-viper", "Ability2", 2, "E", "毒幕")),
    )
    override fun observeCustomTags(category: String): Flow<List<CustomTagEntity>> = flowOf(emptyList())
    override suspend fun loadPresets(): PresetsDto = PresetsDto(listOf("A点", "B点"), listOf("站投", "跳投"))
    override suspend fun getLineup(uuid: String): LineupEntity? = existingLineups[uuid]
    override suspend fun saveLineup(entity: LineupEntity) {
        savedEntity = entity
    }
    override suspend fun addCustomTag(category: String, label: String) = Unit
    override fun mediaFile(uuid: String, fileName: String): File = storage.mediaFile(uuid, fileName)
    override fun deleteLineupMedia(uuid: String) {
        storage.deleteLineupMedia(uuid)
    }
    override suspend fun commitLineupMedia(targetUuid: String, sourceFiles: List<Pair<File, String>>) {
        storage.commitLineupMedia(targetUuid, sourceFiles)
    }
    override suspend fun importVideoClip(uriString: String, lineupUuid: String, aimTimeMs: Long?): ImportedClipResult {
        nextImportedClip?.let { return it }
        val dir = storage.lineupDir(lineupUuid).apply { mkdirs() }
        val clip = File(dir, "clip.mp4").apply { writeText("clip:$uriString") }
        val aim = File(dir, "aim.jpg").apply { writeText("aim@${aimTimeMs ?: 3500L}") }
        return ImportedClipResult(clip, aim, durationMs = 7000L, warnings = emptyList())
    }
    override suspend fun importStaticImage(uriString: String, lineupUuid: String, baseName: String): File =
        File(storage.lineupDir(lineupUuid).apply { mkdirs() }, "$baseName.jpg").apply { writeText("img:$uriString") }
    override suspend fun extractAimFrame(videoFile: File, timeMs: Long, outputJpg: File): Boolean {
        extractedAimTimes += timeMs
        outputJpg.parentFile?.mkdirs()
        outputJpg.writeText("aim@$timeMs")
        return true
    }
}
