package com.zval.lineups.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import coil.request.ImageRequest
import com.zval.lineups.model.MapCallout
import com.zval.lineups.model.TargetType
import com.zval.lineups.ui.theme.ZvalColors
import com.zval.lineups.ui.theme.ZvalType

/** A lineup projected onto the minimap (normalized [0, 1] coordinates). */
data class MinimapMarker(
    val id: String,
    val targetType: TargetType,
    val standX: Float? = null,
    val standY: Float? = null,
    val landX: Float? = null,
    val landY: Float? = null,
    val wallEndX: Float? = null,
    val wallEndY: Float? = null,
) {
    val anchor: Point2D?
        get() = when {
            landX != null && landY != null -> Point2D(landX, landY)
            standX != null && standY != null -> Point2D(standX, standY)
            else -> null
        }
}

/** Placement step inside the Editor minimap pick dialog. For WALL, [LAND] is the wall start. */
enum class MinimapPickStep { STAND, LAND, WALL_END }

data class MinimapEditState(
    val targetType: TargetType,
    val activeStep: MinimapPickStep,
    val stand: Point2D? = null,
    val land: Point2D? = null,
    val wallEnd: Point2D? = null,
)

/** Pure clustering on normalized coordinates, reused by drawing and tap hit-testing. */
object MinimapClustering {
    fun hitTest(markers: List<MinimapMarker>, tap: Point2D, radiusNorm: Float): List<String> =
        markers.mapNotNull { m ->
            val a = m.anchor ?: return@mapNotNull null
            val d = MinimapCoordTransform.distance(a.x, a.y, tap.x, tap.y)
            if (d <= radiusNorm) m.id to d else null
        }.sortedBy { it.second }.map { it.first }

    fun hitTestGroups(markers: List<MinimapMarker>, tap: Point2D, radiusNorm: Float): List<String> {
        val grouped = groups(markers, radiusNorm)
        val best = grouped.mapNotNull { group ->
            val anchor = group.first().anchor ?: return@mapNotNull null
            val d = MinimapCoordTransform.distance(anchor.x, anchor.y, tap.x, tap.y)
            if (d <= radiusNorm) group to d else null
        }.minByOrNull { it.second }?.first
        return best?.map { it.id }.orEmpty()
    }

    fun groups(markers: List<MinimapMarker>, radiusNorm: Float): List<List<MinimapMarker>> {
        val withAnchor = markers.filter { it.anchor != null }
        val assigned = BooleanArray(withAnchor.size)
        val result = mutableListOf<List<MinimapMarker>>()
        for (i in withAnchor.indices) {
            if (assigned[i]) continue
            val seed = withAnchor[i].anchor!!
            val group = mutableListOf(withAnchor[i])
            assigned[i] = true
            for (j in i + 1 until withAnchor.size) {
                if (assigned[j]) continue
                val a = withAnchor[j].anchor!!
                if (MinimapCoordTransform.distance(seed.x, seed.y, a.x, a.y) <= radiusNorm) {
                    group += withAnchor[j]
                    assigned[j] = true
                }
            }
            result += group
        }
        return result
    }
}

private const val MIN_SCALE = 1f
private const val MAX_SCALE = 5f
private const val CALLOUT_DETAIL_SCALE = 1.6f
private const val DEFAULT_MINIMAP_EDGE = 1536f

/**
 * The single shared minimap used by LookupScreen (view + cluster taps) and EditorScreen (point picking).
 * Image transform and overlay drawing both go through [MinimapCoordTransform] so taps map with zero drift.
 */
