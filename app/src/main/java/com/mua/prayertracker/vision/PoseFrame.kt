package com.mua.prayertracker.vision

/** A single keypoint in normalized (0..1) coordinates of the source frame. */
data class Point2D(val x: Float, val y: Float, val score: Float) {
    fun scaled(width: Int, height: Int): Pair<Float, Float> =
        (x * width) to (y * height)
}

/**
 * One frame of pose output.
 *
 * Coordinates are expressed as fractions of the frame the pose was estimated
 * from (`sourceWidth × sourceHeight`), independent of the inference input
 * size — the estimator reverses any letterbox padding before populating this.
 *
 * `keypoints` always has 17 entries indexed by [Keypoint.index].
 */
data class PoseFrame(
    val keypoints: List<Point2D>,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val timestampMs: Long,
) {
    init {
        require(keypoints.size == Keypoint.COUNT) {
            "PoseFrame must have exactly ${Keypoint.COUNT} keypoints (got ${keypoints.size})"
        }
    }

    operator fun get(keypoint: Keypoint): Point2D = keypoints[keypoint.index]

    /** Mean score across all 17 keypoints, in [0, 1]. */
    val meanScore: Float
        get() {
            var sum = 0f
            for (p in keypoints) sum += p.score
            return sum / Keypoint.COUNT
        }

    /** Number of keypoints whose score meets [threshold]. */
    fun tracked(threshold: Float = DEFAULT_TRACK_THRESHOLD): Int =
        keypoints.count { it.score >= threshold }

    companion object {
        /**
         * Below this score we consider a keypoint too unreliable for
         * geometry. Matches the typical MoveNet tutorial threshold.
         */
        const val DEFAULT_TRACK_THRESHOLD: Float = 0.3f
    }
}
