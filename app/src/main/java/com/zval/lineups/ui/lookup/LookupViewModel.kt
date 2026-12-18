package com.zval.lineups.ui.lookup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.AgentEntity
import com.zval.lineups.data.db.LineupEntity
import com.zval.lineups.data.db.MapEntity
import com.zval.lineups.data.prefs.ZvalPrefsSnapshot
import com.zval.lineups.model.LineupDisplayTitleFormatter
import com.zval.lineups.model.MapCallout
import com.zval.lineups.model.MediaType
import com.zval.lineups.model.Side
import com.zval.lineups.model.TargetType
import com.zval.lineups.model.ZvalJson
import com.zval.lineups.ui.LineupFilter
import com.zval.lineups.ui.LineupPresentation
import com.zval.lineups.ui.components.MinimapMarker
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer

/** Narrow data contract so the state machine runs in plain JVM tests (implemented over AppContainer). */
interface LookupDataSource {
    val maps: Flow<List<MapEntity>>
    val agents: Flow<List<AgentEntity>>
    val prefs: Flow<ZvalPrefsSnapshot>
    fun abilities(agentUuid: String): Flow<List<AbilityEntity>>

    /** Map + agent scoped query; side / ability / area filtering happens in memory via [LineupFilter]. */
    fun lineups(mapUuid: String, agentUuid: String): Flow<List<LineupEntity>>
    suspend fun selectMap(uuid: String)
    suspend fun selectAgent(uuid: String)
    suspend fun setShowCallouts(enabled: Boolean)
    fun mediaFile(uuid: String, name: String): File
}

enum class LookupViewMode { MINIMAP, CARDS }

data class LineupCardUi(
    val uuid: String,
    val title: String,
    val side: String,
    val sideLabel: String,
    val abilityLabel: String,
    val targetLabel: String,
    val actionTags: List<String>,
    val durationLabel: String,
    val mediaType: String,
    val imageCount: Int,
    val coverFile: File?,
    val agentKnown: Boolean,
    val agentLabel: String,
    val marker: MinimapMarker?,
) {
    /** Preview subtitle, e.g. 毒幕(E) · 进攻 · 站投 · 8.2s */
    val subtitle: String
        get() = listOfNotNull(
            abilityLabel,
            sideLabel,
            actionTags.firstOrNull(),
            if (mediaType == MediaType.VIDEO.name) durationLabel else "图文 $imageCount 张",
        ).joinToString(" · ")
}

data class LookupUiState(
    val isLoading: Boolean = true,
    val maps: List<MapEntity> = emptyList(),
    val agents: List<AgentEntity> = emptyList(),
    val selectedMapUuid: String? = null,
    val selectedMap: MapEntity? = null,
    val selectedAgentUuid: String? = null,
    val selectedAgent: AgentEntity? = null,
    val selectedAgentUnknown: Boolean = false,
    val selectedMapUnknown: Boolean = false,
    val abilities: List<AbilityEntity> = emptyList(),
    val side: Side? = null,
    val abilityId: String? = null,
    val areaTag: String? = null,
    val areaOptions: List<String> = emptyList(),
    val viewMode: LookupViewMode = LookupViewMode.MINIMAP,
    val totalForCombo: Int = 0,
    val lineups: List<LineupCardUi> = emptyList(),
    val markers: List<MinimapMarker> = emptyList(),
    val unplacedCount: Int = 0,
    val callouts: List<MapCallout> = emptyList(),
    val showCallouts: Boolean = false,
    val keepScreenOn: Boolean = true,
    val clusterLineups: List<LineupCardUi> = emptyList(),
) {
    val mapLabel: String
        get() = selectedMap?.displayName ?: if (selectedMapUnknown) LineupPresentation.UNKNOWN_MAP_LABEL else "选择地图"

    val agentLabel: String
        get() = selectedAgent?.displayName ?: if (selectedAgentUnknown) "未知英雄" else "选择英雄"

    val isComboEmpty: Boolean
        get() = !isLoading && totalForCombo == 0
}

private data class FilterState(
    val side: Side? = null,
    val abilityId: String? = null,
    val areaTag: String? = null,
    val viewMode: LookupViewMode = LookupViewMode.MINIMAP,
    val cluster: List<String> = emptyList(),
)

private data class Selection(
    val maps: List<MapEntity>,
    val agents: List<AgentEntity>,
    val prefs: ZvalPrefsSnapshot,
    val mapUuid: String?,
    val agentUuid: String?,
)

