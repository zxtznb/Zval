package com.zval.lineups.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.AgentEntity
import com.zval.lineups.data.db.CustomTagEntity
import com.zval.lineups.data.db.LineupEntity
import com.zval.lineups.data.db.MapEntity
import com.zval.lineups.data.media.ImportedClipResult
import com.zval.lineups.model.MapCallout
import com.zval.lineups.model.MediaFileEntry
import com.zval.lineups.model.MediaRole
import com.zval.lineups.model.MediaType
import com.zval.lineups.model.MediaWarning
import com.zval.lineups.model.PresetsDto
import com.zval.lineups.model.Side
import com.zval.lineups.model.SourceUrlSanitizer
import com.zval.lineups.model.TargetType
import com.zval.lineups.model.ZvalJson
import com.zval.lineups.ui.LineupPresentation
import com.zval.lineups.ui.components.MinimapPickStep
import com.zval.lineups.ui.components.Point2D
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer

interface EditorDataSource {
    val maps: Flow<List<MapEntity>>
    val agents: Flow<List<AgentEntity>>
    fun abilities(agentUuid: String): Flow<List<AbilityEntity>>
    fun observeCustomTags(category: String): Flow<List<CustomTagEntity>>
    suspend fun loadPresets(): PresetsDto
    suspend fun getLineup(uuid: String): LineupEntity?
    suspend fun saveLineup(entity: LineupEntity)
    suspend fun addCustomTag(category: String, label: String)
    fun mediaFile(uuid: String, fileName: String): File
    fun deleteLineupMedia(uuid: String)
    suspend fun commitLineupMedia(targetUuid: String, sourceFiles: List<Pair<File, String>>)
    suspend fun importVideoClip(uriString: String, lineupUuid: String, aimTimeMs: Long?): ImportedClipResult
    suspend fun importStaticImage(uriString: String, lineupUuid: String, baseName: String): File
    suspend fun extractAimFrame(videoFile: File, timeMs: Long, outputJpg: File): Boolean
}

data class ImageSlotItem(
    val role: MediaRole,
    val fileName: String,
    val file: File,
    val version: Int = 0,
)

