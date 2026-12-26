package com.mua.prayertracker.vision

import com.mua.prayertracker.salah.Posture
import org.junit.Assert.assertEquals
import org.junit.Test

class RuleBasedPostureClassifierTest {

    private val classifier = RuleBasedPostureClassifier()

    private fun features(
        torso: Float = 0f,
        knee: Float = 170f,
        headY: Float = 0.1f,
        hipY: Float = 0.5f,
        shoulderY: Float = 0.2f,
        torsoVisibility: Float = 0.9f,
        trackedCount: Int = 15,
        confidence: Float = 0.9f,
    ) = PostureFeatures(
        torsoAngleFromVertical = torso,
        hipFlexionAngle = Float.NaN,
        kneeAngle = knee,
        headY = headY,
        hipY = hipY,
        shoulderY = shoulderY,
        torsoVisibility = torsoVisibility,
        trackedCount = trackedCount,
        confidence = confidence,
    )

    @Test
    fun unknownFeaturesStayUnknown() {
        assertEquals(Posture.UNKNOWN, classifier.classify(PostureFeatures.UNKNOWN).posture)
    }

    @Test
    fun qiyam_uprightTorsoAndStraightKnees() {
        val result = classifier.classify(features(torso = 10f, knee = 170f, hipY = 0.45f))
        assertEquals(Posture.QIYAM, result.posture)
    }

    @Test
    fun ruku_horizontalTorsoAndStraightKnees() {
        val result = classifier.classify(features(torso = 85f, knee = 155f, hipY = 0.5f, headY = 0.5f))
        assertEquals(Posture.RUKU, result.posture)
    }

    @Test
    fun sujood_headAndHipsBothLow() {
        val result = classifier.classify(
            features(torso = 45f, knee = 70f, headY = 0.85f, hipY = 0.78f)
        )
        assertEquals(Posture.SUJOOD, result.posture)
    }

    @Test
    fun jalsa_uprightBentKneesHipsLow() {
        val result = classifier.classify(
            features(torso = 15f, knee = 60f, hipY = 0.65f)
        )
        assertEquals(Posture.JALSA, result.posture)
    }

    @Test
    fun intermediateTransitionBetweenRukuAndSujoodIsUnknown() {
        // Torso tilted but head not yet low, hips not yet low.
        val result = classifier.classify(
            features(torso = 50f, knee = 150f, headY = 0.5f, hipY = 0.55f)
        )
        assertEquals(Posture.UNKNOWN, result.posture)
    }

    @Test
    fun confidencePropagatesFromFeatures() {
        val result = classifier.classify(features(torso = 10f, knee = 170f, confidence = 0.42f))
        assertEquals(0.42f, result.confidence, 1e-4f)
    }
}
