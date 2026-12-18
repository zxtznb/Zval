package com.zval.lineups.ui.detail

import android.content.Intent
import android.content.pm.ActivityInfo
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.zval.lineups.R
import com.zval.lineups.model.Side
import com.zval.lineups.ui.LineupPresentation
import com.zval.lineups.ui.components.AimFreezeButton
import com.zval.lineups.ui.components.KeepScreenOnEffect
import com.zval.lineups.ui.components.PillShape
import com.zval.lineups.ui.components.PrimaryActionButton
import com.zval.lineups.ui.components.SecondaryActionButton
import com.zval.lineups.ui.components.ZvalCard
import com.zval.lineups.ui.components.ZvalConfirmDialog
import com.zval.lineups.ui.components.ZvalIconButton
import com.zval.lineups.ui.components.ZvalPill
import com.zval.lineups.ui.components.findActivity
import com.zval.lineups.ui.theme.MinTouchTarget
import com.zval.lineups.ui.theme.ZvalColors
import com.zval.lineups.ui.theme.ZvalType
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Composable
fun DetailScreen(
    viewModel: DetailViewModel,
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var menuExpanded by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) viewModel.exportSingle(uri.toString())
    }

    KeepScreenOnEffect(enabled = state.keepScreenOn)

    DisposableEffect(viewModel) {
        viewModel.attach()
        onDispose { viewModel.detach() }
    }

    // Back button exits landscape fullscreen first, before leaving DetailScreen.
    BackHandler(enabled = state.isFullscreen) {
        viewModel.exitFullscreen()
    }

    // Also exit Aim Freeze on Back if not fullscreen.
    BackHandler(enabled = !state.isFullscreen && state.isAimFrozen) {
        viewModel.toggleAimFreeze()
    }

    // Sync Activity orientation + immersive system bars with isFullscreen.
    DisposableEffect(activity, state.isFullscreen) {
        if (activity != null) {
            val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            if (state.isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (activity != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(state.deleted) {
        if (state.deleted) onBack()
    }

    LaunchedEffect(state.message) {
        val msg = state.message ?: return@LaunchedEffect
        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        viewModel.consumeMessage()
    }

    // Warm high-res aim.jpg painter in memory before user taps "定格瞄点 2x" so switch stays < 50ms.
    val preloadedAimPainter = rememberAsyncImagePainter(
        model = remember(state.aimFile?.absolutePath, state.aimFile?.lastModified()) {
            ImageRequest.Builder(context)
                .data(state.aimFile)
                .size(2560, 2560)
                .crossfade(false)
                .build()
        },
    )

    if (state.notFound) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ZvalColors.Canvas)
                .statusBarsPadding()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("未找到该点位记录", style = ZvalType.ScreenTitle)
                SecondaryActionButton(text = "返回列表", onClick = onBack)
            }
        }
        return
    }

    val player = viewModel.player

    when {
        // State 5: Landscape fullscreen (video or frozen aim)
        state.isFullscreen && state.isVideo && player != null -> FullscreenVideoLayout(
            player = player,
            state = state,
            aimPainter = preloadedAimPainter,
            onAimPresented = viewModel::onAimOverlayPresented,
            onToggleAimFreeze = viewModel::toggleAimFreeze,
            onToggleSlowMotion = viewModel::toggleSlowMotion,
            onExitFullscreen = viewModel::exitFullscreen,
        )

        // State 4: Portrait clutch Aim Freeze 2x view
        state.isAimFrozen && state.isVideo -> AimFreezePortraitLayout(
            state = state,
            aimPainter = preloadedAimPainter,
            onPresented = viewModel::onAimOverlayPresented,
            onResume = viewModel::toggleAimFreeze,
        )

        // State 6: 1–3 static images pager (2560px decode + gesture isolation)
        !state.isVideo -> ImagesDetailLayout(
            state = state,
            menuExpanded = menuExpanded,
            onToggleMenu = { menuExpanded = it },
            onBack = onBack,
            onEdit = { state.lineup?.uuid?.let(onEdit) },
            onExportSingle = {
                val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                exportLauncher.launch("zval_single_$ts.zip")
            },
            onRequestDelete = { showDeleteConfirm = true },
            onOpenSourceUrl = { openExternalUrl(context, it) },
        )

        // Core Screen 02: Portrait video with controls strictly external below 16:9 PlayerSurface
        else -> PortraitVideoDetailLayout(
            player = player,
            state = state,
            menuExpanded = menuExpanded,
            onToggleMenu = { menuExpanded = it },
            onBack = onBack,
            onEdit = { state.lineup?.uuid?.let(onEdit) },
            onExportSingle = {
                val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                exportLauncher.launch("zval_single_$ts.zip")
            },
            onRequestDelete = { showDeleteConfirm = true },
            onTogglePlayPause = viewModel::togglePlayPause,
            onToggleSlowMotion = viewModel::toggleSlowMotion,
            onToggleAimFreeze = viewModel::toggleAimFreeze,
            onEnterFullscreen = viewModel::enterFullscreen,
            onOpenSourceUrl = { openExternalUrl(context, it) },
        )
    }

    if (showDeleteConfirm) {
        ZvalConfirmDialog(
            title = "删除这条点位？",
            message = "本地视频/截图和点位记录将一并清理，无法撤销。",
            confirmText = "确认删除",
            onConfirm = {
                showDeleteConfirm = false
                viewModel.delete()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PortraitVideoDetailLayout(
    player: Player?,
    state: DetailUiState,
    menuExpanded: Boolean,
    onToggleMenu: (Boolean) -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onExportSingle: () -> Unit,
    onRequestDelete: () -> Unit,
    onTogglePlayPause: (Boolean) -> Unit,
    onToggleSlowMotion: () -> Unit,
    onToggleAimFreeze: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onOpenSourceUrl: (String) -> Unit,
) {
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember(state.durationMs) { mutableLongStateOf(state.durationMs.coerceAtLeast(1L)) }
    var isPlaying by remember { mutableStateOf(true) }
    var isDraggingSlider by remember { mutableStateOf(false) }

    // Double-tap 2x zoom state on live PlayerSurface (no buttons layered on video!)
    var surfaceScale by remember { mutableFloatStateOf(1f) }
    var surfacePan by remember { mutableStateOf(Offset.Zero) }
    var surfaceOrigin by remember { mutableStateOf(TransformOrigin.Center) }
    var surfaceSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(player) {
        if (player == null) return@LaunchedEffect
        while (true) {
            if (!isDraggingSlider) {
                positionMs = player.currentPosition.coerceAtLeast(0L)
            }
            val d = player.duration
            if (d > 0L) durationMs = d
            isPlaying = player.isPlaying
            delay(100L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZvalColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        DetailHeader(
            title = state.title,
            subtitle = state.subtitle,
            menuExpanded = menuExpanded,
            onToggleMenu = onToggleMenu,
            onBack = onBack,
            onEdit = onEdit,
            onExportSingle = onExportSingle,
            onRequestDelete = onRequestDelete,
        )

        // 16:9 PlayerSurface — strictly ZERO overlaid control bars so embedded subtitles stay visible.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(ZvalColors.PlayerBackdrop)
                .clipToBounds()
                .onSizeChanged { surfaceSize = it }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { tap ->
                            if (surfaceScale > 1.05f) {
                                surfaceScale = 1f
                                surfacePan = Offset.Zero
                                surfaceOrigin = TransformOrigin.Center
                            } else {
                                val fx = if (surfaceSize.width > 0) (tap.x / surfaceSize.width).coerceIn(0f, 1f) else 0.5f
                                val fy = if (surfaceSize.height > 0) (tap.y / surfaceSize.height).coerceIn(0f, 1f) else 0.5f
                                surfaceOrigin = TransformOrigin(fx, fy)
                                surfaceScale = 2f
                                surfacePan = Offset.Zero
                            }
                        },
                    )
                }
                .pointerInput(surfaceScale) {
                    if (surfaceScale > 1.05f) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            val maxX = surfaceSize.width * (surfaceScale - 1f) * 0.6f
                            val maxY = surfaceSize.height * (surfaceScale - 1f) * 0.6f
                            surfacePan = Offset(
                                (surfacePan.x + drag.x).coerceIn(-maxX, maxX),
                                (surfacePan.y + drag.y).coerceIn(-maxY, maxY),
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            if (player != null && state.clipFile != null && state.clipFile.exists()) {
                PlayerSurface(
                    player = player,
                    surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .clipToBounds()
                        .graphicsLayer {
                            scaleX = surfaceScale
                            scaleY = surfaceScale
                            translationX = surfacePan.x
                            translationY = surfacePan.y
                            transformOrigin = surfaceOrigin
                        },
                )
            } else {
                Text("本地视频文件缺失", style = ZvalType.Body, color = ZvalColors.TextSecondary)
            }
        }

        // External video control bar — strictly below the 16:9 video frame.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZvalColors.Surface)
                .border(1.dp, ZvalColors.BorderSubtle)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = LineupPresentation.formatClock(positionMs),
                    style = ZvalType.MonoValue,
                    color = ZvalColors.LandGold,
                )
                Slider(
                    value = positionMs.toFloat().coerceIn(0f, durationMs.toFloat()),
                    onValueChange = {
                        isDraggingSlider = true
                        positionMs = it.toLong()
                    },
                    onValueChangeFinished = {
                        isDraggingSlider = false
                        player?.seekTo(positionMs)
                    },
                    valueRange = 0f..durationMs.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = ZvalColors.LandGold,
                        activeTrackColor = ZvalColors.AttackRed,
                        inactiveTrackColor = ZvalColors.BorderSubtle,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(24.dp),
                )
                Text(
                    text = LineupPresentation.formatClock(durationMs),
                    style = ZvalType.MonoValue,
                    color = ZvalColors.TextSecondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ZvalIconButton(
                    icon = if (isPlaying) R.drawable.ic_zval_pause else R.drawable.ic_zval_play,
                    contentDescription = if (isPlaying) "暂停" else "播放",
                    onClick = { onTogglePlayPause(isPlaying) },
                    outerColor = ZvalColors.SurfaceElevated,
                    border = null,
                )
                val isSlow = state.speed < 0.9f
                ZvalPill(
                    text = if (isSlow) "0.5x" else "1.0x",
                    height = MinTouchTarget,
                    horizontalPadding = 12.dp,
                    background = if (isSlow) ZvalColors.GoldTint else ZvalColors.SurfaceElevated,
                    borderColor = if (isSlow) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                    textColor = if (isSlow) ZvalColors.LandGold else ZvalColors.TextPrimary,
                    onClick = onToggleSlowMotion,
                )
                AimFreezeButton(
                    text = "定格瞄点 2x",
                    onClick = onToggleAimFreeze,
                    modifier = Modifier.weight(1f),
                )
                ZvalIconButton(
                    icon = R.drawable.ic_zval_fullscreen,
                    contentDescription = "横屏全屏",
                    onClick = onEnterFullscreen,
                    outerColor = ZvalColors.SurfaceElevated,
                    border = null,
                )
            }
        }

        // Bottom tactical info panel
        TacticalInfoPanel(
            state = state,
            onOpenSourceUrl = onOpenSourceUrl,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        )
    }
}

@Composable
private fun AimFreezePortraitLayout(
    state: DetailUiState,
    aimPainter: androidx.compose.ui.graphics.painter.Painter,
    onPresented: () -> Unit,
    onResume: () -> Unit,
) {
    var pan by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(Unit) {
        onPresented()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZvalColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ZvalColors.PlayerBackdrop)
                .clipToBounds()
                .onSizeChanged { containerSize = it }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { onResume() })
                }
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        val maxX = containerSize.width * 0.7f
                        val maxY = containerSize.height * 0.7f
                        pan = Offset(
                            (pan.x + drag.x).coerceIn(-maxX, maxX),
                            (pan.y + drag.y).coerceIn(-maxY, maxY),
                        )
                    }
                },
        ) {
            Image(
                painter = aimPainter,
                contentDescription = "定格瞄点图",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = state.aimZoom
                        scaleY = state.aimZoom
                        translationX = pan.x
                        translationY = pan.y
                        transformOrigin = TransformOrigin(state.aimFocusX, state.aimFocusY)
                    },
            )
            ZvalPill(
                text = String.format(
                    Locale.US,
                    "定格瞄点 2.0x · 聚焦 (%.2f, %.2f) · 单指可拖动",
                    state.aimFocusX,
                    state.aimFocusY,
                ),
                height = 30.dp,
                background = ZvalColors.Canvas.copy(alpha = 0.86f),
                borderColor = ZvalColors.LandGold,
                textColor = ZvalColors.LandGold,
                textStyle = ZvalType.ChipSmall,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 12.dp, start = 14.dp, end = 14.dp),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZvalColors.Surface)
                .border(1.dp, ZvalColors.BorderSubtle)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (state.note.isNotBlank()) {
                Text(
                    text = state.note,
                    style = ZvalType.Mnemonic,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PrimaryActionButton(
                text = "▶ 点击恢复 1x 循环播放",
                onClick = onResume,
                height = 52.dp,
                color = ZvalColors.LandGold,
                textColor = ZvalColors.Canvas,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FullscreenVideoLayout(
    player: Player,
    state: DetailUiState,
    aimPainter: androidx.compose.ui.graphics.painter.Painter,
    onAimPresented: () -> Unit,
    onToggleAimFreeze: () -> Unit,
    onToggleSlowMotion: () -> Unit,
    onExitFullscreen: () -> Unit,
) {
    var pan by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(state.isAimFrozen) {
        if (state.isAimFrozen) onAimPresented() else pan = Offset.Zero
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZvalColors.Canvas)
            .clipToBounds()
            .onSizeChanged { boxSize = it },
    ) {
        if (state.isAimFrozen) {
            Image(
                painter = aimPainter,
                contentDescription = "横屏定格瞄点图",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { onToggleAimFreeze() })
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            val maxX = boxSize.width * 0.7f
                            val maxY = boxSize.height * 0.7f
                            pan = Offset(
                                (pan.x + drag.x).coerceIn(-maxX, maxX),
                                (pan.y + drag.y).coerceIn(-maxY, maxY),
                            )
                        }
                    }
                    .graphicsLayer {
                        scaleX = state.aimZoom
                        scaleY = state.aimZoom
                        translationX = pan.x
                        translationY = pan.y
                        transformOrigin = TransformOrigin(state.aimFocusX, state.aimFocusY)
                    },
            )
        } else {
            PlayerSurface(
                player = player,
                surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
            )
        }

        // Right-side compact controls (leaving bottom center subtitle region untouched)
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 18.dp, end = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End,
        ) {
            ZvalPill(
                text = "✕ 退出全屏",
                height = 44.dp,
                horizontalPadding = 14.dp,
                background = ZvalColors.Canvas.copy(alpha = 0.85f),
                borderColor = ZvalColors.BorderSubtle,
                textColor = ZvalColors.TextPrimary,
                onClick = onExitFullscreen,
            )
            ZvalPill(
                text = if (state.isAimFrozen) "▶ 恢复 1x" else "定格 2x",
                height = MinTouchTarget,
                horizontalPadding = 14.dp,
                background = ZvalColors.LandGold,
                borderColor = null,
                textColor = ZvalColors.Canvas,
                textStyle = ZvalType.Button,
                onClick = onToggleAimFreeze,
            )
            val isSlow = state.speed < 0.9f
            ZvalPill(
                text = if (isSlow) "0.5x 慢放" else "1.0x 原速",
                height = 44.dp,
                horizontalPadding = 14.dp,
                background = if (isSlow) ZvalColors.GoldTint else ZvalColors.Canvas.copy(alpha = 0.85f),
                borderColor = if (isSlow) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                textColor = if (isSlow) ZvalColors.LandGold else ZvalColors.TextPrimary,
                onClick = onToggleSlowMotion,
            )
        }
    }
}