data class EditorUiState(
    val isEditing: Boolean = false,
    val draftUuid: String = "",
    val maps: List<MapEntity> = emptyList(),
    val agents: List<AgentEntity> = emptyList(),
    val abilities: List<AbilityEntity> = emptyList(),
    val areaPresets: List<String> = emptyList(),
    val actionPresets: List<String> = emptyList(),
    val mediaType: MediaType = MediaType.VIDEO,
    val clipFile: File? = null,
    val aimFile: File? = null,
    val aimPreviewVersion: Int = 0,
    val durationMs: Long = 0L,
    val aimTimestampMs: Long = 0L,
    val aimFocusX: Float = 0.5f,
    val aimFocusY: Float = 0.5f,
    val mediaWarnings: List<MediaWarning> = emptyList(),
    val images: Map<MediaRole, ImageSlotItem> = emptyMap(),
    val mapUuid: String = "",
    val agentUuid: String = "",
    val abilityId: String = "",
    val side: Side = Side.ATTACK,
    val title: String = "",
    val areaTag: String? = null,
    val actionTags: List<String> = emptyList(),
    val targetType: TargetType = TargetType.POINT,
    val stand: Point2D? = null,
    val land: Point2D? = null,
    val wallEnd: Point2D? = null,
    val note: String = "",
    val sourceUrl: String = "",
    val isImportingMedia: Boolean = false,
    val isExtractingAimFrame: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val savedUuid: String? = null,
) {
    val selectedMap: MapEntity? get() = maps.firstOrNull { it.uuid == mapUuid }
    val selectedAgent: AgentEntity? get() = agents.firstOrNull { it.uuid == agentUuid }
    val selectedAbility: AbilityEntity? get() = abilities.firstOrNull { it.id == abilityId }

    val callouts: List<MapCallout>
        get() = selectedMap?.let {
            runCatching { ZvalJson.decodeFromString(ListSerializer(MapCallout.serializer()), it.calloutsJson) }
                .getOrDefault(emptyList())
        }.orEmpty()

    val minimapSummary: String
        get() = when (targetType) {
            TargetType.WALL -> {
                val count = listOfNotNull(stand, land, wallEnd).size
                when {
                    land != null && wallEnd != null -> "已标 墙线 $count 锚点（点此修改）"
                    count > 0 -> "墙线未标完整（需起点与终点）"
                    else -> "未标点（可选 · 点此在小地图标点）"
                }
            }
            TargetType.POINT -> {
                when {
                    stand != null && land != null -> "已标 站位 + 单点落点（点此修改）"
                    land != null -> "已标 单点落点（点此修改）"
                    else -> "未标点（可选 · 点此在小地图标点）"
                }
            }
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModel(
    private val existingUuid: String?,
    private val initialMapUuid: String?,
    private val initialAgentUuid: String?,
    private val source: EditorDataSource,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val aimDebounceMs: Long = 220L,
) : ViewModel() {
    private val isEditingExisting = !existingUuid.isNullOrBlank()
    private val draftUuid = existingUuid?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
    /**
     * Isolated staging folder name for media writes. For brand-new lineups this equals [draftUuid];
     * for editing existing lineups it uses a separate `.edit_*` folder so Cancel never mutates live media.
     */
    private val mediaWorkUuid = if (isEditingExisting) {
        ".edit_${draftUuid}_${UUID.randomUUID().toString().take(8)}"
    } else {
        draftUuid
    }
    private val _uiState = MutableStateFlow(
        EditorUiState(
            isEditing = isEditingExisting,
            draftUuid = draftUuid,
            mapUuid = initialMapUuid.orEmpty(),
            agentUuid = initialAgentUuid.orEmpty(),
        ),
    )
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private var createdAt: Long = 0L
    private var hasDraftMediaOnDisk = false
    private var mediaMutated = false
    private var lastExtractedAimMs: Long? = null
    private var aimExtractJob: Job? = null

    init {
        viewModelScope.launch {
            val presets = withContext(ioDispatcher) { source.loadPresets() }
            val existing = existingUuid?.takeIf { it.isNotBlank() }?.let { withContext(ioDispatcher) { source.getLineup(it) } }
            if (existing != null) {
                createdAt = existing.createdAt
                val mediaType = runCatching { MediaType.valueOf(existing.mediaType) }.getOrDefault(MediaType.VIDEO)
                val files = LineupPresentation.mediaFiles(existing)
                val clipFile = files.firstOrNull { it.role == MediaRole.CLIP }?.let { source.mediaFile(existing.uuid, it.file) }?.takeIf { it.exists() }
                val aimFile = files.firstOrNull { it.role == MediaRole.AIM_FRAME }?.let { source.mediaFile(existing.uuid, it.file) }?.takeIf { it.exists() }
                val imageMap = files
                    .filter { it.role == MediaRole.STAND || it.role == MediaRole.AIM || it.role == MediaRole.LAND }
                    .associate { mf -> mf.role to ImageSlotItem(mf.role, mf.file, source.mediaFile(existing.uuid, mf.file)) }
                val targetType = runCatching { TargetType.valueOf(existing.targetType) }.getOrDefault(TargetType.POINT)
                val side = runCatching { Side.valueOf(existing.side) }.getOrDefault(Side.ATTACK)
                val aimTimestamp = (existing.aimTimestampMs ?: 0L).coerceAtLeast(0L)
                if (aimFile != null) {
                    lastExtractedAimMs = aimTimestamp
                }
                _uiState.update {
                    it.copy(
                        mediaType = mediaType,
                        clipFile = clipFile,
                        aimFile = aimFile,
                        durationMs = existing.durationMs ?: 0L,
                        aimTimestampMs = aimTimestamp,
                        aimFocusX = existing.aimFocusX.coerceIn(0f, 1f),
                        aimFocusY = existing.aimFocusY.coerceIn(0f, 1f),
                        images = imageMap,
                        mapUuid = existing.mapUuid,
                        agentUuid = existing.agentUuid,
                        abilityId = existing.abilityId,
                        side = side,
                        title = existing.title,
                        areaTag = existing.areaTag,
                        actionTags = LineupPresentation.actionTags(existing),
                        targetType = targetType,
                        stand = if (existing.standX != null && existing.standY != null) Point2D(existing.standX, existing.standY) else null,
                        land = if (existing.landX != null && existing.landY != null) Point2D(existing.landX, existing.landY) else null,
                        wallEnd = if (existing.wallEndX != null && existing.wallEndY != null) Point2D(existing.wallEndX, existing.wallEndY) else null,
                        note = existing.note,
                        sourceUrl = existing.sourceUrl.orEmpty(),
                    )
                }
            }

            combine(
                source.maps,
                source.agents,
                source.observeCustomTags("AREA"),
                source.observeCustomTags("ACTION"),
            ) { maps, agents, customAreas, customActions ->
                ReferenceBundle(maps, agents, customAreas, customActions)
            }.collect { ref ->
                val mergedAreas = (presets.areas + ref.customAreas.map { it.label }).distinct()
                val mergedActions = (presets.actions + ref.customActions.map { it.label }).distinct()
                _uiState.update { cur ->
                    val resolvedMap = cur.mapUuid.ifBlank { ref.maps.firstOrNull()?.uuid.orEmpty() }
                    val resolvedAgent = cur.agentUuid.ifBlank { ref.agents.firstOrNull()?.uuid.orEmpty() }
                    cur.copy(
                        maps = ref.maps,
                        agents = ref.agents,
                        areaPresets = mergedAreas,
                        actionPresets = mergedActions,
                        mapUuid = resolvedMap,
                        agentUuid = resolvedAgent,
                    )
                }
            }
        }

        viewModelScope.launch {
            _uiState.map { it.agentUuid }
                .distinctUntilChanged()
                .flatMapLatest { uuid -> if (uuid.isBlank()) flowOf(emptyList()) else source.abilities(uuid) }
                .collect { raw ->
                    val filterable = LineupPresentation.filterableAbilities(raw)
                    _uiState.update { cur ->
                        val resolvedAbility = when {
                            filterable.any { it.id == cur.abilityId } -> cur.abilityId
                            filterable.isEmpty() && cur.isEditing && cur.abilityId.isNotBlank() -> cur.abilityId
                            else -> filterable.firstOrNull()?.id.orEmpty()
                        }
                        cur.copy(abilities = filterable, abilityId = resolvedAbility)
                    }
                }
        }
    }

    private data class ReferenceBundle(
        val maps: List<MapEntity>,
        val agents: List<AgentEntity>,
        val customAreas: List<CustomTagEntity>,
        val customActions: List<CustomTagEntity>,
    )

    fun setMediaType(type: MediaType) = _uiState.update { cur ->
        if (cur.mediaType != type) mediaMutated = true
        cur.copy(mediaType = type, errorMessage = null)
    }

    fun importVideoClip(uriString: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingMedia = true, errorMessage = null) }
            runCatching {
                withContext(ioDispatcher) { source.importVideoClip(uriString, mediaWorkUuid, null) }
            }.onSuccess { result ->
                hasDraftMediaOnDisk = true
                mediaMutated = true
                val defaultAimMs = (result.durationMs / 2L).coerceAtLeast(0L)
                lastExtractedAimMs = if (result.aimFile.exists()) defaultAimMs else null
                _uiState.update {
                    it.copy(
                        mediaType = MediaType.VIDEO,
                        clipFile = result.clipFile,
                        aimFile = result.aimFile,
                        aimPreviewVersion = it.aimPreviewVersion + 1,
                        durationMs = result.durationMs,
                        aimTimestampMs = defaultAimMs,
                        mediaWarnings = result.warnings,
                        isImportingMedia = false,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isImportingMedia = false, errorMessage = "导入短片失败：${err.message ?: err::class.java.simpleName}")
                }
            }
        }
    }

    fun importImageSlot(role: MediaRole, uriString: String) {
        val baseName = when (role) {
            MediaRole.STAND -> "img_1_stand"
            MediaRole.AIM -> "img_2_aim"
            MediaRole.LAND -> "img_3_land"
            else -> "img_extra"
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingMedia = true, errorMessage = null) }
            runCatching {
                withContext(ioDispatcher) { source.importStaticImage(uriString, mediaWorkUuid, baseName) }
            }.onSuccess { file ->
                hasDraftMediaOnDisk = true
                mediaMutated = true
                _uiState.update { cur ->
                    val nextVersion = (cur.images[role]?.version ?: 0) + 1
                    val updated = cur.images.toMutableMap().apply {
                        put(role, ImageSlotItem(role = role, fileName = file.name, file = file, version = nextVersion))
                    }
                    cur.copy(mediaType = MediaType.IMAGES, images = updated, isImportingMedia = false)
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isImportingMedia = false, errorMessage = "导入图片失败：${err.message ?: err::class.java.simpleName}")
                }
            }
        }
    }

    fun removeImageSlot(role: MediaRole) {
        mediaMutated = true
        _uiState.update { cur ->
            val updated = cur.images.toMutableMap().apply { remove(role) }
            cur.copy(images = updated)
        }
    }

    /** Debounced frame preview extraction on IO when dragging the aim timestamp slider. */
    fun setAimTimestampMs(ms: Long) {
        val state = _uiState.value
        val clamped = ms.coerceIn(0L, state.durationMs.coerceAtLeast(0L))
        _uiState.update { it.copy(aimTimestampMs = clamped) }
        val clip = state.clipFile ?: return
        aimExtractJob?.cancel()
        aimExtractJob = viewModelScope.launch {
            delay(aimDebounceMs)
            val aimOut = source.mediaFile(mediaWorkUuid, "aim.jpg")
            _uiState.update { it.copy(isExtractingAimFrame = true) }
            val ok = runCatching {
                withContext(ioDispatcher) { source.extractAimFrame(clip, clamped, aimOut) }
            }.getOrDefault(false)
            if (ok) {
                hasDraftMediaOnDisk = true
                mediaMutated = true
                lastExtractedAimMs = clamped
            }
            _uiState.update {
                it.copy(
                    isExtractingAimFrame = false,
                    aimFile = if (ok) aimOut else it.aimFile,
                    aimPreviewVersion = if (ok) it.aimPreviewVersion + 1 else it.aimPreviewVersion,
                )
            }
        }
    }

    fun setAimFocus(x: Float, y: Float) {
        _uiState.update {
            it.copy(
                aimFocusX = x.coerceIn(0f, 1f),
                aimFocusY = y.coerceIn(0f, 1f),
            )
        }
    }

    fun setMap(mapUuid: String) = _uiState.update {
        val mapChanged = it.mapUuid != mapUuid
        it.copy(
            mapUuid = mapUuid,
            stand = if (mapChanged) null else it.stand,
            land = if (mapChanged) null else it.land,
            wallEnd = if (mapChanged) null else it.wallEnd,
            errorMessage = null,
        )
    }

    fun setAgent(agentUuid: String) = _uiState.update {
        val changed = it.agentUuid != agentUuid
        it.copy(
            agentUuid = agentUuid,
            abilityId = if (changed) "" else it.abilityId,
            errorMessage = null,
        )
    }

    fun setAbility(abilityId: String) = _uiState.update { it.copy(abilityId = abilityId, errorMessage = null) }

    fun setSide(side: Side) = _uiState.update { it.copy(side = side, errorMessage = null) }

    fun setTitle(title: String) = _uiState.update { it.copy(title = title) }

    fun toggleAreaTag(tag: String) = _uiState.update {
        it.copy(areaTag = if (it.areaTag == tag) null else tag)
    }

    fun toggleActionTag(tag: String) = _uiState.update { cur ->
        val next = if (tag in cur.actionTags) cur.actionTags - tag else cur.actionTags + tag
        cur.copy(actionTags = next)
    }

    fun addCustomTag(category: String, rawLabel: String) {
        val label = rawLabel.trim()
        if (label.isEmpty()) return
        viewModelScope.launch {
            withContext(ioDispatcher) { source.addCustomTag(category, label) }
            if (category == "AREA") {
                _uiState.update { it.copy(areaTag = label) }
            } else if (category == "ACTION") {
                _uiState.update { cur ->
                    val next = if (label in cur.actionTags) cur.actionTags else cur.actionTags + label
                    cur.copy(actionTags = next)
                }
            }
        }
    }

    fun setNote(note: String) = _uiState.update { it.copy(note = note) }

    fun setSourceUrl(raw: String) = _uiState.update { it.copy(sourceUrl = raw) }

    /** Extract clean http(s) URL when the field loses focus. */
    fun sanitizeSourceUrlOnBlur() {
        val cleaned = SourceUrlSanitizer.extractCleanUrl(_uiState.value.sourceUrl)
        if (cleaned != null) _uiState.update { it.copy(sourceUrl = cleaned) }
    }

    fun setMinimapCoordinates(
        targetType: TargetType,
        stand: Point2D?,
        land: Point2D?,
        wallEnd: Point2D?,
    ) {
        _uiState.update {
            it.copy(
                targetType = targetType,
                stand = stand?.clamped(),
                land = land?.clamped(),
                wallEnd = if (targetType == TargetType.WALL) wallEnd?.clamped() else null,
                errorMessage = null,
            )
        }
    }

    fun clearMinimapCoordinates() {
        _uiState.update { it.copy(stand = null, land = null, wallEnd = null) }
    }

    fun validateForSave(state: EditorUiState = _uiState.value): String? {
        if (state.mediaType == MediaType.VIDEO && state.clipFile == null) {
            return "请先选择一段相册短片，或切换为静态图模式"
        }
        if (state.mediaType == MediaType.IMAGES && state.images.isEmpty()) {
            return "请至少选择 1 张截图（最多 3 张）"
        }
        if (state.mapUuid.isBlank()) return "请选择地图"
        if (state.agentUuid.isBlank()) return "请选择英雄"
        if (state.abilityId.isBlank()) return "请选择技能槽位"
        val minimapError = validateMinimap(state.targetType, state.stand, state.land, state.wallEnd, requireAny = false)
        if (minimapError != null) return minimapError
        return null
    }

    fun save() {
        val state = _uiState.value
        val validationError = validateForSave(state)
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching {
                aimExtractJob?.cancelAndJoin()
                val currentState = _uiState.value
                val mediaEntries = withContext(ioDispatcher) {
                    if (currentState.mediaType == MediaType.VIDEO) {
                        val clip = requireNotNull(currentState.clipFile)
                        val needsAimExtract = currentState.aimFile == null ||
                            !currentState.aimFile.exists() ||
                            lastExtractedAimMs != currentState.aimTimestampMs
                        val aimFile = if (needsAimExtract) {
                            val out = source.mediaFile(mediaWorkUuid, "aim.jpg")
                            val extracted = source.extractAimFrame(clip, currentState.aimTimestampMs, out)
                            if (extracted) {
                                hasDraftMediaOnDisk = true
                                mediaMutated = true
                                lastExtractedAimMs = currentState.aimTimestampMs
                                out
                            } else {
                                currentState.aimFile?.takeIf { it.exists() }
                            }
                        } else {
                            currentState.aimFile
                        }
                        val commitList = buildList {
                            add(clip to clip.name)
                            if (aimFile != null && aimFile.exists()) {
                                add(aimFile to "aim.jpg")
                            }
                        }
                        if (mediaMutated || mediaWorkUuid != draftUuid && hasDraftMediaOnDisk) {
                            source.commitLineupMedia(draftUuid, commitList)
                        }
                        buildList {
                            add(MediaFileEntry(file = clip.name, role = MediaRole.CLIP))
                            if (aimFile != null && aimFile.exists()) {
                                add(MediaFileEntry(file = "aim.jpg", role = MediaRole.AIM_FRAME))
                            }
                        }
                    } else {
                        val activeSlots = listOf(MediaRole.STAND, MediaRole.AIM, MediaRole.LAND)
                            .mapNotNull { currentState.images[it] }
                        if (mediaMutated || mediaWorkUuid != draftUuid && hasDraftMediaOnDisk) {
                            source.commitLineupMedia(
                                draftUuid,
                                activeSlots.map { it.file to it.fileName },
                            )
                        }
                        activeSlots.map { MediaFileEntry(file = it.fileName, role = it.role) }
                    }
                }

                val now = System.currentTimeMillis()
                val entity = LineupEntity(
                    uuid = draftUuid,
                    title = currentState.title.trim(),
                    mapUuid = currentState.mapUuid,
                    agentUuid = currentState.agentUuid,
                    abilityId = currentState.abilityId,
                    side = currentState.side.name,
                    areaTag = currentState.areaTag?.takeIf { it.isNotBlank() },
                    actionTagsJson = ZvalJson.encodeToString(ListSerializer(String.serializer()), currentState.actionTags),
                    note = currentState.note.trim(),
                    sourceUrl = SourceUrlSanitizer.extractCleanUrl(currentState.sourceUrl),
                    mediaType = currentState.mediaType.name,
                    mediaFilesJson = ZvalJson.encodeToString(ListSerializer(MediaFileEntry.serializer()), mediaEntries),
                    durationMs = if (currentState.mediaType == MediaType.VIDEO) currentState.durationMs else null,
                    aimTimestampMs = if (currentState.mediaType == MediaType.VIDEO) currentState.aimTimestampMs else null,
                    aimFocusX = currentState.aimFocusX.coerceIn(0f, 1f),
                    aimFocusY = currentState.aimFocusY.coerceIn(0f, 1f),
                    targetType = currentState.targetType.name,
                    standX = currentState.stand?.x?.coerceIn(0f, 1f),
                    standY = currentState.stand?.y?.coerceIn(0f, 1f),
                    landX = currentState.land?.x?.coerceIn(0f, 1f),
                    landY = currentState.land?.y?.coerceIn(0f, 1f),
                    wallEndX = if (currentState.targetType == TargetType.WALL) currentState.wallEnd?.x?.coerceIn(0f, 1f) else null,
                    wallEndY = if (currentState.targetType == TargetType.WALL) currentState.wallEnd?.y?.coerceIn(0f, 1f) else null,
                    createdAt = if (createdAt > 0L) createdAt else now,
                    updatedAt = now,
                )
                withContext(ioDispatcher) {
                    source.saveLineup(entity)
                    if (mediaWorkUuid != draftUuid && hasDraftMediaOnDisk) {
                        source.deleteLineupMedia(mediaWorkUuid)
                    }
                }
            }.onSuccess {
                hasDraftMediaOnDisk = false
                mediaMutated = false
                _uiState.update { it.copy(isSaving = false, savedUuid = draftUuid) }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = "保存失败：${err.message ?: err::class.java.simpleName}")
                }
            }
        }
    }

    /**
     * Clean up unsaved draft media folder off the main thread.
     * For new lineups this removes the unsaved [draftUuid] dir; for edit mode it removes only the
     * isolated `.edit_*` staging dir, leaving the live lineup's media untouched.
     */
    fun discardDraftIfNew() {
        if (hasDraftMediaOnDisk && _uiState.value.savedUuid == null) {
            hasDraftMediaOnDisk = false
            val toDelete = mediaWorkUuid
            CoroutineScope(SupervisorJob() + ioDispatcher).launch {
                source.deleteLineupMedia(toDelete)
            }
        }
    }

    fun consumeError() = _uiState.update { it.copy(errorMessage = null) }

    override fun onCleared() {
        aimExtractJob?.cancel()
        discardDraftIfNew()
        super.onCleared()
    }

    companion object {
        fun validateMinimap(
            targetType: TargetType,
            stand: Point2D?,
            land: Point2D?,
            wallEnd: Point2D?,
            requireAny: Boolean,
        ): String? = when (targetType) {
            TargetType.WALL -> when {
                !requireAny && stand == null && land == null && wallEnd == null -> null
                land == null || wallEnd == null -> "墙体模式必须同时标记墙起点和墙终点"
                else -> null
            }
            TargetType.POINT -> when {
                stand != null && land == null -> "已标记站位，请继续标记落点位置"
                requireAny && land == null -> "请点击小地图标记落点位置"
                else -> null
            }
        }

        /** Next suggested placement step after tapping the minimap inside the picker dialog. */
        fun nextPickStep(targetType: TargetType, current: MinimapPickStep): MinimapPickStep = when (targetType) {
            TargetType.POINT -> when (current) {
                MinimapPickStep.STAND -> MinimapPickStep.LAND
                MinimapPickStep.LAND, MinimapPickStep.WALL_END -> MinimapPickStep.LAND
            }
            TargetType.WALL -> when (current) {
                MinimapPickStep.STAND -> MinimapPickStep.LAND
                MinimapPickStep.LAND -> MinimapPickStep.WALL_END
                MinimapPickStep.WALL_END -> MinimapPickStep.WALL_END
            }
        }

        private fun Point2D.clamped() = Point2D(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
    }
}
