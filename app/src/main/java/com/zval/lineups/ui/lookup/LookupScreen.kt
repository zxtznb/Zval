package com.zval.lineups.ui.lookup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.zval.lineups.R
import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.AgentEntity
import com.zval.lineups.data.db.MapEntity
import com.zval.lineups.model.MediaType
import com.zval.lineups.model.Side
import com.zval.lineups.ui.LineupPresentation
import com.zval.lineups.ui.components.KeepScreenOnEffect
import com.zval.lineups.ui.components.MinimapCanvas
import com.zval.lineups.ui.components.PillShape
import com.zval.lineups.ui.components.PrimaryActionButton
import com.zval.lineups.ui.components.SecondaryActionButton
import com.zval.lineups.ui.components.ZvalCard
import com.zval.lineups.ui.components.ZvalIconButton
import com.zval.lineups.ui.components.ZvalPill
import com.zval.lineups.ui.theme.MinTouchTarget
import com.zval.lineups.ui.theme.ZvalColors
import com.zval.lineups.ui.theme.ZvalType
import java.util.Locale

private enum class SelectorSheet { NONE, MAP, AGENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookupScreen(
    viewModel: LookupViewModel,
    onOpenDetail: (String) -> Unit,
    onOpenEditor: (mapUuid: String?, agentUuid: String?) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var activeSheet by remember { mutableStateOf(SelectorSheet.NONE) }
    var currentZoom by remember { mutableFloatStateOf(1f) }

    KeepScreenOnEffect(enabled = state.keepScreenOn)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZvalColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        MatchLockBar(
            map = state.selectedMap,
            mapLabel = state.mapLabel,
            agent = state.selectedAgent,
            agentLabel = state.agentLabel,
            onPickMap = { activeSheet = SelectorSheet.MAP },
            onPickAgent = { activeSheet = SelectorSheet.AGENT },
            onOpenSettings = onOpenSettings,
        )

        if (state.selectedAgentUnknown || state.selectedMapUnknown) {
            UnknownDataBanner(
                message = LineupPresentation.unknownDataBannerLabel(
                    unknownMap = state.selectedMapUnknown,
                    unknownAgent = state.selectedAgentUnknown,
                ),
                onOpenSettings = onOpenSettings,
            )
        }

        SideAndViewRow(
            selectedSide = state.side,
            viewMode = state.viewMode,
            onSelectSide = viewModel::setSide,
            onSelectViewMode = viewModel::setViewMode,
        )

        if (state.abilities.isNotEmpty()) {
            AbilitySlotBar(
                abilities = state.abilities,
                selectedAbilityId = state.abilityId,
                onToggleAbility = viewModel::toggleAbility,
            )
        }

        if (state.areaOptions.isNotEmpty()) {
            AreaFilterRow(
                areas = state.areaOptions,
                selectedArea = state.areaTag,
                onToggleArea = viewModel::toggleArea,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                state.isComboEmpty -> EmptyComboGuide(
                    onAddFirst = { onOpenEditor(state.selectedMapUuid, state.selectedAgentUuid) },
                    onOpenImport = onOpenSettings,
                )

                state.viewMode == LookupViewMode.MINIMAP -> MinimapLookupBody(
                    state = state,
                    currentZoom = currentZoom,
                    onScaleChanged = { currentZoom = it },
                    onToggleCallouts = viewModel::toggleCallouts,
                    onClusterTap = viewModel::selectCluster,
                    onEmptyTap = viewModel::clearCluster,
                    onSwitchToCards = { viewModel.setViewMode(LookupViewMode.CARDS) },
                    onOpenDetail = onOpenDetail,
                    onOpenEditor = { onOpenEditor(state.selectedMapUuid, state.selectedAgentUuid) },
                )

                else -> BigCardsLookupBody(
                    state = state,
                    onOpenDetail = onOpenDetail,
                    onResetFilters = {
                        viewModel.setSide(null)
                        state.abilityId?.let { viewModel.toggleAbility(it) }
                        state.areaTag?.let { viewModel.toggleArea(it) }
                    },
                    onOpenEditor = { onOpenEditor(state.selectedMapUuid, state.selectedAgentUuid) },
                )
            }
        }
    }