@OptIn(ExperimentalCoroutinesApi::class)
class LookupViewModel(
    private val source: LookupDataSource,
) : ViewModel() {
    private val filters = MutableStateFlow(FilterState())

    private val selection: Flow<Selection> = combine(source.maps, source.agents, source.prefs) { maps, agents, prefs ->
        Selection(
            maps = maps,
            agents = agents,
            prefs = prefs,
            mapUuid = prefs.selectedMapUuid ?: maps.firstOrNull()?.uuid,
            agentUuid = prefs.selectedAgentUuid ?: agents.firstOrNull()?.uuid,
        )
    }

    private val abilitiesFlow: Flow<List<AbilityEntity>> = selection
        .map { it.agentUuid }
        .distinctUntilChanged()
        .flatMapLatest { uuid -> if (uuid == null) flowOf(emptyList()) else source.abilities(uuid) }

    private val lineupsFlow: Flow<List<LineupEntity>> = selection
        .map { it.mapUuid to it.agentUuid }
        .distinctUntilChanged()
        .flatMapLatest { (mapUuid, agentUuid) ->
            if (mapUuid == null || agentUuid == null) flowOf(emptyList()) else source.lineups(mapUuid, agentUuid)
        }

    val uiState: StateFlow<LookupUiState> = combine(selection, abilitiesFlow, lineupsFlow, filters) { sel, abilities, lineups, f ->
        buildState(sel, abilities, lineups, f)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LookupUiState())

    private fun buildState(
        sel: Selection,
        abilities: List<AbilityEntity>,
        all: List<LineupEntity>,
        f: FilterState,
    ): LookupUiState {
        val map = sel.maps.firstOrNull { it.uuid == sel.mapUuid }
        val agent = sel.agents.firstOrNull { it.uuid == sel.agentUuid }
        val abilityById = abilities.associateBy { it.id }
        val agentKnown = agent != null
        val agentLabel = agent?.displayName ?: LineupPresentation.UNKNOWN_AGENT_LABEL
        val mapName = map?.displayName ?: LineupPresentation.UNKNOWN_MAP_LABEL

        val filtered = LineupFilter.apply(all, f.side, f.abilityId, f.areaTag)
        val cards = filtered.map { lu -> toCard(lu, abilityById[lu.abilityId], mapName, agentKnown, agentLabel) }
        val cardsById = cards.associateBy { it.uuid }
        val areaOptions = all.mapNotNull { it.areaTag?.takeIf { tag -> tag.isNotBlank() } }.distinct().sorted()
        val callouts = map?.let { decodeCallouts(it.calloutsJson) }.orEmpty()

        return LookupUiState(
            isLoading = false,
            maps = sel.maps,
            agents = sel.agents,
            selectedMapUuid = sel.mapUuid,
            selectedMap = map,
            selectedAgentUuid = sel.agentUuid,
            selectedAgent = agent,
            selectedAgentUnknown = sel.agentUuid != null && agent == null && sel.agents.isNotEmpty(),
            selectedMapUnknown = sel.mapUuid != null && map == null && sel.maps.isNotEmpty(),
            abilities = LineupPresentation.filterableAbilities(abilities),
            side = f.side,
            abilityId = f.abilityId,
            areaTag = f.areaTag,
            areaOptions = areaOptions,
            viewMode = f.viewMode,
            totalForCombo = all.size,
            lineups = cards,
            markers = cards.mapNotNull { it.marker },
            unplacedCount = cards.count { it.marker == null },
            callouts = callouts,
            showCallouts = sel.prefs.showMinimapCallouts,
            keepScreenOn = sel.prefs.keepScreenOn,
            clusterLineups = f.cluster.mapNotNull { cardsById[it] },
        )
    }

    private fun toCard(
        lu: LineupEntity,
        ability: AbilityEntity?,
        mapName: String,
        agentKnown: Boolean,
        agentLabel: String,
    ): LineupCardUi {
        val actions = LineupPresentation.actionTags(lu)
        val abilityLabel = LineupPresentation.abilityShortLabel(ability)
        val cover = LineupPresentation.coverFileName(lu)?.let { source.mediaFile(lu.uuid, it) }
        val targetType = if (lu.targetType == TargetType.WALL.name) TargetType.WALL else TargetType.POINT
        val marker = if (LineupPresentation.anchorOf(lu) != null) {
            MinimapMarker(
                id = lu.uuid,
                targetType = targetType,
                standX = lu.standX,
                standY = lu.standY,
                landX = lu.landX,
                landY = lu.landY,
                wallEndX = lu.wallEndX,
                wallEndY = lu.wallEndY,
            )
        } else {
            null
        }
        return LineupCardUi(
            uuid = lu.uuid,
            title = LineupDisplayTitleFormatter.format(
                rawTitle = lu.title,
                areaTag = lu.areaTag,
                mapName = mapName,
                abilityName = ability?.displayName ?: LineupPresentation.UNKNOWN_ABILITY_LABEL,
                actionTags = actions,
            ),
            side = lu.side,
            sideLabel = LineupPresentation.sideLabel(lu.side),
            abilityLabel = abilityLabel,
            targetLabel = LineupPresentation.targetLabel(lu.targetType),
            actionTags = actions,
            durationLabel = LineupPresentation.formatSeconds(lu.durationMs),
            mediaType = lu.mediaType,
            imageCount = LineupPresentation.imageFiles(lu).size,
            coverFile = cover,
            agentKnown = agentKnown,
            agentLabel = agentLabel,
            marker = marker,
        )
    }

    private fun decodeCallouts(json: String): List<MapCallout> =
        runCatching { ZvalJson.decodeFromString(ListSerializer(MapCallout.serializer()), json) }.getOrDefault(emptyList())

    fun selectMap(uuid: String) {
        filters.update { it.copy(areaTag = null, cluster = emptyList()) }
        viewModelScope.launch { source.selectMap(uuid) }
    }

    fun selectAgent(uuid: String) {
        filters.update { it.copy(abilityId = null, cluster = emptyList()) }
        viewModelScope.launch { source.selectAgent(uuid) }
    }

    fun setSide(side: Side?) = filters.update { it.copy(side = side, cluster = emptyList()) }

    /** Tapping the active ability again clears the ability filter. */
    fun toggleAbility(abilityId: String) = filters.update {
        it.copy(abilityId = if (it.abilityId == abilityId) null else abilityId, cluster = emptyList())
    }

    fun toggleArea(areaTag: String) = filters.update {
        it.copy(areaTag = if (it.areaTag == areaTag) null else areaTag, cluster = emptyList())
    }

    fun setViewMode(mode: LookupViewMode) = filters.update { it.copy(viewMode = mode) }

    fun selectCluster(uuids: List<String>) = filters.update { it.copy(cluster = uuids) }

    fun clearCluster() = filters.update { it.copy(cluster = emptyList()) }

    fun toggleCallouts() {
        val next = !uiState.value.showCallouts
        viewModelScope.launch { source.setShowCallouts(next) }
    }
}
