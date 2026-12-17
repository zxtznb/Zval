package com.zval.lineups

import com.zval.lineups.ui.components.MinimapCoordTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MinimapCoordTransformTest {
    @Test
    fun forwardAndInverseTransformAccuracyAcrossAspectRatiosAndZoom() {
        val cases = listOf(
            Triple(390f, 520f, 1.0f),
            Triple(390f, 520f, 2.4f),
            Triple(1080f, 1600f, 4.8f),
            Triple(844f, 390f, 3.2f),
        )
        for ((w, h, zoom) in cases) {
            val fit = MinimapCoordTransform.computeFitRect(w, h, 1536f, 1536f)
            val panX = 35f
            val panY = -22f
            val samplePoints = listOf(0.05f to 0.05f, 0.398f to 0.295f, 0.5f to 0.5f, 0.92f to 0.87f)
            for ((nx, ny) in samplePoints) {
                val screen = MinimapCoordTransform.normalizedToScreen(nx, ny, fit, w, h, zoom, panX, panY)
                val back = MinimapCoordTransform.screenToNormalized(screen.x, screen.y, fit, w, h, zoom, panX, panY)
                assertNotNull("Expected valid inverse for ($nx,$ny)", back)
                assertEquals(nx, back!!.x, 1e-4f)
                assertEquals(ny, back.y, 1e-4f)
            }
        }
    }

    @Test
    fun tapInLetterboxAreaReturnsNull() {
        // Tall portrait container with square map leaves top & bottom letterbox bands
        val fit = MinimapCoordTransform.computeFitRect(390f, 600f, 1536f, 1536f)
        assertTrue(fit.top > 90f)
        val topMarginTap = MinimapCoordTransform.screenToNormalized(195f, 10f, fit, 390f, 600f, 1f, 0f, 0f)
        val bottomMarginTap = MinimapCoordTransform.screenToNormalized(195f, 590f, fit, 390f, 600f, 1f, 0f, 0f)
        assertNull(topMarginTap)
        assertNull(bottomMarginTap)
    }

    @Test
    fun clusterRadiusShrinksProportionallyWithZoom() {
        val fit = MinimapCoordTransform.computeFitRect(390f, 520f, 1536f, 1536f)
        val r1x = MinimapCoordTransform.clusterRadiusNormalized(touchRadiusPx = 72f, fitRect = fit, scale = 1f)
        val r3x = MinimapCoordTransform.clusterRadiusNormalized(touchRadiusPx = 72f, fitRect = fit, scale = 3f)
        assertEquals(r1x / 3f, r3x, 1e-5f)
    }
}
