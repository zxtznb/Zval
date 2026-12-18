package com.zval.lineups.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.Player
import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.AgentEntity
import com.zval.lineups.data.db.LineupEntity
import com.zval.lineups.data.db.MapEntity
import com.zval.lineups.data.transfer.DiagLogger
import com.zval.lineups.data.transfer.ExportPackResult
import com.zval.lineups.model.LineupDisplayTitleFormatter
import com.zval.lineups.model.MediaRole
import com.zval.lineups.model.MediaType
import com.zval.lineups.model.SourceUrlSanitizer
import com.zval.lineups.ui.LineupPresentation
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Thin seam over SharedPlayerHolder so the freeze state machine is testable without ExoPlayer. */
interface PlaybackControl {
    val player: Player?
    fun load(clip: File)
    fun play()
    fun pause()
    fun seekExactAndPause(positionMs: Long)
    fun resumeLoop()
    fun setSpeed(speed: Float)
    fun stopAndClear()
}

interface DetailDataSource {
    fun observeLineup(uuid: String): Flow<LineupEntity?>
    val maps: Flow<List<MapEntity>>
    val agents: Flow<List<AgentEntity>>
    fun abilities(agentUuid: String): Flow<List<AbilityEntity>>
    val keepScreenOn: Flow<Boolean>
    fun mediaFile(uuid: String, name: String): File
    suspend fun delete(uuid: String)
    suspend fun exportSingle(destUri: String, lineup: LineupEntity): ExportPackResult
}

data class DetailImage(val file: File, val label: String, val role: MediaRole)

data class DetailUiState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val lineup: LineupEntity? = null,
    val title: String = "",
    val subtitle: String = "",
    val side: String = "ANY",
    val sideLabel: String = "",
    val areaTargetLabel: String = "",
    val actionTags: List<String> = emptyList(),
    val note: String = "",
    val sourceUrl: String? = null,
    val isVideo: Boolean = true,
    val clipFile: File? = null,
    val aimFile: File? = null,
    val images: List<DetailImage> = emptyList(),
    val aimFocusX: Float = 0.5f,
    val aimFocusY: Float = 0.5f,
    val aimTimestampMs: Long = 0L,
    val durationMs: Long = 0L,
    val isAimFrozen: Boolean = false,
    val aimZoom: Float = 1f,
    val speed: Float = 1f,
    val isFullscreen: Boolean = false,
    val keepScreenOn: Boolean = true,
    val lastFreezeElapsedMs: Long? = null,
    val message: String? = null,
    val deleted: Boolean = false,
)

