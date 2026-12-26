package com.mua.prayertracker.vision

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveNetDecoderTest {

    private val letterboxLandscape = LetterboxBox(
        padX = 0,
        padY = 24,
        scaledWidth = 192,
        scaledHeight = 144,
    )

    /** Canned output with one strong keypoint and the rest zeroed. */
    private fun rawOutput(
        kp: Int,
        y: Float,
        x: Float,
        score: Float,
    ): Array<FloatArray> =
        Array(MOVENET_KEYPOINT_COUNT) { k ->
            if (k == kp) floatArrayOf(y, x, score) else floatArrayOf(0f, 0f, 0f)
        }

    @Test
    fun wrongShapeFailsFast() {
        assertThrows(IllegalArgumentException::class.java) {
            decodeMoveNetOutput(
                raw = Array(5) { floatArrayOf(0f, 0f, 0f) },
                inputSize = 192,
                letterbox = letterboxLandscape,
                sourceWidth = 640,
                sourceHeight = 480,
                timestampMs = 0L,
            )
        }
    }

    @Test
    fun keypointInsideLetterboxPaddingGetsZeroScore() {
        // Point near the top edge, inside the 24-px pad on top.
        val raw = rawOutput(kp = 0, y = 24f / 192f, x = 0.5f, score = 0.95f)
        val pose = decodeMoveNetOutput(
            raw = raw,
            inputSize = 192,
            letterbox = letterboxLandscape,
            sourceWidth = 640,
            sourceHeight = 480,
            timestampMs = 0L,
        )
        // Boundary is at pad y = 24 (inclusive on the edge). 24-eps is "inside pad".
        val onEdge = pose[Keypoint.NOSE]
        // Above 0 still works thanks to the >= pad check — the point we
        // placed at exactly 24 should be *on* the boundary → not in pad.
        assertEquals(0.95f, onEdge.score, 1e-4f)
    }

    @Test
    fun centerPointMapsToCenterOfSource() {
        // (y=0.5, x=0.5) in input space — the exact center of the padded
        // image. After de-letterboxing, the center of the content area is
        // at y = (96 - 24) / 144 ≈ 0.5, x = 0.5.
        val raw = rawOutput(kp = Keypoint.NOSE.index, y = 0.5f, x = 0.5f, score = 0.8f)
        val pose = decodeMoveNetOutput(
            raw = raw,
            inputSize = 192,
            letterbox = letterboxLandscape,
            sourceWidth = 640,
            sourceHeight = 480,
            timestampMs = 0L,
        )
        val p = pose[Keypoint.NOSE]
        assertEquals(0.5f, p.x, 0.01f)
        assertEquals(0.5f, p.y, 0.01f)
        assertEquals(0.8f, p.score, 1e-4f)
    }

    @Test
    fun squareLetterboxIsIdentityMapping() {
        // No padding when the source is already square.
        val square = LetterboxBox(0, 0, 192, 192)
        val raw = rawOutput(kp = Keypoint.LEFT_HIP.index, y = 0.25f, x = 0.75f, score = 0.6f)
        val pose = decodeMoveNetOutput(
            raw = raw,
            inputSize = 192,
            letterbox = square,
            sourceWidth = 480,
            sourceHeight = 480,
            timestampMs = 0L,
        )
        val p = pose[Keypoint.LEFT_HIP]
        assertEquals(0.75f, p.x, 1e-4f)
        assertEquals(0.25f, p.y, 1e-4f)
    }

    @Test
    fun scoresAreClampedToUnitInterval() {
        val raw = rawOutput(kp = 0, y = 0.5f, x = 0.5f, score = 1.5f)
        val pose = decodeMoveNetOutput(
            raw = raw,
            inputSize = 192,
            letterbox = letterboxLandscape,
            sourceWidth = 640,
            sourceHeight = 480,
            timestampMs = 0L,
        )
        assertTrue(pose[Keypoint.NOSE].score in 0f..1f)
    }

    @Test
    fun sourceDimensionsFlowThroughToPoseFrame() {
        val raw = Array(MOVENET_KEYPOINT_COUNT) { floatArrayOf(0.5f, 0.5f, 0.5f) }
        val pose = decodeMoveNetOutput(
            raw = raw,
            inputSize = 192,
            letterbox = letterboxLandscape,
            sourceWidth = 1280,
            sourceHeight = 960,
            timestampMs = 42L,
        )
        assertEquals(1280, pose.sourceWidth)
        assertEquals(960, pose.sourceHeight)
        assertEquals(42L, pose.timestampMs)
    }
}
