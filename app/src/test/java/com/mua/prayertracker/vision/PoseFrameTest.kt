package com.mua.prayertracker.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

class PoseFrameTest {

    private fun frame(vararg points: Point2D): PoseFrame =
        PoseFrame(
            keypoints = points.toList(),
            sourceWidth = 480,
            sourceHeight = 640,
            timestampMs = 1_000L,
        )

    private fun seventeenOf(score: Float = 0.9f): List<Point2D> =
        List(Keypoint.COUNT) { Point2D(0.1f * it, 0.1f * it, score) }

    @Test
    fun require17Keypoints() {
        assertThrows(IllegalArgumentException::class.java) { frame(Point2D(0f, 0f, 0f)) }
    }

    @Test
    fun indexingByEnumPointsAtTheRightEntry() {
        val points = seventeenOf()
        val f = PoseFrame(points, 480, 640, 0)
        assertSame(points[Keypoint.LEFT_WRIST.index], f[Keypoint.LEFT_WRIST])
        assertSame(points[Keypoint.NOSE.index], f[Keypoint.NOSE])
    }

    @Test
    fun meanScore_averagesAcrossAllKeypoints() {
        val f = PoseFrame(seventeenOf(score = 0.4f), 480, 640, 0)
        assertEquals(0.4f, f.meanScore, 1e-4f)
    }

    @Test
    fun tracked_countsKeypointsAtOrAboveThreshold() {
        val mixed = (0 until Keypoint.COUNT).map { i ->
            Point2D(0f, 0f, score = if (i < 10) 0.5f else 0.2f)
        }
        val f = PoseFrame(mixed, 480, 640, 0)
        assertEquals(10, f.tracked(threshold = 0.4f))
    }
}