private data class Interaction(
    val isAimFrozen: Boolean = false,
    val aimZoom: Float = 1f,
    val speed: Float = 1f,
    val isFullscreen: Boolean = false,
    val lastFreezeElapsedMs: Long? = null,
    val message: String? = null,
    val isDeleting: Boolean = false,
    val deleted: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class DetailViewModel(
    private val lineupUuid: String,
    private val source: DetailDataSource,
    private val playback: PlaybackControl,
    private val diagLogger: DiagLogger,
    private val clockMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val interaction = MutableStateFlow(Interaction())
    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    val player: Player? get() = playback.player

    private var freezeStartedAtMs: Long? = null
    private var loadedClipPath: String? = null
    private var attached = false

    init {
        val lineupFlow = source.observeLineup(lineupUuid)
        val abilitiesFlow = lineupFlow.flatMapLatest { lu ->
            if (lu == null) flowOf(emptyList()) else source.abilities(lu.agentUuid)
        }
        viewModelScope.launch {
            combine(
                lineupFlow,
                source.maps,
                source.agents,
                abilitiesFlow,
                source.keepScreenOn,
            ) { lu, maps, agents, abilities, keepOn -> Snapshot(lu, maps, agents, abilities, keepOn) }
                .combine(interaction) { snap, inter -> build(snap, inter) }
                .collect { state ->
                    _uiState.value = state
                    if (attached) ensureClipLoaded(state)
                }
        }
    }

    private data class Snapshot(
        val lineup: LineupEntity?,
        val maps: List<MapEntity>,
        val agents: List<AgentEntity>,
        val abilities: List<AbilityEntity>,
        val keepScreenOn: Boolean,
    )

    private fun build(snap: Snapshot, inter: Interaction): DetailUiState {
        val lu = snap.lineup ?: return DetailUiState(
            loading = inter.isDeleting,
            notFound = !inter.deleted && !inter.isDeleting,
            deleted = inter.deleted,
            keepScreenOn = snap.keepScreenOn,
        )
        val mapName = snap.maps.firstOrNull { it.uuid == lu.mapUuid }?.displayName ?: LineupPresentation.UNKNOWN_MAP_LABEL
        val agentName = snap.agents.firstOrNull { it.uuid == lu.agentUuid }?.displayName ?: LineupPresentation.UNKNOWN_AGENT_LABEL
        val ability = snap.abilities.firstOrNull { it.id == lu.abilityId }
        val actions = LineupPresentation.actionTags(lu)
        val isVideo = lu.mediaType != MediaType.IMAGES.name
        val area = lu.areaTag?.takeIf { it.isNotBlank() }
        return DetailUiState(
            loading = false,
            lineup = lu,
            title = LineupDisplayTitleFormatter.format(lu.title, lu.areaTag, mapName, ability?.displayName ?: "", actions),
            subtitle = listOf(mapName, agentName, LineupPresentation.abilityShortLabel(ability)).joinToString(" · "),
            side = lu.side,
            sideLabel = LineupPresentation.sideLongLabel(lu.side),
            areaTargetLabel = listOfNotNull(area, LineupPresentation.targetLabel(lu.targetType)).joinToString(" · "),
            actionTags = actions,
            note = lu.note,
            sourceUrl = SourceUrlSanitizer.extractCleanUrl(lu.sourceUrl),
            isVideo = isVideo,
            clipFile = LineupPresentation.clipFileName(lu)?.let { source.mediaFile(lu.uuid, it) },
            aimFile = LineupPresentation.coverFileName(lu)?.let { source.mediaFile(lu.uuid, it) },
            images = LineupPresentation.imageFiles(lu).map {
                DetailImage(source.mediaFile(lu.uuid, it.file), LineupPresentation.imageRoleLabel(it.role), it.role)
            },
            aimFocusX = lu.aimFocusX.coerceIn(0f, 1f),
            aimFocusY = lu.aimFocusY.coerceIn(0f, 1f),
            aimTimestampMs = (lu.aimTimestampMs ?: 0L).coerceAtLeast(0L),
            durationMs = lu.durationMs ?: 0L,
            isAimFrozen = inter.isAimFrozen,
            aimZoom = inter.aimZoom,
            speed = inter.speed,
            isFullscreen = inter.isFullscreen,
            keepScreenOn = snap.keepScreenOn,
            lastFreezeElapsedMs = inter.lastFreezeElapsedMs,
            message = inter.message,
            deleted = inter.deleted,
        )
    }

    private fun ensureClipLoaded(state: DetailUiState) {
        val clip = state.clipFile ?: return
        if (!state.isVideo || loadedClipPath == clip.absolutePath) return
        loadedClipPath = clip.absolutePath
        playback.load(clip)
        playback.setSpeed(interaction.value.speed)
    }

    /** Called when the screen enters composition. */
    fun attach() {
        attached = true
        ensureClipLoaded(_uiState.value)
    }

    /** Called when the screen leaves composition: release decoder immediately (vivo/realme MediaCodec limits). */
    fun detach() {
        attached = false
        loadedClipPath = null
        playback.stopAndClear()
    }

    /**
     * Zero-latency freeze: both interaction state and _uiState flip synchronously (pre-decoded aim.jpg
     * is already warm in memory), while exact seek + pause runs on the shared player in parallel.
     */
    fun toggleAimFreeze() {
        val state = _uiState.value
        if (!state.isVideo) return
        if (!interaction.value.isAimFrozen) {
            freezeStartedAtMs = clockMs()
            interaction.update { it.copy(isAimFrozen = true, aimZoom = AIM_ZOOM) }
            _uiState.update { it.copy(isAimFrozen = true, aimZoom = AIM_ZOOM) }
            playback.seekExactAndPause(state.aimTimestampMs)
        } else {
            freezeStartedAtMs = null
            interaction.update { it.copy(isAimFrozen = false, aimZoom = 1f) }
            _uiState.update { it.copy(isAimFrozen = false, aimZoom = 1f) }
            playback.resumeLoop()
        }
    }

    /** Screen reports the first frame where the aim overlay is visible; logs AIM_FREEZE elapsedMs. */
    fun onAimOverlayPresented() {
        val start = freezeStartedAtMs ?: return
        freezeStartedAtMs = null
        val elapsed = (clockMs() - start).coerceAtLeast(0L)
        interaction.update { it.copy(lastFreezeElapsedMs = elapsed) }
        _uiState.update { it.copy(lastFreezeElapsedMs = elapsed) }
        viewModelScope.launch(ioDispatcher) {
            diagLogger.log("AIM_FREEZE", "elapsedMs=$elapsed uuid=$lineupUuid")
        }
    }

    fun togglePlayPause(isPlaying: Boolean) {
        if (interaction.value.isAimFrozen) {
            toggleAimFreeze()
            return
        }
        if (isPlaying) playback.pause() else playback.play()
    }

    fun toggleSlowMotion() {
        val next = if (interaction.value.speed == 1f) 0.5f else 1f
        interaction.update { it.copy(speed = next) }
        _uiState.update { it.copy(speed = next) }
        playback.setSpeed(next)
    }

    fun enterFullscreen() {
        interaction.update { it.copy(isFullscreen = true) }
        _uiState.update { it.copy(isFullscreen = true) }
    }

    fun exitFullscreen() {
        interaction.update { it.copy(isFullscreen = false) }
        _uiState.update { it.copy(isFullscreen = false) }
    }

    fun exportSingle(destUri: String) {
        val lu = _uiState.value.lineup ?: return
        viewModelScope.launch {
            val msg = runCatching { source.exportSingle(destUri, lu) }.fold(
                onSuccess = { res ->
                    when {
                        res.lineupCount == 0 -> res.warning ?: "导出失败：该点位媒体文件缺失，无法导出"
                        else -> res.warning ?: "已导出单条点位包（${res.lineupCount} 条）"
                    }
                },
                onFailure = { "导出失败：${it.message ?: it::class.java.simpleName}" },
            )
            interaction.update { it.copy(message = msg) }
        }
    }

    fun delete() {
        viewModelScope.launch {
            interaction.update { it.copy(isDeleting = true) }
            playback.stopAndClear()
            loadedClipPath = null
            runCatching { withContext(ioDispatcher) { source.delete(lineupUuid) } }
                .onSuccess { interaction.update { it.copy(isDeleting = false, deleted = true) } }
                .onFailure { e -> interaction.update { it.copy(isDeleting = false, message = "删除失败：${e.message}") } }
        }
    }

    fun consumeMessage() = interaction.update { it.copy(message = null) }

    override fun onCleared() {
        playback.stopAndClear()
        super.onCleared()
    }

    companion object {
        const val AIM_ZOOM = 2.0f
    }
}
