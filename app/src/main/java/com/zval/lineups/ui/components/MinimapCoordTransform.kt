package com.zval.lineups.ui.components

import kotlin.math.hypot
import kotlin.math.min

data class FitRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

data class Point2D(
    val x: Float,
    val y: Float,
)

/**
 * Pure bidirectional coordinate transform between normalized minimap space [0f, 1f]
 * and screen canvas space with ContentScale.Fit + pinch zoom (1x-5x) + pan.
 * Shared directly by LookupScreen, EditorScreen, and JVM unit tests.
 */
object MinimapCoordTransform {
    fun computeFitRect(
        containerWidth: Float,
        containerHeight: Float,
        imageWidth: Float,
        imageHeight: Float,
    ): FitRect {
        if (containerWidth <= 0f || containerHeight <= 0f || imageWidth <= 0f || imageHeight <= 0f) {
            return FitRect(0f, 0f, containerWidth.coerceAtLeast(0f), containerHeight.coerceAtLeast(0f))
        }
        val scale = min(containerWidth / imageWidth, containerHeight / imageHeight)
        val drawW = imageWidth * scale
        val drawH = imageHeight * scale
        val left = (containerWidth - drawW) / 2f
        val top = (containerHeight - drawH) / 2f
        return FitRect(left = left, top = top, width = drawW, height = drawH)
    }

    /** Forward transform: normalized [0, 1] -> screen pixel coordinate inside container. */
    fun normalizedToScreen(
        normX: Float,
        normY: Float,
        fitRect: FitRect,
        containerWidth: Float,
        containerHeight: Float,
        scale: Float,
        panX: Float,
        panY: Float,
    ): Point2D {
        val baseX = fitRect.left + normX * fitRect.width
        val baseY = fitRect.top + normY * fitRect.height
        val cx = containerWidth / 2f
        val cy = containerHeight / 2f
        val screenX = (baseX - cx) * scale + cx + panX
        val screenY = (baseY - cy) * scale + cy + panY
        return Point2D(screenX, screenY)
    }

    /**
     * Inverse transform: screen tap pixel -> normalized [0, 1].
     * Returns null when the tap lands outside the ContentScale.Fit image area (letterbox margin).
     */
    fun screenToNormalized(
        screenX: Float,
        screenY: Float,
        fitRect: FitRect,
        containerWidth: Float,
        containerHeight: Float,
        scale: Float,
        panX: Float,
        panY: Float,
    ): Point2D? {
        if (scale <= 0f || fitRect.width <= 0f || fitRect.height <= 0f) return null
        val cx = containerWidth / 2f
        val cy = containerHeight / 2f
        val baseX = (screenX - panX - cx) / scale + cx
        val baseY = (screenY - panY - cy) / scale + cy
        val normX = (baseX - fitRect.left) / fitRect.width
        val normY = (baseY - fitRect.top) / fitRect.height
        if (normX < 0f || normX > 1f || normY < 0f || normY > 1f) return null
        return Point2D(normX, normY)
    }

    /**
     * Convert a fixed physical touch radius (e.g., 24dp in px) into normalized distance at current zoom,
     * so clustered markers separate naturally as the user zooms in.
     */
    fun clusterRadiusNormalized(
        touchRadiusPx: Float,
        fitRect: FitRect,
        scale: Float,
    ): Float {
        val denom = min(fitRect.width, fitRect.height) * scale.coerceAtLeast(1f)
        if (denom <= 0f) return 0.04f
        return touchRadiusPx / denom
    }

    fun markerVisualScale(zoomScale: Float): Float = 1f / zoomScale.coerceIn(1f, 2.5f)

    fun distance(ax: Float, ay: Float, bx: Float, by: Float): Float = hypot(ax - bx, ay - by)
}
