package com.mua.prayertracker.vision

/**
 * Pure-Kotlin decoder for the MoveNet SinglePose output tensor.
 *
 * Kept in its own file (no Android imports) so host-JVM tests can drive it
 * directly with canned `(y, x, score)` arrays.
 *
 * MoveNet outputs coordinates normalized to the inference input (e.g.
 * 192 × 192). Here we reverse the letterbox padding we applied during
 * preprocessing and return coordinates normalized to the original frame.
 * Keypoints that fall inside the letterbox bars get score 0 — the model
 * sometimes "sees" something in that gray margin, and we don't want to
 * trust it.
 */
internal data class LetterboxBox(
    val padX: Int,
    val padY: Int,
    val scaledWidth: Int,
    val scaledHeight: Int,
)

internal const val MOVENET_KEYPOINT_COUNT: Int = 17
internal const val MOVENET_FIELDS_PER_KEYPOINT: Int = 3

internal fun decodeMoveNetOutput(
    raw: Array<FloatArray>,
    inputSize: Int,
    letterbox: LetterboxBox,
    sourceWidth: Int,
    sourceHeight: Int,
    timestampMs: Long,
): PoseFrame {
    require(raw.size == MOVENET_KEYPOINT_COUNT) {
        "raw output must have $MOVENET_KEYPOINT_COUNT rows (got ${raw.size})"
    }

    val size = inputSize.toFloat()
    val padXPx = letterbox.padX.toFloat()
    val padYPx = letterbox.padY.toFloat()
    val scaledW = letterbox.scaledWidth.toFloat()
    val scaledH = letterbox.scaledHeight.toFloat()

    val keypoints = ArrayList<Point2D>(MOVENET_KEYPOINT_COUNT)
    for (k in 0 until MOVENET_KEYPOINT_COUNT) {
        val yIn = raw[k][0] * size
        val xIn = raw[k][1] * size
        val rawScore = raw[k][2]

        val insidePad =
            xIn < padXPx || xIn > padXPx + scaledW ||
                yIn < padYPx || yIn > padYPx + scaledH

        val x = if (scaledW > 0f) (xIn - padXPx) / scaledW else 0f
        val y = if (scaledH > 0f) (yIn - padYPx) / scaledH else 0f

        keypoints.add(
            Point2D(
                x = x.coerceIn(0f, 1f),
                y = y.coerceIn(0f, 1f),
                score = if (insidePad) 0f else rawScore.coerceIn(0f, 1f),
            )
        )
    }

    return PoseFrame(
        keypoints = keypoints,
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
        timestampMs = timestampMs,
    )
}