    if (activeSheet != SelectorSheet.NONE) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = SelectorSheet.NONE },
            sheetState = sheetState,
            containerColor = ZvalColors.Surface,
            dragHandle = {
                Box(
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 8.dp)
                        .size(width = 42.dp, height = 4.dp)
                        .clip(PillShape)
                        .background(ZvalColors.BorderSubtle),
                )
            },
        ) {
            if (activeSheet == SelectorSheet.MAP) {
                MapSelectorSheetContent(
                    maps = state.maps,
                    selectedUuid = state.selectedMapUuid,
                    onSelect = { uuid ->
                        viewModel.selectMap(uuid)
                        activeSheet = SelectorSheet.NONE
                    },
                )
            } else {
                AgentSelectorSheetContent(
                    agents = state.agents,
                    selectedUuid = state.selectedAgentUuid,
                    onSelect = { uuid ->
                        viewModel.selectAgent(uuid)
                        activeSheet = SelectorSheet.NONE
                    },
                )
            }
        }
    }
}

@Composable
private fun MatchLockBar(
    map: MapEntity?,
    mapLabel: String,
    agent: AgentEntity?,
    agentLabel: String,
    onPickMap: () -> Unit,
    onPickAgent: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LockSelectorTile(
            label = "当前地图",
            value = "$mapLabel ▾",
            iconModel = map?.minimapLocalPath?.takeIf { it.isNotBlank() },
            borderColor = ZvalColors.LandGold,
            onClick = onPickMap,
            modifier = Modifier.weight(1f),
        )
        LockSelectorTile(
            label = "当前英雄",
            value = "$agentLabel ▾",
            iconModel = agent?.iconLocalPath?.takeIf { it.isNotBlank() },
            borderColor = ZvalColors.StandGreen,
            onClick = onPickAgent,
            modifier = Modifier.weight(1f),
        )
        ZvalIconButton(
            icon = R.drawable.ic_zval_settings,
            contentDescription = "数据与设置",
            onClick = onOpenSettings,
        )
    }
}

