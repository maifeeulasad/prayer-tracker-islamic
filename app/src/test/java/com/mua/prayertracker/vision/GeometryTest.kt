package com.mua.prayertracker.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeometryTest {

    private fun p(x: Float, y: Float, score: Float = 1f) = Point2D(x, y, score)

    @Test
    fun midpoint_averagesCoordinatesAndKeepsMinScore() {
        val mid = Geometry.midpoint(p(0f, 0f, 0.9f), p(1f, 1f, 0.3f))
        assertEquals(0.5f, mid.x, EPS)
        assertEquals(0.5f, mid.y, EPS)
        assertEquals(0.3f, mid.score, EPS)
    }

    @Test
    fun distance_isEuclidean() {
        assertEquals(5f, Geometry.distance(p(0f, 0f), p(3f, 4f)), EPS)
    }

    @Test
    fun angleAt_rightAngle() {
        // a-b-c with b at origin, a straight up, c straight right → 90°
        val angle = Geometry.angleAt(p(0f, 1f), p(0f, 0f), p(1f, 0f))
        assertEquals(90f, angle, 0.01f)
    }

    @Test
    fun angleAt_straightLine() {
        // 180° — b is between a and c
        val angle = Geometry.angleAt(p(0f, 0f), p(1f, 0f), p(2f, 0f))
        assertEquals(180f, angle, 0.01f)
    }

    @Test
    fun angleAt_zeroLengthReturnsNaN() {
        assertTrue(Geometry.angleAt(p(0f, 0f), p(0f, 0f), p(1f, 0f)).isNaN())
    }

    @Test
    fun angleFromVertical_standingIsNearZero() {
        // Shoulders directly above hips: trunk vertical.
        val hips = p(0.5f, 0.8f)
        val shoulders = p(0.5f, 0.3f)
        val angle = Geometry.angleFromVertical(from = hips, to = shoulders)
        assertEquals(0f, angle, 0.01f)
    }

    @Test
    fun angleFromVertical_bowingIsNearNinety() {
        // Shoulders at the same height as hips but to the left: horizontal.
        val hips = p(0.5f, 0.5f)
        val shoulders = p(0.1f, 0.5f)
        val angle = Geometry.angleFromVertical(from = hips, to = shoulders)
        assertEquals(90f, angle, 0.01f)
    }

    @Test
    fun angleFromVertical_leftOrRightBowGivesSameAngle() {
        val hips = p(0.5f, 0.5f)
        val left = p(0.1f, 0.4f)
        val right = p(0.9f, 0.4f)
        assertEquals(
            Geometry.angleFromVertical(hips, left),
            Geometry.angleFromVertical(hips, right),
            EPS,
        )
    }

    @Test
    fun meanScore_averagesPointScores() {
        val mean = Geometry.meanScore(p(0f, 0f, 0.2f), p(1f, 1f, 0.8f))
        assertEquals(0.5f, mean, EPS)
    }

    @Test
    fun meanScore_emptyReturnsZero() {
        assertEquals(0f, Geometry.meanScore(), EPS)
    }

    companion object {
        private const val EPS = 1e-4f
    }
}
