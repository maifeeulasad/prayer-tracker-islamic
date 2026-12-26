package com.mua.prayertracker.salah

/**
 * Smooths single-frame [Posture] guesses into a stable signal.
 *
 * A posture is reported only after it has been seen for [minFrames]
 * consecutive frames, each at confidence ≥ [minConfidence]. A single
 * flicker to a different posture (or a drop in confidence) resets the
 * counter.
 *
 * Not thread-safe — expected to be driven from the single analyzer
 * thread CameraX binds its executor to.
 *
 * @param minFrames   how many consecutive frames the candidate posture
 *   must hold before it is accepted. At 30 fps, 8 frames ≈ 267 ms.
 * @param minConfidence  per-frame confidence cutoff, 0..1.
 * @param lossGraceFrames  how many below-confidence frames in a row are
 *   tolerated before the gate resets. Lets a single blurry frame slip by
 *   without losing a settled posture.
 */
class StablePostureGate(
    private val minFrames: Int = DEFAULT_MIN_FRAMES,
    private val minConfidence: Float = DEFAULT_MIN_CONFIDENCE,
    private val lossGraceFrames: Int = DEFAULT_LOSS_GRACE,
) {

    init {
        require(minFrames >= 1) { "minFrames must be ≥ 1 (was $minFrames)" }
        require(minConfidence in 0f..1f) {
            "minConfidence must be in [0, 1] (was $minConfidence)"
        }
        require(lossGraceFrames >= 0) { "lossGraceFrames must be ≥ 0" }
    }

    private var candidate: Posture = Posture.UNKNOWN
    private var holdCount: Int = 0
    private var lowConfidenceStreak: Int = 0
    private var reported: Posture = Posture.UNKNOWN

    /** The posture the gate currently reports; UNKNOWN until a candidate stabilizes. */
    val currentPosture: Posture get() = reported

    /**
     * Feed a frame. Returns the currently reported posture.
     */
    fun update(posture: Posture, confidence: Float): Posture {
        if (confidence < minConfidence) {
            lowConfidenceStreak++
            if (lowConfidenceStreak > lossGraceFrames) {
                candidate = Posture.UNKNOWN
                holdCount = 0
                reported = Posture.UNKNOWN
            }
            return reported
        }
        lowConfidenceStreak = 0

        if (posture != candidate) {
            candidate = posture
            holdCount = 1
        } else {
            holdCount++
        }

        if (holdCount >= minFrames && candidate != Posture.UNKNOWN) {
            reported = candidate
        }
        return reported
    }

    /** Resets the gate — forgets its candidate and reported posture. */
    fun reset() {
        candidate = Posture.UNKNOWN
        holdCount = 0
        lowConfidenceStreak = 0
        reported = Posture.UNKNOWN
    }

    companion object {
        const val DEFAULT_MIN_FRAMES: Int = 8
        const val DEFAULT_MIN_CONFIDENCE: Float = 0.5f
        const val DEFAULT_LOSS_GRACE: Int = 3
    }
}