@Composable
private fun LockSelectorTile(
    label: String,
    value: String,
    iconModel: String?,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .height(MinTouchTarget)
            .clip(shape)
            .background(ZvalColors.Surface)
            .border(1.2.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(ZvalColors.SurfaceElevated),
            contentAlignment = Alignment.Center,
        ) {
            if (iconModel != null) {
                AsyncImage(
                    model = iconModel,
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = ZvalType.Label, maxLines = 1)
            Text(text = value, style = ZvalType.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun UnknownDataBanner(
    message: String,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(ZvalColors.GoldTint)
            .border(1.dp, ZvalColors.LandGold, RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenSettings)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = ZvalType.ChipSmall,
            color = ZvalColors.LandGold,
            modifier = Modifier.weight(1f),
        )
        Text("去更新 ›", style = ZvalType.ChipSmall, color = ZvalColors.TextPrimary)
    }
}

@Composable
private fun SideAndViewRow(
    selectedSide: Side?,
    viewMode: LookupViewMode,
    onSelectSide: (Side?) -> Unit,
    onSelectViewMode: (LookupViewMode) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ZvalPill(
                text = "全部",
                background = if (selectedSide == null) ZvalColors.SurfaceElevated else ZvalColors.Surface,
                borderColor = if (selectedSide == null) ZvalColors.TextSecondary else ZvalColors.BorderSubtle,
                textColor = if (selectedSide == null) ZvalColors.TextPrimary else ZvalColors.TextSecondary,
                onClick = { onSelectSide(null) },
            )
            ZvalPill(
                text = "进攻",
                background = if (selectedSide == Side.ATTACK) ZvalColors.AttackRed else ZvalColors.Surface,
                borderColor = if (selectedSide == Side.ATTACK) null else ZvalColors.AttackRed.copy(alpha = 0.65f),
                textColor = if (selectedSide == Side.ATTACK) ZvalColors.TextPrimary else ZvalColors.AttackRed,
                onClick = { onSelectSide(Side.ATTACK) },
            )
            ZvalPill(
                text = "防守",
                background = if (selectedSide == Side.DEFENSE) ZvalColors.DefenseCyan else ZvalColors.Surface,
                borderColor = if (selectedSide == Side.DEFENSE) null else ZvalColors.DefenseCyan,
                textColor = if (selectedSide == Side.DEFENSE) ZvalColors.Canvas else ZvalColors.DefenseCyan,
                onClick = { onSelectSide(Side.DEFENSE) },
            )
        }

        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(ZvalColors.Surface)
                .border(1.dp, ZvalColors.BorderSubtle, RoundedCornerShape(10.dp))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ZvalPill(
                text = "小地图",
                height = 28.dp,
                horizontalPadding = 10.dp,
                background = if (viewMode == LookupViewMode.MINIMAP) ZvalColors.SurfaceElevated else ZvalColors.Surface,
                borderColor = null,
                textColor = if (viewMode == LookupViewMode.MINIMAP) ZvalColors.LandGold else ZvalColors.TextSecondary,
                textStyle = ZvalType.ChipSmall,
                onClick = { onSelectViewMode(LookupViewMode.MINIMAP) },
            )
            ZvalPill(
                text = "大卡片",
                height = 28.dp,
                horizontalPadding = 10.dp,
                background = if (viewMode == LookupViewMode.CARDS) ZvalColors.SurfaceElevated else ZvalColors.Surface,
                borderColor = null,
                textColor = if (viewMode == LookupViewMode.CARDS) ZvalColors.LandGold else ZvalColors.TextSecondary,
                textStyle = ZvalType.ChipSmall,
                onClick = { onSelectViewMode(LookupViewMode.CARDS) },
            )
        }
    }
}

