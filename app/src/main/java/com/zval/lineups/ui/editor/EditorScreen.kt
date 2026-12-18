package com.zval.lineups.ui.editor

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.zval.lineups.data.db.AbilityEntity
import com.zval.lineups.data.db.AgentEntity
import com.zval.lineups.data.db.MapEntity
import com.zval.lineups.model.MapCallout
import com.zval.lineups.model.MediaRole
import com.zval.lineups.model.MediaType
import com.zval.lineups.model.Side
import com.zval.lineups.model.TargetType
import com.zval.lineups.ui.LineupPresentation
import com.zval.lineups.ui.components.MinimapCanvas
import com.zval.lineups.ui.components.MinimapEditState
import com.zval.lineups.ui.components.MinimapPickStep
import com.zval.lineups.ui.components.Point2D
import com.zval.lineups.ui.components.PrimaryActionButton
import com.zval.lineups.ui.components.SecondaryActionButton
import com.zval.lineups.ui.components.SectionLabel
import com.zval.lineups.ui.components.ZvalCard
import com.zval.lineups.ui.components.ZvalDialog
import com.zval.lineups.ui.components.ZvalPill
import com.zval.lineups.ui.components.ZvalTextField
import com.zval.lineups.ui.theme.MinTouchTarget
import com.zval.lineups.ui.theme.ZvalColors
import com.zval.lineups.ui.theme.ZvalType
import java.util.Locale