@Composable
fun MinimapCanvas(
    minimapModel: Any?,
    callouts: List<MapCallout>,
    showCallouts: Boolean,
    markers: List<MinimapMarker>,
    modifier: Modifier = Modifier,
    selectedIds: Set<String> = emptySet(),
    editState: MinimapEditState? = null,
    onClusterTap: (List<String>) -> Unit = {},
    onEmptyTap: () -> Unit = {},
    onEditTap: (Point2D) -> Unit = {},
    onScaleChanged: (Float) -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val painter = rememberAsyncImagePainter(
        model = remember(minimapModel) {
            ImageRequest.Builder(context).data(minimapModel).size(DEFAULT_MINIMAP_EDGE.toInt()).build()
        },
    )
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val textMeasurer = rememberTextMeasurer(cacheSize = 48)

    val currentMarkers by rememberUpdatedState(markers)
    val currentEdit by rememberUpdatedState(editState)
    val clusterTap by rememberUpdatedState(onClusterTap)
    val emptyTap by rememberUpdatedState(onEmptyTap)
    val editTap by rememberUpdatedState(onEditTap)
    val scaleChanged by rememberUpdatedState(onScaleChanged)

    val touchRadiusPx = with(density) { 24.dp.toPx() }

    LaunchedEffect(minimapModel) {
        scale = 1f
        pan = Offset.Zero
        scaleChanged(1f)
    }

    fun fitRect(): FitRect {
        val intrinsic = painter.intrinsicSize
        val (iw, ih) = if (
            intrinsic.isSpecified &&
            intrinsic.width.isFinite() &&
            intrinsic.height.isFinite() &&
            intrinsic.width > 0f &&
            intrinsic.height > 0f
        ) {
            intrinsic.width to intrinsic.height
        } else {
            DEFAULT_MINIMAP_EDGE to DEFAULT_MINIMAP_EDGE
        }
        return MinimapCoordTransform.computeFitRect(
            containerSize.width.toFloat(),
            containerSize.height.toFloat(),
            iw,
            ih,
        )
    }

    Box(
        modifier = modifier
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, panChange, zoomChange, _ ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val oldScale = scale
                    val newScale = (oldScale * zoomChange).coerceIn(MIN_SCALE, MAX_SCALE)
                    val c = Offset(w / 2f, h / 2f)
                    // Keep the content under the gesture centroid stationary while zooming.
                    var newPan = centroid - c - (centroid - c - pan) * (newScale / oldScale)
                    newPan += panChange
                    val maxX = w * (newScale - 1f) / 2f
                    val maxY = h * (newScale - 1f) / 2f
                    pan = Offset(newPan.x.coerceIn(-maxX, maxX), newPan.y.coerceIn(-maxY, maxY))
                    if (newScale != oldScale) {
                        scale = newScale
                        scaleChanged(newScale)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { tap ->
                    val fit = fitRect()
                    val norm = MinimapCoordTransform.screenToNormalized(
                        tap.x,
                        tap.y,
                        fit,
                        size.width.toFloat(),
                        size.height.toFloat(),
                        scale,
                        pan.x,
                        pan.y,
                    )
                    if (currentEdit != null) {
                        if (norm != null) editTap(norm)
                        return@detectTapGestures
                    }
                    if (norm == null) {
                        emptyTap()
                        return@detectTapGestures
                    }
                    val radius = MinimapCoordTransform.clusterRadiusNormalized(touchRadiusPx, fit, scale)
                    val hits = MinimapClustering.hitTestGroups(currentMarkers, norm, radius)
                    if (hits.isEmpty()) emptyTap() else clusterTap(hits)
                }
            },
    ) {
        Image(
            painter = painter,
            contentDescription = "小地图",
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
        Canvas(modifier = Modifier.fillMaxSize()) {
            val fit = fitRect()
            val projector = Projector(fit, size, scale, pan)
            val visual = scale * MinimapCoordTransform.markerVisualScale(scale)
            if (showCallouts) drawCallouts(callouts, projector, textMeasurer)
            if (editState != null) {
                drawEditState(editState, projector, visual)
            } else {
                val radius = MinimapCoordTransform.clusterRadiusNormalized(touchRadiusPx, fit, scale)
                drawMarkers(markers, selectedIds, projector, visual, radius, textMeasurer)
            }
        }
    }
}

private class Projector(val fit: FitRect, val canvas: Size, val scale: Float, val pan: Offset) {
    fun toScreen(x: Float, y: Float): Offset {
        val p = MinimapCoordTransform.normalizedToScreen(x, y, fit, canvas.width, canvas.height, scale, pan.x, pan.y)
        return Offset(p.x, p.y)
    }
}

private fun DrawScope.drawCallouts(callouts: List<MapCallout>, projector: Projector, measurer: TextMeasurer) {
    val scale = projector.scale
    for (c in callouts) {
        val alpha = when {
            c.isSiteAnchor -> 1f
            scale < CALLOUT_DETAIL_SCALE -> 0f
            else -> ((scale - CALLOUT_DETAIL_SCALE) / 0.4f).coerceIn(0f, 1f)
        }
        if (alpha <= 0.01f) continue
        val label = c.displayLabel.ifBlank { c.regionName }
        if (label.isBlank()) continue
        val layout = measurer.measure(label, style = ZvalType.Callout)
        val center = projector.toScreen(c.normX, c.normY)
        val padH = 6.dp.toPx()
        val padV = 3.dp.toPx()
        val w = layout.size.width + padH * 2
        val h = layout.size.height + padV * 2
        val topLeft = Offset(center.x - w / 2f, center.y - h / 2f)
        drawRoundRect(
            color = ZvalColors.Canvas.copy(alpha = 0.78f * alpha),
            topLeft = topLeft,
            size = Size(w, h),
            cornerRadius = CornerRadius(h / 2f, h / 2f),
        )
        drawText(layout, topLeft = Offset(topLeft.x + padH, topLeft.y + padV), alpha = alpha)
    }
}

private fun DrawScope.drawStandLink(stand: Offset, target: Offset, visual: Float) {
    drawLine(
        color = ZvalColors.StandGreen,
        start = stand,
        end = target,
        strokeWidth = 2.dp.toPx() * visual,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx() * visual, 6.dp.toPx() * visual)),
        cap = StrokeCap.Round,
    )
    drawDot(stand, 5.dp.toPx() * visual, ZvalColors.StandGreen)
}