@Composable
private fun AbilitySlotBar(
    abilities: List<AbilityEntity>,
    selectedAbilityId: String?,
    onToggleAbility: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (ab in abilities) {
            val selected = ab.id == selectedAbilityId
            val shape = RoundedCornerShape(10.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(shape)
                    .background(if (selected) ZvalColors.GoldTint else ZvalColors.Surface)
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                        shape = shape,
                    )
                    .clickable(role = Role.Button) { onToggleAbility(ab.id) }
                    .padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            ) {
                Text(
                    text = LineupPresentation.abilityKeyLabel(ab),
                    style = ZvalType.MonoKey,
                    color = if (selected) ZvalColors.LandGold else ZvalColors.TextSecondary,
                    maxLines = 1,
                )
                Text(
                    text = LineupPresentation.abilityChipName(ab),
                    style = ZvalType.Chip,
                    color = if (selected) ZvalColors.TextPrimary else ZvalColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun AreaFilterRow(
    areas: List<String>,
    selectedArea: String?,
    onToggleArea: (String) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        items(areas, key = { it }) { area ->
            val selected = area == selectedArea
            ZvalPill(
                text = area,
                height = 28.dp,
                horizontalPadding = 10.dp,
                background = if (selected) ZvalColors.GoldTint else ZvalColors.Surface,
                borderColor = if (selected) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                textColor = if (selected) ZvalColors.LandGold else ZvalColors.TextSecondary,
                textStyle = ZvalType.ChipSmall,
                onClick = { onToggleArea(area) },
            )
        }
    }
}

@Composable
private fun MinimapLookupBody(
    state: LookupUiState,
    currentZoom: Float,
    onScaleChanged: (Float) -> Unit,
    onToggleCallouts: () -> Unit,
    onClusterTap: (List<String>) -> Unit,
    onEmptyTap: () -> Unit,
    onSwitchToCards: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onOpenEditor: () -> Unit,
) {
    val selectedIds = remember(state.clusterLineups) { state.clusterLineups.map { it.uuid }.toSet() }
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, bottom = 10.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ZvalColors.Surface)
                .border(1.dp, ZvalColors.BorderSubtle, RoundedCornerShape(16.dp)),
        ) {
            MinimapCanvas(
                minimapModel = state.selectedMap?.minimapLocalPath?.takeIf { it.isNotBlank() },
                callouts = state.callouts,
                showCallouts = state.showCallouts,
                markers = state.markers,
                selectedIds = selectedIds,
                onClusterTap = onClusterTap,
                onEmptyTap = onEmptyTap,
                onScaleChanged = onScaleChanged,
                modifier = Modifier.fillMaxSize(),
            )

            // Top-left zoom readout pill
            ZvalPill(
                text = String.format(Locale.US, "双指缩放 %.1fx · %d 条", currentZoom, state.lineups.size),
                height = 28.dp,
                horizontalPadding = 10.dp,
                background = ZvalColors.Canvas.copy(alpha = 0.88f),
                borderColor = ZvalColors.BorderSubtle,
                textColor = ZvalColors.TextSecondary,
                textStyle = ZvalType.ChipSmall,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(11.dp),
            )

            // Top-right callouts toggle pill
            ZvalPill(
                text = if (state.showCallouts) "地名: 开" else "地名: 关",
                height = 32.dp,
                horizontalPadding = 12.dp,
                background = if (state.showCallouts) ZvalColors.GoldTint else ZvalColors.Canvas.copy(alpha = 0.88f),
                borderColor = if (state.showCallouts) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                textColor = if (state.showCallouts) ZvalColors.LandGold else ZvalColors.TextSecondary,
                textStyle = ZvalType.ChipSmall,
                onClick = onToggleCallouts,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(9.dp),
            )

            // Bottom-left legend (+ unplaced hint if any)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (state.unplacedCount > 0) {
                    ZvalPill(
                        text = "${state.unplacedCount} 条未标点 · 切大卡片 ›",
                        height = 26.dp,
                        horizontalPadding = 10.dp,
                        background = ZvalColors.Canvas.copy(alpha = 0.9f),
                        borderColor = ZvalColors.DefenseCyan,
                        textColor = ZvalColors.DefenseCyan,
                        textStyle = ZvalType.ChipSmall,
                        onClick = onSwitchToCards,
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(PillShape)
                        .background(ZvalColors.Canvas.copy(alpha = 0.88f))
                        .border(1.dp, ZvalColors.BorderSubtle, PillShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LegendDot("站位", ZvalColors.StandGreen)
                    LegendDot("墙体/落点", ZvalColors.LandGold)
                }
            }

            // Bottom-right FAB (+ 录入)
            AddLineupFab(
                onClick = onOpenEditor,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp),
            )
        }

        // Bottom preview card or multi-marker cluster pager
        val previewItems = when {
            state.clusterLineups.isNotEmpty() -> state.clusterLineups
            state.lineups.isNotEmpty() -> listOf(state.lineups.first())
            else -> emptyList()
        }
        if (previewItems.isNotEmpty()) {
            key(previewItems.map { it.uuid }) {
                ClusterPreviewBar(
                    items = previewItems,
                    isClusterMode = state.clusterLineups.size > 1,
                    onOpenDetail = onOpenDetail,
                )
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(text = label, style = ZvalType.Label, color = ZvalColors.TextSecondary)
    }
}

@Composable
private fun ClusterPreviewBar(
    items: List<LineupCardUi>,
    isClusterMode: Boolean,
    onOpenDetail: (String) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { items.size })
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (isClusterMode) {
            Text(
                text = "同坐标聚簇 ${pagerState.currentPage + 1} / ${items.size} · 左右滑动切换",
                style = ZvalType.ChipSmall,
                color = ZvalColors.LandGold,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
        HorizontalPager(
            state = pagerState,
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val card = items.getOrNull(page) ?: return@HorizontalPager
            SelectedLineupPreviewCard(card = card, onClick = { onOpenDetail(card.uuid) })
        }
    }
}

