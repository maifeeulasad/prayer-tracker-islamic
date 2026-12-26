package com.mua.prayertracker.vision

import com.mua.prayertracker.salah.Posture

/**
 * Picks a [Posture] from one frame's [PostureFeatures].
 *
 * Classifiers are **stateless by contract** — temporal smoothing happens
 * in the gate (M5), and the state machine (M6) decides what each posture
 * means in context.
 */
fun interface PostureClassifier {
    /** Returns the picked posture and the frame's confidence. */
    fun classify(features: PostureFeatures): Classification

    data class Classification(val posture: Posture, val confidence: Float)
}

/**
 * Rule-based first pass, from `docs/camera-salah-tracker.md` §7.
 *
 * Thresholds are deliberately generous — the gate dedupes short spikes,
 * and the state machine rejects transitions that don't fit the Salah
 * sequence, so a loose single-frame rule is fine.
 */
class RuleBasedPostureClassifier : PostureClassifier {

    override fun classify(features: PostureFeatures): PostureClassifier.Classification {
        // Guard clause — extractor already returns UNKNOWN for bad frames.
        if (features === PostureFeatures.UNKNOWN ||
            features.torsoAngleFromVertical.isNaN()
        ) {
            return UNKNOWN
        }

        val torso = features.torsoAngleFromVertical
        val knee = features.kneeAngle
        val hipY = features.hipY
        val headY = features.headY
        val base = features.confidence

        // Sujood — head and hips both low in the frame, regardless of
        // trunk angle (which flips around on prostration).
        if (headY > SUJOOD_HEAD_Y_THRESHOLD && hipY > SUJOOD_HIP_Y_THRESHOLD) {
            return PostureClassifier.Classification(Posture.SUJOOD, base)
        }

        val torsoUpright = torso in 0f..TORSO_UPRIGHT_MAX
        if (torsoUpright) {
            // Jalsa — upright but seated: hips far from top of frame AND
            // either the knees are bent OR the hips have come down from
            // the standing position (hipY cutoff from Salah instructional
            // material placing hips roughly at mid-image when sitting).
            val kneesBent = !knee.isNaN() && knee < JALSA_KNEE_MAX
            val hipsLow = hipY > JALSA_HIP_Y_THRESHOLD
            if (kneesBent && hipsLow) {
                return PostureClassifier.Classification(Posture.JALSA, base)
            }
            if (!knee.isNaN() && knee >= QIYAM_KNEE_MIN) {
                return PostureClassifier.Classification(Posture.QIYAM, base)
            }
        }

        // Ruku — trunk horizontal-ish, knees reasonably straight.
        val torsoHorizontal = torso in RUKU_TORSO_MIN..RUKU_TORSO_MAX
        if (torsoHorizontal && (!knee.isNaN() && knee > RUKU_KNEE_MIN)) {
            return PostureClassifier.Classification(Posture.RUKU, base)
        }

        return UNKNOWN
    }

    companion object {
        /** Returned whenever no rule fires or the frame is unusable. */
        val UNKNOWN: PostureClassifier.Classification =
            PostureClassifier.Classification(Posture.UNKNOWN, 0f)

        // Torso bands (degrees from vertical).
        const val TORSO_UPRIGHT_MAX: Float = 30f
        const val RUKU_TORSO_MIN: Float = 60f
        const val RUKU_TORSO_MAX: Float = 120f

        // Knee bands (degrees).
        const val QIYAM_KNEE_MIN: Float = 150f
        const val JALSA_KNEE_MAX: Float = 100f
        const val RUKU_KNEE_MIN: Float = 140f

        // Y thresholds in the frame (0 top, 1 bottom).
        const val SUJOOD_HEAD_Y_THRESHOLD: Float = 0.75f
        const val SUJOOD_HIP_Y_THRESHOLD: Float = 0.70f
        const val JALSA_HIP_Y_THRESHOLD: Float = 0.55f
    }
}