private fun DrawScope.drawDot(center: Offset, radius: Float, color: Color, ring: Color = ZvalColors.Canvas) {
    drawCircle(color = color, radius = radius, center = center)
    drawCircle(color = ring, radius = radius, center = center, style = Stroke(width = radius * 0.28f))
}

private fun DrawScope.drawMarkers(
    markers: List<MinimapMarker>,
    selectedIds: Set<String>,
    projector: Projector,
    visual: Float,
    radiusNorm: Float,
    measurer: TextMeasurer,
) {
    val groups = MinimapClustering.groups(markers, radiusNorm)
    for (group in groups) {
        val anySelected = group.any { it.id in selectedIds }
        // Geometry (wall lines / stand links) for every member of the group.
        for (m in group) {
            val selected = m.id in selectedIds
            val land = if (m.landX != null && m.landY != null) projector.toScreen(m.landX, m.landY) else null
            val stand = if (m.standX != null && m.standY != null) projector.toScreen(m.standX, m.standY) else null
            if (m.targetType == TargetType.WALL && land != null && m.wallEndX != null && m.wallEndY != null) {
                val end = projector.toScreen(m.wallEndX, m.wallEndY)
                drawLine(
                    color = ZvalColors.LandGold.copy(alpha = if (selected || selectedIds.isEmpty()) 1f else 0.55f),
                    start = land,
                    end = end,
                    strokeWidth = 4.dp.toPx() * visual,
                    cap = StrokeCap.Round,
                )
                drawDot(end, 4.dp.toPx() * visual, ZvalColors.LandGold)
            }
            if (selected && stand != null && land != null) drawStandLink(stand, land, visual)
        }
        val anchor = group.first().anchor ?: continue
        val center = projector.toScreen(anchor.x, anchor.y)
        if (group.size > 1) {
            val r = 10.dp.toPx() * visual
            drawDot(center, r, ZvalColors.LandGold)
            if (anySelected) {
                drawCircle(ZvalColors.TextPrimary, radius = r + 3.dp.toPx(), center = center, style = Stroke(2.dp.toPx()))
            }
            val layout = measurer.measure(group.size.toString(), style = ZvalType.MonoKey.copy(color = ZvalColors.Canvas))
            drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
        } else {
            val r = 7.dp.toPx() * visual
            drawDot(center, r, ZvalColors.LandGold)
            if (anySelected) {
                drawCircle(ZvalColors.TextPrimary, radius = r + 3.dp.toPx(), center = center, style = Stroke(2.dp.toPx()))
            }
        }
    }
}

private fun DrawScope.drawEditState(state: MinimapEditState, projector: Projector, visual: Float) {
    val stand = state.stand?.let { projector.toScreen(it.x, it.y) }
    val land = state.land?.let { projector.toScreen(it.x, it.y) }
    val end = state.wallEnd?.let { projector.toScreen(it.x, it.y) }
    if (state.targetType == TargetType.WALL && land != null && end != null) {
        drawLine(ZvalColors.LandGold, land, end, strokeWidth = 4.dp.toPx() * visual, cap = StrokeCap.Round)
    }
    if (stand != null && land != null) drawStandLink(stand, land, visual)
    if (stand != null) drawDot(stand, 6.dp.toPx() * visual, ZvalColors.StandGreen)
    if (land != null) drawDot(land, 7.dp.toPx() * visual, ZvalColors.LandGold)
    if (end != null) drawDot(end, 7.dp.toPx() * visual, ZvalColors.LandGold)
}