@Composable
private fun SelectedLineupPreviewCard(
    card: LineupCardUi,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ZvalColors.Surface)
            .border(1.2.dp, ZvalColors.LandGold, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverThumbnail(
            card = card,
            modifier = Modifier
                .size(width = 84.dp, height = 52.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = card.title,
                style = ZvalType.CardTitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = card.subtitle,
                style = ZvalType.Caption,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(text = "查看 ›", style = ZvalType.Button.copy(fontSize = ZvalType.Body.fontSize), color = ZvalColors.LandGold)
    }
}

@Composable
private fun BigCardsLookupBody(
    state: LookupUiState,
    onOpenDetail: (String) -> Unit,
    onResetFilters: () -> Unit,
    onOpenEditor: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        if (state.lineups.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            ) {
                Text("当前筛选条件下暂无点位", style = ZvalType.HeaderTitle)
                Text("尝试切回“全部”阵营或取消技能/区域筛选。", style = ZvalType.Caption, textAlign = TextAlign.Center)
                SecondaryActionButton(text = "重置筛选条件", onClick = onResetFilters)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(state.lineups, key = { it.uuid }) { card ->
                    BigLineupCard(card = card, onClick = { onOpenDetail(card.uuid) })
                }
            }
        }
        AddLineupFab(
            onClick = onOpenEditor,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 18.dp, bottom = 14.dp),
        )
    }
}

@Composable
private fun BigLineupCard(
    card: LineupCardUi,
    onClick: () -> Unit,
) {
    ZvalCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick),
        contentPadding = PaddingValues(13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(ZvalColors.SurfaceElevated),
        ) {
            CoverThumbnail(card = card, modifier = Modifier.fillMaxSize())
            val badgeText = if (card.mediaType == MediaType.VIDEO.name) {
                "aim.jpg · ${card.durationLabel}"
            } else {
                "AIM 静帧 · ${card.imageCount}张"
            }
            ZvalPill(
                text = badgeText,
                height = 24.dp,
                horizontalPadding = 9.dp,
                background = ZvalColors.Canvas.copy(alpha = 0.82f),
                borderColor = ZvalColors.BorderSubtle,
                textColor = ZvalColors.LandGold,
                textStyle = ZvalType.MonoValue,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            )
            ZvalPill(
                text = card.targetLabel,
                height = 24.dp,
                horizontalPadding = 8.dp,
                background = ZvalColors.Canvas.copy(alpha = 0.82f),
                borderColor = ZvalColors.LandGold.copy(alpha = 0.7f),
                textColor = ZvalColors.TextPrimary,
                textStyle = ZvalType.ChipSmall,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp),
            )
        }
        Text(
            text = card.title,
            style = ZvalType.CardTitle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val sideColor = when (card.side) {
                Side.ATTACK.name -> ZvalColors.AttackRed
                Side.DEFENSE.name -> ZvalColors.DefenseCyan
                else -> ZvalColors.TextSecondary
            }
            ZvalPill(
                text = card.sideLabel,
                height = 26.dp,
                horizontalPadding = 8.dp,
                background = ZvalColors.SurfaceElevated,
                borderColor = sideColor.copy(alpha = 0.75f),
                textColor = sideColor,
                textStyle = ZvalType.ChipSmall,
            )
            ZvalPill(
                text = card.abilityLabel,
                height = 26.dp,
                horizontalPadding = 8.dp,
                background = ZvalColors.SurfaceElevated,
                borderColor = ZvalColors.BorderSubtle,
                textColor = ZvalColors.TextPrimary,
                textStyle = ZvalType.ChipSmall,
            )
            if (card.actionTags.isNotEmpty()) {
                ZvalPill(
                    text = card.actionTags.joinToString(" · "),
                    height = 26.dp,
                    horizontalPadding = 9.dp,
                    background = ZvalColors.GoldTint,
                    borderColor = ZvalColors.LandGold,
                    textColor = ZvalColors.LandGold,
                    textStyle = ZvalType.ChipSmall,
                )
            }
        }
    }
}