private enum class EditorPickerDialog { NONE, MAP, AGENT, ABILITY, SIDE }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    onCancel: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var activePicker by remember { mutableStateOf(EditorPickerDialog.NONE) }
    var showMinimapDialog by remember { mutableStateOf(false) }
    var customTagCategory by remember { mutableStateOf<String?>(null) }
    var pendingImageRole by remember { mutableStateOf(MediaRole.STAND) }

    val usePhotoPicker = remember(context) { isPhotoPickerSafe(context) }

    val videoPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.importVideoClip(uri.toString())
    }
    val videoDocFallback = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importVideoClip(uri.toString())
    }
    val imagePhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.importImageSlot(pendingImageRole, uri.toString())
    }
    val imageDocFallback = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importImageSlot(pendingImageRole, uri.toString())
    }

    fun launchVideoPick() {
        if (usePhotoPicker) {
            videoPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
        } else {
            videoDocFallback.launch(arrayOf("video/*"))
        }
    }

    fun launchImagePick(role: MediaRole) {
        pendingImageRole = role
        if (usePhotoPicker) {
            imagePhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } else {
            imageDocFallback.launch(arrayOf("image/*"))
        }
    }

    fun handleCancel() {
        viewModel.discardDraftIfNew()
        onCancel()
    }

    BackHandler { handleCancel() }

    LaunchedEffect(state.savedUuid) {
        val id = state.savedUuid ?: return@LaunchedEffect
        onSaved(id)
    }

    LaunchedEffect(state.errorMessage) {
        val msg = state.errorMessage ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        viewModel.consumeError()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZvalColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "取消",
                style = ZvalType.Button,
                color = ZvalColors.TextSecondary,
                modifier = Modifier
                    .clickable(role = Role.Button, onClick = ::handleCancel)
                    .padding(vertical = 10.dp, horizontal = 4.dp),
            )
            Text(
                text = if (state.isEditing) "编辑点位" else "录入新点位",
                style = ZvalType.ScreenTitle,
            )
            ZvalPill(
                text = if (state.isSaving) "保存中" else "保存",
                height = 38.dp,
                horizontalPadding = 16.dp,
                background = ZvalColors.AttackRed,
                borderColor = null,
                textColor = ZvalColors.TextPrimary,
                textStyle = ZvalType.Button,
                enabled = !state.isSaving && !state.isImportingMedia,
                onClick = viewModel::save,
            )
        }

        // Scrollable editor form
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Dual media mode cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MediaModeCard(
                    title = "选相册短片 (零转码)",
                    subtitle = "推荐 ≤30s · 自动抽 aim.jpg",
                    active = state.mediaType == MediaType.VIDEO,
                    accent = ZvalColors.AttackRed,
                    onClick = {
                        if (state.clipFile != null && state.mediaType != MediaType.VIDEO) {
                            viewModel.setMediaType(MediaType.VIDEO)
                        } else {
                            launchVideoPick()
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
                MediaModeCard(
                    title = "选 1–3 张截图",
                    subtitle = "站位 / 瞄点 / 落点图",
                    active = state.mediaType == MediaType.IMAGES,
                    accent = ZvalColors.DefenseCyan,
                    onClick = { viewModel.setMediaType(MediaType.IMAGES) },
                    modifier = Modifier.weight(1f),
                )
            }

            if (state.isImportingMedia) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(ZvalColors.Surface)
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        color = ZvalColors.LandGold,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp),
                    )
                    Text("正在零转码落盘并提取高清静帧…", style = ZvalType.Body)
                }
            }

            if (state.mediaType == MediaType.VIDEO) {
                VideoAimSelectorCard(
                    state = state,
                    onPickVideo = ::launchVideoPick,
                    onSetFocus = viewModel::setAimFocus,
                    onSetTimestamp = viewModel::setAimTimestampMs,
                )
            } else {
                StaticImagesSlotsCard(
                    images = state.images,
                    onPickSlot = ::launchImagePick,
                    onRemoveSlot = viewModel::removeImageSlot,
                )
            }

            // 4 Required fields
            SectionLabel("4 项必填（全点选 · 已预填当前对局）")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PickerTile(
                    text = "地图：${state.selectedMap?.displayName ?: "请选择"} ▾",
                    onClick = { activePicker = EditorPickerDialog.MAP },
                    modifier = Modifier.weight(1f),
                )
                PickerTile(
                    text = "英雄：${state.selectedAgent?.displayName ?: "请选择"} ▾",
                    onClick = { activePicker = EditorPickerDialog.AGENT },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PickerTile(
                    text = "技能：${LineupPresentation.abilityShortLabel(state.selectedAbility)} ▾",
                    onClick = { activePicker = EditorPickerDialog.ABILITY },
                    modifier = Modifier.weight(1f),
                )
                PickerTile(
                    text = "阵营：${LineupPresentation.sideLongLabel(state.side.name)} ▾",
                    onClick = { activePicker = EditorPickerDialog.SIDE },
                    modifier = Modifier.weight(1f),
                )
            }

            // 4 Optional fields
            SectionLabel("4 项可选（区域 / 动作 / 标点 / 口诀）")

            // Area tags
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (area in state.areaPresets) {
                    val selected = state.areaTag == area
                    ZvalPill(
                        text = area,
                        height = 32.dp,
                        horizontalPadding = 10.dp,
                        background = if (selected) ZvalColors.GoldTint else ZvalColors.Surface,
                        borderColor = if (selected) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                        textColor = if (selected) ZvalColors.LandGold else ZvalColors.TextSecondary,
                        onClick = { viewModel.toggleAreaTag(area) },
                    )
                }
                ZvalPill(
                    text = "+ 自定义区域",
                    height = 32.dp,
                    horizontalPadding = 10.dp,
                    background = ZvalColors.SurfaceElevated,
                    borderColor = ZvalColors.BorderSubtle,
                    textColor = ZvalColors.DefenseCyan,
                    onClick = { customTagCategory = "AREA" },
                )
            }

            // Action tags
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (action in state.actionPresets) {
                    val selected = action in state.actionTags
                    ZvalPill(
                        text = action,
                        height = 32.dp,
                        horizontalPadding = 10.dp,
                        background = if (selected) ZvalColors.SurfaceElevated else ZvalColors.Surface,
                        borderColor = if (selected) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                        textColor = if (selected) ZvalColors.LandGold else ZvalColors.TextSecondary,
                        onClick = { viewModel.toggleActionTag(action) },
                    )
                }
                ZvalPill(
                    text = "+ 自定义动作",
                    height = 32.dp,
                    horizontalPadding = 10.dp,
                    background = ZvalColors.SurfaceElevated,
                    borderColor = ZvalColors.BorderSubtle,
                    textColor = ZvalColors.DefenseCyan,
                    onClick = { customTagCategory = "ACTION" },
                )
            }

            // Minimap picker button (48dp)
            SecondaryActionButton(
                text = "小地图标点：${state.minimapSummary}",
                onClick = {
                    if (state.selectedMap == null) {
                        Toast.makeText(context, "请先选择地图", Toast.LENGTH_SHORT).show()
                    } else {
                        showMinimapDialog = true
                    }
                },
                height = MinTouchTarget,
                borderColor = if (state.land != null) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                textColor = if (state.land != null) ZvalColors.LandGold else ZvalColors.TextPrimary,
                background = ZvalColors.Surface,
                modifier = Modifier.fillMaxWidth(),
            )

            // Title (optional, auto-formatted when blank)
            ZvalTextField(
                value = state.title,
                onValueChange = viewModel::setTitle,
                placeholder = "标题（可留空，自动按 区域 · 技能 · 动作 生成）",
            )

            // Mnemonic note
            ZvalTextField(
                value = state.note,
                onValueChange = viewModel::setNote,
                placeholder = "口诀：如 准星贴屋檐左上角裂缝 · 站投",
                singleLine = false,
                minHeight = 68.dp,
            )

            // Source URL (sanitized on blur)
            ZvalTextField(
                value = state.sourceUrl,
                onValueChange = viewModel::setSourceUrl,
                placeholder = "原视频链接（自动清洗 B站/抖音分享文案）",
                onFocusLost = viewModel::sanitizeSourceUrlOnBlur,
            )

            Spacer(Modifier.height(16.dp))
        }
    }

    // Reference pickers
    when (activePicker) {
        EditorPickerDialog.MAP -> MapPickerDialog(
            maps = state.maps,
            selectedUuid = state.mapUuid,
            onSelect = {
                viewModel.setMap(it)
                activePicker = EditorPickerDialog.NONE
            },
            onDismiss = { activePicker = EditorPickerDialog.NONE },
        )

        EditorPickerDialog.AGENT -> AgentPickerDialog(
            agents = state.agents,
            selectedUuid = state.agentUuid,
            onSelect = {
                viewModel.setAgent(it)
                activePicker = EditorPickerDialog.NONE
            },
            onDismiss = { activePicker = EditorPickerDialog.NONE },
        )

        EditorPickerDialog.ABILITY -> AbilityPickerDialog(
            abilities = state.abilities,
            selectedId = state.abilityId,
            onSelect = {
                viewModel.setAbility(it)
                activePicker = EditorPickerDialog.NONE
            },
            onDismiss = { activePicker = EditorPickerDialog.NONE },
        )

        EditorPickerDialog.SIDE -> SidePickerDialog(
            selected = state.side,
            onSelect = {
                viewModel.setSide(it)
                activePicker = EditorPickerDialog.NONE
            },
            onDismiss = { activePicker = EditorPickerDialog.NONE },
        )

        EditorPickerDialog.NONE -> Unit
    }

    // Custom tag input dialog
    val tagCat = customTagCategory
    if (tagCat != null) {
        CustomTagDialog(
            category = tagCat,
            onConfirm = { label ->
                viewModel.addCustomTag(tagCat, label)
                customTagCategory = null
            },
            onDismiss = { customTagCategory = null },
        )
    }

    // State 7: Full-screen Minimap Pick Dialog (POINT + WALL 3 anchors + progressive callouts)
    if (showMinimapDialog) {
        MinimapCoordinatePickerDialog(
            mapName = state.selectedMap?.displayName.orEmpty(),
            minimapModel = state.selectedMap?.minimapLocalPath,
            callouts = state.callouts,
            initialTargetType = state.targetType,
            initialStand = state.stand,
            initialLand = state.land,
            initialWallEnd = state.wallEnd,
            onConfirm = { targetType, stand, land, wallEnd ->
                viewModel.setMinimapCoordinates(targetType, stand, land, wallEnd)
                showMinimapDialog = false
            },
            onDismiss = { showMinimapDialog = false },
        )
    }
}

