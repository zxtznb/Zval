package com.zval.lineups

import com.zval.lineups.model.TargetType
import com.zval.lineups.ui.components.MinimapClustering
import com.zval.lineups.ui.components.MinimapCoordTransform
import com.zval.lineups.ui.components.MinimapMarker
import com.zval.lineups.ui.components.Point2D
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

    @Test
    fun hitTestGroupsMatchesRenderedClusterAnchor() {
        val m1 = MinimapMarker(id = "a", targetType = TargetType.POINT, landX = 0.50f, landY = 0.50f)
        val m2 = MinimapMarker(id = "b", targetType = TargetType.POINT, landX = 0.58f, landY = 0.50f)
        val radius = 0.10f

        // Both markers cluster at m1's anchor (0.50, 0.50)
        val grouped = MinimapClustering.groups(listOf(m1, m2), radius)
        assertEquals(1, grouped.size)
        assertEquals(listOf("a", "b"), grouped.first().map { it.id })

        // Tapping the left side of the rendered cluster badge (dist 0.08 from m1, 0.16 from m2) returns both
        val badgeEdgeTap = MinimapClustering.hitTestGroups(listOf(m1, m2), Point2D(0.42f, 0.50f), radius)
        assertEquals(listOf("a", "b"), badgeEdgeTap)

        // Tapping empty space near hidden m2 (dist 0.15 from rendered anchor) does not trigger a phantom hit
        val emptySpaceTap = MinimapClustering.hitTestGroups(listOf(m1, m2), Point2D(0.65f, 0.50f), radius)
        assertTrue(emptySpaceTap.isEmpty())
    }
}