@Composable
private fun ImagesDetailLayout(
    state: DetailUiState,
    menuExpanded: Boolean,
    onToggleMenu: (Boolean) -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onExportSingle: () -> Unit,
    onRequestDelete: () -> Unit,
    onOpenSourceUrl: (String) -> Unit,
) {
    val images = state.images
    val pagerState = rememberPagerState(pageCount = { images.size.coerceAtLeast(1) })
    val scope = rememberCoroutineScope()
    var currentPageScale by remember { mutableFloatStateOf(1f) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZvalColors.Canvas)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        val currentImageLabel = images.getOrNull(pagerState.currentPage)?.label
        DetailHeader(
            title = state.title,
            subtitle = if (currentImageLabel != null) {
                "${pagerState.currentPage + 1} / ${images.size} · $currentImageLabel"
            } else {
                state.subtitle
            },
            menuExpanded = menuExpanded,
            onToggleMenu = onToggleMenu,
            onBack = onBack,
            onEdit = onEdit,
            onExportSingle = onExportSingle,
            onRequestDelete = onRequestDelete,
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ZvalColors.PlayerBackdrop),
        ) {
            if (images.isEmpty()) {
                Text(
                    text = "暂无静态截图",
                    style = ZvalType.Body,
                    color = ZvalColors.TextSecondary,
                    modifier = Modifier.align(Alignment.Center),
                )
            } else {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = currentPageScale <= 1.05f,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    ZoomableHighResImage(
                        file = images[page].file,
                        contentDescription = images[page].label,
                        isCurrentPage = page == pagerState.currentPage,
                        onScaleChanged = { s ->
                            if (page == pagerState.currentPage) currentPageScale = s
                        },
                    )
                }

                ZvalPill(
                    text = if (currentPageScale > 1.05f) {
                        String.format(Locale.US, "%.1fx 放大 · 单指平移（双击复原）", currentPageScale)
                    } else {
                        "左右滑动翻页 · 双击 2x / 双指 5x 放大"
                    },
                    height = 28.dp,
                    background = ZvalColors.Canvas.copy(alpha = 0.82f),
                    borderColor = if (currentPageScale > 1.05f) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                    textColor = if (currentPageScale > 1.05f) ZvalColors.LandGold else ZvalColors.TextSecondary,
                    textStyle = ZvalType.ChipSmall,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                )
            }
        }

        // Bottom 1–3 slot switcher tabs (State 6)
        if (images.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZvalColors.Surface)
                    .border(1.dp, ZvalColors.BorderSubtle)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                images.forEachIndexed { idx, img ->
                    val active = pagerState.currentPage == idx
                    ZvalPill(
                        text = "${idx + 1} ${img.label}",
                        height = 42.dp,
                        shape = RoundedCornerShape(10.dp),
                        background = if (active) ZvalColors.GoldTint else ZvalColors.SurfaceElevated,
                        borderColor = if (active) ZvalColors.LandGold else ZvalColors.BorderSubtle,
                        textColor = if (active) ZvalColors.LandGold else ZvalColors.TextSecondary,
                        onClick = {
                            currentPageScale = 1f
                            scope.launch { pagerState.animateScrollToPage(idx) }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZvalColors.Canvas)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (state.note.isNotBlank()) {
                Text(text = "口诀：${state.note}", style = ZvalType.Mnemonic)
            }
            if (state.sourceUrl != null) {
                SecondaryActionButton(
                    text = LineupPresentation.sourceButtonLabel(state.sourceUrl),
                    onClick = { onOpenSourceUrl(state.sourceUrl) },
                    textColor = ZvalColors.DefenseCyan,
                    background = ZvalColors.Surface,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Coil 2 high-res (2560x2560) zoomable image with custom awaitEachGesture isolation:
 * when scale <= 1.05f, single-finger drags are NOT consumed so HorizontalPager swipes seamlessly;
 * when scale > 1.05f, single-finger drags pan the zoomed image without accidental page turns.
 */
@Composable
private fun ZoomableHighResImage(
    file: File,
    contentDescription: String,
    isCurrentPage: Boolean,
    onScaleChanged: (Float) -> Unit,
) {
    val context = LocalContext.current
    val painter = rememberAsyncImagePainter(
        model = remember(file.absolutePath, file.lastModified()) {
            ImageRequest.Builder(context)
                .data(file)
                .size(2560, 2560)
                .crossfade(false)
                .build()
        },
    )
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage && scale != 1f) {
            scale = 1f
            pan = Offset.Zero
            onScaleChanged(1f)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { boxSize = it }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { tap ->
                        if (scale > 1.05f) {
                            scale = 1f
                            pan = Offset.Zero
                        } else {
                            val newScale = 2f
                            val cx = boxSize.width / 2f
                            val cy = boxSize.height / 2f
                            val maxX = boxSize.width * (newScale - 1f) / 2f
                            val maxY = boxSize.height * (newScale - 1f) / 2f
                            scale = newScale
                            pan = Offset(
                                ((cx - tap.x) * (newScale - 1f)).coerceIn(-maxX, maxX),
                                ((cy - tap.y) * (newScale - 1f)).coerceIn(-maxY, maxY),
                            )
                        }
                        onScaleChanged(scale)
                    },
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var totalPan = Offset.Zero
                    var pastTouchSlop = false
                    val touchSlop = viewConfiguration.touchSlop
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        val zoomChange = event.calculateZoom()
                        val panChange = event.calculatePan()

                        if (pointerCount >= 2) {
                            pastTouchSlop = true
                        } else if (!pastTouchSlop && scale > 1.05f) {
                            totalPan += panChange
                            if (totalPan.getDistance() > touchSlop) {
                                pastTouchSlop = true
                            }
                        }

                        if (pastTouchSlop && (pointerCount >= 2 || scale > 1.05f)) {
                            val oldScale = scale
                            val newScale = (oldScale * zoomChange).coerceIn(1f, 5f)
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val c = Offset(w / 2f, h / 2f)
                            val centroid = event.calculateCentroid(useCurrent = false)
                            var newPan = if (zoomChange != 1f && centroid != Offset.Unspecified) {
                                centroid - c - (centroid - c - pan) * (newScale / oldScale)
                            } else {
                                pan
                            }
                            newPan += panChange
                            val maxX = w * (newScale - 1f) / 2f
                            val maxY = h * (newScale - 1f) / 2f
                            scale = newScale
                            pan = Offset(newPan.x.coerceIn(-maxX, maxX), newPan.y.coerceIn(-maxY, maxY))
                            onScaleChanged(newScale)
                            // Consume events only when zooming or actively panning past touch slop.
                            event.changes.forEach { change ->
                                if (change.positionChanged()) change.consume()
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painter,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = pan.x
                    translationY = pan.y
                },
        )
    }
}

@Composable
private fun DetailHeader(
    title: String,
    subtitle: String,
    menuExpanded: Boolean,
    onToggleMenu: (Boolean) -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onExportSingle: () -> Unit,
    onRequestDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ZvalIconButton(
            icon = R.drawable.ic_zval_back,
            contentDescription = "返回",
            onClick = onBack,
            outerSize = 44.dp,
            border = null,
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(text = title, style = ZvalType.HeaderTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = subtitle, style = ZvalType.Caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box {
            ZvalPill(
                text = "⋯",
                height = 44.dp,
                horizontalPadding = 14.dp,
                background = ZvalColors.Surface,
                borderColor = ZvalColors.BorderSubtle,
                textColor = ZvalColors.TextPrimary,
                textStyle = ZvalType.HeaderTitle,
                onClick = { onToggleMenu(true) },
            )
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onToggleMenu(false) },
                containerColor = ZvalColors.SurfaceElevated,
            ) {
                DropdownMenuItem(
                    text = { Text("编辑点位", color = ZvalColors.TextPrimary) },
                    onClick = {
                        onToggleMenu(false)
                        onEdit()
                    },
                )
                DropdownMenuItem(
                    text = { Text("导出单条 .zip", color = ZvalColors.DefenseCyan) },
                    onClick = {
                        onToggleMenu(false)
                        onExportSingle()
                    },
                )
                DropdownMenuItem(
                    text = { Text("删除点位", color = ZvalColors.AttackRed) },
                    onClick = {
                        onToggleMenu(false)
                        onRequestDelete()
                    },
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TacticalInfoPanel(
    state: DetailUiState,
    onOpenSourceUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val sideBg = when (state.side) {
                Side.ATTACK.name -> ZvalColors.AttackRed
                Side.DEFENSE.name -> ZvalColors.DefenseCyan
                else -> ZvalColors.SurfaceElevated
            }
            val sideText = if (state.side == Side.DEFENSE.name) ZvalColors.Canvas else ZvalColors.TextPrimary
            ZvalPill(
                text = state.sideLabel,
                height = 30.dp,
                horizontalPadding = 10.dp,
                background = sideBg,
                borderColor = null,
                textColor = sideText,
                textStyle = ZvalType.ChipSmall,
            )
            if (state.areaTargetLabel.isNotBlank()) {
                ZvalPill(
                    text = state.areaTargetLabel,
                    height = 30.dp,
                    horizontalPadding = 10.dp,
                    background = ZvalColors.Surface,
                    borderColor = ZvalColors.LandGold,
                    textColor = ZvalColors.LandGold,
                    textStyle = ZvalType.ChipSmall,
                )
            }
            for (tag in state.actionTags) {
                ZvalPill(
                    text = tag,
                    height = 30.dp,
                    horizontalPadding = 10.dp,
                    background = ZvalColors.SurfaceElevated,
                    borderColor = ZvalColors.BorderSubtle,
                    textColor = ZvalColors.TextPrimary,
                    textStyle = ZvalType.ChipSmall,
                )
            }
        }

        ZvalCard(
            modifier = Modifier.fillMaxWidth(),
            radius = 12.dp,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("一句话口诀 / 参照物", style = ZvalType.ChipSmall, color = ZvalColors.TextSecondary)
            Text(
                text = state.note.ifBlank { "暂未填写口诀（可点右上角编辑补充）" },
                style = ZvalType.Mnemonic,
                color = if (state.note.isNotBlank()) ZvalColors.TextPrimary else ZvalColors.TextSecondary,
            )
        }

        Text(
            text = "静音循环中 · 双击画面任意处可单手 2x 放大",
            style = ZvalType.Caption,
        )

        if (state.sourceUrl != null) {
            ZvalPill(
                text = LineupPresentation.sourceButtonLabel(state.sourceUrl),
                height = MinTouchTarget,
                background = ZvalColors.Surface,
                borderColor = ZvalColors.BorderSubtle,
                textColor = ZvalColors.DefenseCyan,
                textStyle = ZvalType.Body,
                onClick = { onOpenSourceUrl(state.sourceUrl) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun openExternalUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "无法打开链接：$url", Toast.LENGTH_SHORT).show()
    }
}