private fun isPhotoPickerSafe(context: Context): Boolean = runCatching {
    ActivityResultContracts.PickVisualMedia.isPhotoPickerAvailable(context)
}.getOrDefault(false)

@Composable
private fun MediaModeCard(
    title: String,
    subtitle: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .height(60.dp)
            .clip(shape)
            .background(if (active) ZvalColors.SurfaceElevated else ZvalColors.Surface)
            .border(
                width = if (active) 1.5.dp else 1.dp,
                color = if (active) accent else ZvalColors.BorderSubtle,
                shape = shape,
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = title,
            style = ZvalType.CardTitle,
            color = if (active) ZvalColors.TextPrimary else ZvalColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = ZvalType.Caption,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun VideoAimSelectorCard(
    state: EditorUiState,
    onPickVideo: () -> Unit,
    onSetFocus: (Float, Float) -> Unit,
    onSetTimestamp: (Long) -> Unit,
) {
    val context = LocalContext.current
    var previewSize by remember { mutableStateOf(IntSize.Zero) }

    ZvalCard(
        modifier = Modifier.fillMaxWidth(),
        radius = 12.dp,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (state.clipFile == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ZvalColors.Canvas)
                    .border(1.dp, ZvalColors.BorderSubtle, RoundedCornerShape(10.dp))
                    .clickable(onClick = onPickVideo),
                contentAlignment = Alignment.Center,
            ) {
                Text("点击从相册选择已剪短片（≤30s 体验最佳）", style = ZvalType.Body, color = ZvalColors.TextSecondary)
            }
        } else {
            val aimFile = state.aimFile
            val painter = rememberAsyncImagePainter(
                model = remember(aimFile?.absolutePath, state.aimPreviewVersion) {
                    ImageRequest.Builder(context)
                        .data(aimFile)
                        .setParameter("v", state.aimPreviewVersion)
                        .memoryCacheKey("${aimFile?.absolutePath}_${state.aimPreviewVersion}")
                        .crossfade(false)
                        .build()
                },
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ZvalColors.PlayerBackdrop)
                    .onSizeChanged { previewSize = it }
                    .pointerInput(Unit) {
                        detectTapGestures { tap ->
                            if (previewSize.width > 0 && previewSize.height > 0) {
                                onSetFocus(
                                    tap.x / previewSize.width.toFloat(),
                                    tap.y / previewSize.height.toFloat(),
                                )
                            }
                        }
                    },
            ) {
                if (aimFile != null && aimFile.exists()) {
                    Image(
                        painter = painter,
                        contentDescription = "瞄点定格预览",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Live focus reticle showing aimFocusX / aimFocusY
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = state.aimFocusX * size.width
                    val cy = state.aimFocusY * size.height
                    val r = 17.dp.toPx()
                    drawCircle(ZvalColors.LandGold, radius = r, center = Offset(cx, cy), style = Stroke(2.dp.toPx()))
                    drawLine(ZvalColors.LandGold, Offset(cx - r - 6.dp.toPx(), cy), Offset(cx + r + 6.dp.toPx(), cy), 1.5.dp.toPx())
                    drawLine(ZvalColors.LandGold, Offset(cx, cy - r - 6.dp.toPx()), Offset(cx, cy + r + 6.dp.toPx()), 1.5.dp.toPx())
                    drawCircle(ZvalColors.LandGold, radius = 3.dp.toPx(), center = Offset(cx, cy))
                }
                ZvalPill(
                    text = String.format(Locale.US, "点击画面设定 2x 聚焦点 (%.2f, %.2f)", state.aimFocusX, state.aimFocusY),
                    height = 24.dp,
                    background = ZvalColors.Canvas.copy(alpha = 0.82f),
                    borderColor = ZvalColors.LandGold,
                    textColor = ZvalColors.LandGold,
                    textStyle = ZvalType.ChipSmall,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 6.dp),
                )
            }

            Text(
                text = "瞄点定格时间：${LineupPresentation.formatClock(state.aimTimestampMs)} / ${LineupPresentation.formatClock(state.durationMs)}" +
                    if (state.isExtractingAimFrame) "（正在抽帧…）" else "（拖动滑块自动抽帧）",
                style = ZvalType.Caption,
                color = ZvalColors.LandGold,
            )

            if (state.durationMs > 0L) {
                Slider(
                    value = state.aimTimestampMs.toFloat().coerceIn(0f, state.durationMs.toFloat()),
                    onValueChange = { onSetTimestamp(it.toLong()) },
                    valueRange = 0f..state.durationMs.toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = ZvalColors.LandGold,
                        activeTrackColor = ZvalColors.LandGold,
                        inactiveTrackColor = ZvalColors.BorderSubtle,
                    ),
                    modifier = Modifier.height(26.dp),
                )
            }

            for (warning in state.mediaWarnings) {
                Text(text = "提醒：${warning.message}", style = ZvalType.Caption, color = ZvalColors.LandGold)
            }
        }
    }
}

