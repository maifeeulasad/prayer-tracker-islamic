package com.mua.prayertracker.vision

import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Geometry helpers for pose features. Pure Kotlin — no Android imports —
 * so posture tests can run as host JVM tests.
 *
 * All angles are in degrees. Coordinates can be either normalized
 * (`[0, 1]`) or pixel — the math is independent of scale.
 */
object Geometry {

    /** Midpoint of two 2-D points. */
    fun midpoint(a: Point2D, b: Point2D): Point2D =
        Point2D(
            x = (a.x + b.x) / 2f,
            y = (a.y + b.y) / 2f,
            score = min(a.score, b.score),
        )

    /** Euclidean distance between two 2-D points. */
    fun distance(a: Point2D, b: Point2D): Float =
        hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble()).toFloat()

    /**
     * Interior angle at `b`, formed by `a—b—c`. Returns 0 .. 180.
     *
     * NaN/zero-length inputs return `Float.NaN`.
     */
    fun angleAt(a: Point2D, b: Point2D, c: Point2D): Float {
        val baX = a.x - b.x; val baY = a.y - b.y
        val bcX = c.x - b.x; val bcY = c.y - b.y
        val baLen = sqrt((baX * baX + baY * baY).toDouble())
        val bcLen = sqrt((bcX * bcX + bcY * bcY).toDouble())
        if (baLen == 0.0 || bcLen == 0.0) return Float.NaN
        val cosine = ((baX * bcX + baY * bcY) / (baLen * bcLen))
            .coerceIn(-1.0, 1.0)
        return Math.toDegrees(acos(cosine)).toFloat()
    }

    /**
     * Angle the vector `from → to` makes with the vertical axis — image
     * `+y` pointing down. Returns 0 .. 180.
     *
     * `0°`  → trunk vertical (standing / sitting upright).
     * `90°` → trunk horizontal (Ruku).
     * `180°` → trunk pointing up from `from` (upside-down; not expected).
     */
    fun angleFromVertical(from: Point2D, to: Point2D): Float {
        val dx = to.x - from.x
        // y axis flipped: on the image, smaller y is higher up
        val dy = from.y - to.y
        // Angle from +y (up): atan2(|dx|, dy). Clamp so NaN doesn't escape.
        val radians = atan2(kotlin.math.abs(dx).toDouble(), dy.toDouble())
        val degrees = Math.toDegrees(radians).toFloat()
        return max(0f, min(180f, degrees))
    }

    /**
     * Mean score across the given [points], or 0 when the list is empty.
     */
    fun meanScore(vararg points: Point2D): Float {
        if (points.isEmpty()) return 0f
        var sum = 0f
        for (p in points) sum += p.score
        return sum / points.size
    }

    @Suppress("unused")
    private const val RAD_PER_DEG: Double = PI / 180.0
}
