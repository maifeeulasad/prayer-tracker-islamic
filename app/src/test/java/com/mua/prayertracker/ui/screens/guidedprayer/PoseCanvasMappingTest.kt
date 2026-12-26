package com.mua.prayertracker.ui.screens.guidedprayer

import androidx.compose.ui.geometry.Size
import com.mua.prayertracker.vision.Point2D
import org.junit.Assert.assertEquals
import org.junit.Test

class PoseCanvasMappingTest {

    @Test
    fun squareCanvasOverSquareSource_mapsOneToOne() {
        val mapping = PoseCanvasMapping.compute(Size(200f, 200f), 100, 100)
        assertEquals(0f, mapping.offsetX, EPS)
        assertEquals(0f, mapping.offsetY, EPS)
        assertEquals(200f, mapping.displayWidth, EPS)
        assertEquals(200f, mapping.displayHeight, EPS)
    }

    @Test
    fun portraitCanvasOverLandscapeSource_letterboxesVertically() {
        // 100-wide canvas, 200-tall. Source 4:3. Fit-center scales to 100×75.
        val mapping = PoseCanvasMapping.compute(Size(100f, 200f), 400, 300)
        assertEquals(0f, mapping.offsetX, EPS)
        assertEquals(62.5f, mapping.offsetY, EPS)   // (200 - 75) / 2
        assertEquals(100f, mapping.displayWidth, EPS)
        assertEquals(75f, mapping.displayHeight, EPS)
    }

    @Test
    fun centerOfSource_mapsToCenterOfContentRect() {
        val mapping = PoseCanvasMapping.compute(Size(100f, 200f), 400, 300)
        val center = mapping.toCanvas(Point2D(0.5f, 0.5f, 1f))
        assertEquals(50f, center.x, EPS)
        // Content rect is (0,62.5) .. (100,137.5); center y = 100.
        assertEquals(100f, center.y, EPS)
    }

    @Test
    fun zeroSourceDoesNotDivideByZero() {
        val mapping = PoseCanvasMapping.compute(Size(100f, 200f), 0, 0)
        assertEquals(100f, mapping.displayWidth, EPS)
        assertEquals(200f, mapping.displayHeight, EPS)
    }

    companion object {
        private const val EPS = 1e-3f
    }
}