@Composable
private fun StaticImagesSlotsCard(
    images: Map<MediaRole, ImageSlotItem>,
    onPickSlot: (MediaRole) -> Unit,
    onRemoveSlot: (MediaRole) -> Unit,
) {
    val slots = listOf(
        Triple(MediaRole.STAND, "站位图", "拍脚下墙角"),
        Triple(MediaRole.AIM, "瞄点图", "准星细节"),
        Triple(MediaRole.LAND, "落点图", "技能生效点"),
    )
    ZvalCard(
        modifier = Modifier.fillMaxWidth(),
        radius = 12.dp,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("选择 1–3 张高清截图（无损 PNG 或 JPEG 92 · 最高 2560px）", style = ZvalType.Caption)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for ((role, title, hint) in slots) {
                val item = images[role]
                val shape = RoundedCornerShape(10.dp)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(ZvalColors.Canvas)
                        .border(1.dp, if (item != null) ZvalColors.DefenseCyan else ZvalColors.BorderSubtle, shape)
                        .clickable { onPickSlot(role) }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ZvalColors.SurfaceElevated),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item != null) {
                            val context = LocalContext.current
                            val request = remember(item.file.absolutePath, item.version) {
                                val cacheKey = "${item.file.absolutePath}#${item.version}"
                                ImageRequest.Builder(context)
                                    .data(item.file)
                                    .memoryCacheKey(cacheKey)
                                    .diskCacheKey(cacheKey)
                                    .build()
                            }
                            AsyncImage(
                                model = request,
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Text("+", style = ZvalType.ScreenTitle, color = ZvalColors.TextSecondary)
                        }
                    }
                    Text(title, style = ZvalType.Chip, color = ZvalColors.TextPrimary)
                    Text(hint, style = ZvalType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item != null) {
                        Text(
                            text = "移除",
                            style = ZvalType.Label,
                            color = ZvalColors.AttackRed,
                            modifier = Modifier
                                .clickable { onRemoveSlot(role) }
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerTile(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ZvalPill(
        text = text,
        height = 44.dp,
        shape = RoundedCornerShape(10.dp),
        background = ZvalColors.Surface,
        borderColor = ZvalColors.BorderSubtle,
        textColor = ZvalColors.TextPrimary,
        textStyle = ZvalType.Chip,
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * State 7 — Full-screen Minimap Coordinate Picker Dialog supporting POINT (stand + land)
 * and WALL (optional stand + wall start + wall end) with zoom-progressive callouts.
 */
@Composable
private fun MinimapCoordinatePickerDialog(
    mapName: String,
    minimapModel: String?,
    callouts: List<MapCallout>,
    initialTargetType: TargetType,
    initialStand: Point2D?,
    initialLand: Point2D?,
    initialWallEnd: Point2D?,
    onConfirm: (TargetType, Point2D?, Point2D?, Point2D?) -> Unit,
    onDismiss: () -> Unit,
) {
    var targetType by remember { mutableStateOf(initialTargetType) }
    var stand by remember { mutableStateOf(initialStand) }
    var land by remember { mutableStateOf(initialLand) }
    var wallEnd by remember { mutableStateOf(initialWallEnd) }
    var activeStep by remember {
        mutableStateOf(
            when {
                initialLand == null -> MinimapPickStep.LAND
                initialTargetType == TargetType.WALL && initialWallEnd == null -> MinimapPickStep.WALL_END
                else -> MinimapPickStep.LAND
            },
        )
    }
    var showCallouts by remember { mutableStateOf(true) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ZvalColors.Canvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("小地图标点 · $mapName", style = ZvalType.HeaderTitle)
                ZvalPill(
                    text = String.format(Locale.US, "地名: %s (%.1fx)", if (showCallouts) "开" else "关", zoom),
                    height = 32.dp,
                    background = if (showCallouts) ZvalColors.GoldTint else ZvalColors.Surface,
                    borderColor = if (showCallouts) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                    textColor = if (showCallouts) ZvalColors.LandGold else ZvalColors.TextSecondary,
                    textStyle = ZvalType.ChipSmall,
                    onClick = { showCallouts = !showCallouts },
                )
            }

            // Target type switch (POINT vs WALL 3 anchors)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ZvalPill(
                    text = if (targetType == TargetType.POINT) "单点落点 (烟/闪/火) ✓" else "单点落点 (烟/闪/火)",
                    height = 42.dp,
                    shape = RoundedCornerShape(10.dp),
                    background = if (targetType == TargetType.POINT) ZvalColors.GoldTint else ZvalColors.Surface,
                    borderColor = if (targetType == TargetType.POINT) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                    textColor = if (targetType == TargetType.POINT) ZvalColors.LandGold else ZvalColors.TextSecondary,
                    onClick = {
                        targetType = TargetType.POINT
                        wallEnd = null
                        if (activeStep == MinimapPickStep.WALL_END) activeStep = MinimapPickStep.LAND
                        errorMsg = null
                    },
                    modifier = Modifier.weight(1f),
                )
                ZvalPill(
                    text = if (targetType == TargetType.WALL) "墙体线段 (3 锚点) ✓" else "墙体线段 (3 锚点)",
                    height = 42.dp,
                    shape = RoundedCornerShape(10.dp),
                    background = if (targetType == TargetType.WALL) ZvalColors.GoldTint else ZvalColors.Surface,
                    borderColor = if (targetType == TargetType.WALL) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                    textColor = if (targetType == TargetType.WALL) ZvalColors.LandGold else ZvalColors.TextSecondary,
                    onClick = {
                        targetType = TargetType.WALL
                        if (land != null && wallEnd == null) activeStep = MinimapPickStep.WALL_END
                        errorMsg = null
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            // Step indicator pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StepPill(
                    label = if (stand != null) "① 站位(选) ✓" else "① 站位(选)",
                    active = activeStep == MinimapPickStep.STAND,
                    done = stand != null,
                    doneColor = ZvalColors.StandGreen,
                    onClick = { activeStep = MinimapPickStep.STAND },
                )
                val landTitle = if (targetType == TargetType.WALL) "② 墙起点" else "② 落点"
                StepPill(
                    label = if (land != null) "$landTitle ✓" else landTitle,
                    active = activeStep == MinimapPickStep.LAND,
                    done = land != null,
                    doneColor = ZvalColors.LandGold,
                    onClick = { activeStep = MinimapPickStep.LAND },
                )
                if (targetType == TargetType.WALL) {
                    StepPill(
                        label = if (wallEnd != null) "③ 墙终点 ✓" else "③ 点墙终点",
                        active = activeStep == MinimapPickStep.WALL_END,
                        done = wallEnd != null,
                        doneColor = ZvalColors.LandGold,
                        onClick = { activeStep = MinimapPickStep.WALL_END },
                    )
                }
            }

            if (errorMsg != null) {
                Text(text = errorMsg!!, style = ZvalType.ChipSmall, color = ZvalColors.AttackRed)
            }

            // Shared MinimapCanvas in edit mode
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(ZvalColors.Surface)
                    .border(1.dp, ZvalColors.BorderSubtle, RoundedCornerShape(16.dp)),
            ) {
                MinimapCanvas(
                    minimapModel = minimapModel,
                    callouts = callouts,
                    showCallouts = showCallouts,
                    markers = emptyList(),
                    editState = MinimapEditState(
                        targetType = targetType,
                        activeStep = activeStep,
                        stand = stand,
                        land = land,
                        wallEnd = wallEnd,
                    ),
                    onEditTap = { pt ->
                        errorMsg = null
                        when (activeStep) {
                            MinimapPickStep.STAND -> stand = pt
                            MinimapPickStep.LAND -> land = pt
                            MinimapPickStep.WALL_END -> wallEnd = pt
                        }
                        activeStep = EditorViewModel.nextPickStep(targetType, activeStep)
                    },
                    onScaleChanged = { zoom = it },
                    modifier = Modifier.fillMaxSize(),
                )
            }

            // Bottom confirm / reset bar
            val placedCount = listOfNotNull(stand, land, if (targetType == TargetType.WALL) wallEnd else null).size
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SecondaryActionButton(
                    text = "清除重标",
                    onClick = {
                        stand = null
                        land = null
                        wallEnd = null
                        activeStep = MinimapPickStep.LAND
                        errorMsg = null
                    },
                    modifier = Modifier.weight(1f),
                )
                PrimaryActionButton(
                    text = if (placedCount > 0) "确认 $placedCount 个坐标" else "取消并返回",
                    onClick = {
                        if (placedCount == 0) {
                            onConfirm(TargetType.POINT, null, null, null)
                        } else {
                            val err = EditorViewModel.validateMinimap(targetType, stand, land, wallEnd, requireAny = true)
                            if (err != null) {
                                errorMsg = err
                            } else {
                                onConfirm(targetType, stand, land, if (targetType == TargetType.WALL) wallEnd else null)
                            }
                        }
                    },
                    color = if (placedCount > 0) ZvalColors.AttackRed else ZvalColors.SurfaceElevated,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StepPill(
    label: String,
    active: Boolean,
    done: Boolean,
    doneColor: Color,
    onClick: () -> Unit,
) {
    ZvalPill(
        text = label,
        height = 30.dp,
        horizontalPadding = 10.dp,
        background = when {
            active -> ZvalColors.GoldTint
            done -> ZvalColors.SurfaceElevated
            else -> ZvalColors.Surface
        },
        borderColor = when {
            active -> ZvalColors.LandGold
            done -> doneColor
            else -> ZvalColors.BorderSubtle
        },
        textColor = when {
            active -> ZvalColors.LandGold
            done -> doneColor
            else -> ZvalColors.TextSecondary
        },
        textStyle = ZvalType.ChipSmall,
        onClick = onClick,
    )
}

@Composable
private fun MapPickerDialog(
    maps: List<MapEntity>,
    selectedUuid: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ZvalDialog(onDismissRequest = onDismiss) {
        Text("选择地图", style = ZvalType.HeaderTitle)
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.heightIn(max = 420.dp),
        ) {
            items(maps, key = { it.uuid }) { m ->
                val selected = m.uuid == selectedUuid
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) ZvalColors.GoldTint else ZvalColors.Canvas)
                        .border(1.dp, if (selected) ZvalColors.LandGold else ZvalColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .clickable { onSelect(m.uuid) }
                        .padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AsyncImage(
                        model = m.minimapLocalPath,
                        contentDescription = m.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(52.dp),
                    )
                    Text(m.displayName, style = ZvalType.Chip, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun AgentPickerDialog(
    agents: List<AgentEntity>,
    selectedUuid: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ZvalDialog(onDismissRequest = onDismiss) {
        Text("选择英雄", style = ZvalType.HeaderTitle)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.heightIn(max = 420.dp),
        ) {
            items(agents, key = { it.uuid }) { a ->
                val selected = a.uuid == selectedUuid
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) ZvalColors.SurfaceElevated else ZvalColors.Canvas)
                        .border(1.dp, if (selected) ZvalColors.StandGreen else ZvalColors.BorderSubtle, RoundedCornerShape(10.dp))
                        .clickable { onSelect(a.uuid) }
                        .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AsyncImage(
                        model = a.iconLocalPath,
                        contentDescription = a.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape),
                    )
                    Text(a.displayName, style = ZvalType.ChipSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun AbilityPickerDialog(
    abilities: List<AbilityEntity>,
    selectedId: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    ZvalDialog(onDismissRequest = onDismiss) {
        Text("选择技能槽位", style = ZvalType.HeaderTitle)
        for (ab in abilities) {
            val selected = ab.id == selectedId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (selected) ZvalColors.GoldTint else ZvalColors.Canvas)
                    .border(1.dp, if (selected) ZvalColors.LandGold else ZvalColors.BorderSubtle, RoundedCornerShape(10.dp))
                    .clickable { onSelect(ab.id) }
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = LineupPresentation.abilityKeyLabel(ab),
                    style = ZvalType.MonoKey,
                    color = ZvalColors.LandGold,
                )
                Text(text = ab.displayName, style = ZvalType.Body)
            }
        }
    }
}

@Composable
private fun SidePickerDialog(
    selected: Side,
    onSelect: (Side) -> Unit,
    onDismiss: () -> Unit,
) {
    ZvalDialog(onDismissRequest = onDismiss) {
        Text("选择适用阵营", style = ZvalType.HeaderTitle)
        val options = listOf(
            Triple(Side.ATTACK, "进攻方", ZvalColors.AttackRed),
            Triple(Side.DEFENSE, "防守方", ZvalColors.DefenseCyan),
            Triple(Side.ANY, "攻防通用（在进攻/防守筛选下均显示）", ZvalColors.LandGold),
        )
        for ((side, label, accent) in options) {
            val isSel = side == selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSel) ZvalColors.SurfaceElevated else ZvalColors.Canvas)
                    .border(1.dp, if (isSel) accent else ZvalColors.BorderSubtle, RoundedCornerShape(10.dp))
                    .clickable { onSelect(side) }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(text = label, style = ZvalType.Body, color = if (isSel) accent else ZvalColors.TextPrimary)
            }
        }
    }
}

@Composable
private fun CustomTagDialog(
    category: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    ZvalDialog(onDismissRequest = onDismiss) {
        Text(if (category == "AREA") "添加自定义区域标签" else "添加自定义动作标签", style = ZvalType.HeaderTitle)
        ZvalTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = if (category == "AREA") "如：中路管道 / B外场" else "如：走投 / 延迟跳投",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryActionButton(text = "取消", onClick = onDismiss, modifier = Modifier.weight(1f))
            PrimaryActionButton(
                text = "添加",
                enabled = input.trim().isNotEmpty(),
                onClick = { onConfirm(input.trim()) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}