@Composable
private fun CoverThumbnail(card: LineupCardUi, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .background(ZvalColors.SurfaceElevated)
            .border(1.dp, ZvalColors.BorderSubtle, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val file = card.coverFile
        if (file != null && file.exists()) {
            AsyncImage(
                model = remember(file.absolutePath, file.lastModified()) {
                    ImageRequest.Builder(context).data(file).crossfade(false).build()
                },
                contentDescription = card.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text("aim.jpg", style = ZvalType.MonoValue, color = ZvalColors.LandGold)
        }
    }
}

@Composable
private fun AddLineupFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .height(52.dp)
            .clip(shape)
            .background(ZvalColors.AttackRed)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_zval_plus),
            contentDescription = null,
            tint = ZvalColors.TextPrimary,
            modifier = Modifier.size(18.dp),
        )
        Text(text = "录入", style = ZvalType.HeaderTitle)
    }
}

@Composable
private fun EmptyComboGuide(
    onAddFirst: () -> Unit,
    onOpenImport: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(CircleShape)
                .background(ZvalColors.SurfaceElevated)
                .border(1.dp, ZvalColors.BorderSubtle, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_zval_map),
                contentDescription = null,
                tint = ZvalColors.LandGold,
                modifier = Modifier.size(34.dp),
            )
        }
        Text("该组合还没有私房点位", style = ZvalType.ScreenTitle)
        Text(
            text = "你可以用电脑端批量切片工具切好 B 站合集扫码导入，或直接选手机相册里的短片/三联图。",
            style = ZvalType.Body,
            color = ZvalColors.TextSecondary,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        PrimaryActionButton(
            text = "+ 录入本局首条点位",
            onClick = onAddFirst,
            modifier = Modifier.fillMaxWidth(),
        )
        SecondaryActionButton(
            text = "导入 PC 切片 / 朋友 .zip 包",
            onClick = onOpenImport,
            modifier = Modifier.fillMaxWidth(),
            borderColor = ZvalColors.DefenseCyan,
            textColor = ZvalColors.DefenseCyan,
        )
    }
}

@Composable
private fun MapSelectorSheetContent(
    maps: List<MapEntity>,
    selectedUuid: String?,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "选择对局地图（${maps.size} 张标准爆破图 · 复用小地图底图）",
            style = ZvalType.HeaderTitle,
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.heightIn(max = 480.dp),
        ) {
            items(maps, key = { it.uuid }) { map ->
                val selected = map.uuid == selectedUuid
                val shape = RoundedCornerShape(12.dp)
                Column(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (selected) ZvalColors.GoldTint else ZvalColors.SurfaceElevated)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                            shape = shape,
                        )
                        .clickable { onSelect(map.uuid) }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AsyncImage(
                        model = map.minimapLocalPath,
                        contentDescription = map.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ZvalColors.Canvas),
                    )
                    Text(map.displayName, style = ZvalType.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!map.englishName.isNullOrBlank()) {
                        Text(map.englishName, style = ZvalType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentSelectorSheetContent(
    agents: List<AgentEntity>,
    selectedUuid: String?,
    onSelect: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = "选择当前英雄（${agents.size} 名可玩英雄）",
            style = ZvalType.HeaderTitle,
        )
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.heightIn(max = 500.dp),
        ) {
            items(agents, key = { it.uuid }) { agent ->
                val selected = agent.uuid == selectedUuid
                val shape = RoundedCornerShape(12.dp)
                Column(
                    modifier = Modifier
                        .clip(shape)
                        .background(if (selected) ZvalColors.SurfaceElevated else ZvalColors.Canvas)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) ZvalColors.StandGreen else ZvalColors.BorderSubtle,
                            shape = shape,
                        )
                        .clickable { onSelect(agent.uuid) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AsyncImage(
                        model = agent.iconLocalPath,
                        contentDescription = agent.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(ZvalColors.SurfaceElevated),
                    )
                    Text(
                        text = agent.displayName,
                        style = ZvalType.Chip,
                        color = if (selected) ZvalColors.StandGreen else ZvalColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
