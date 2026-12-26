package com.mua.prayertracker.salah

import org.junit.Assert.assertEquals
import org.junit.Test

class StablePostureGateTest {

    @Test
    fun doesNotReportUntilMinFramesHaveHeld() {
        val gate = StablePostureGate(minFrames = 3, minConfidence = 0.5f, lossGraceFrames = 0)
        assertEquals(Posture.UNKNOWN, gate.update(Posture.QIYAM, 0.9f))
        assertEquals(Posture.UNKNOWN, gate.update(Posture.QIYAM, 0.9f))
        assertEquals(Posture.QIYAM, gate.update(Posture.QIYAM, 0.9f))
    }

    @Test
    fun rejectsFramesBelowConfidenceThreshold() {
        val gate = StablePostureGate(minFrames = 2, minConfidence = 0.7f, lossGraceFrames = 0)
        repeat(5) {
            assertEquals(Posture.UNKNOWN, gate.update(Posture.QIYAM, 0.4f))
        }
    }

    @Test
    fun flickerToDifferentPostureResetsCounter() {
        val gate = StablePostureGate(minFrames = 3, minConfidence = 0.5f, lossGraceFrames = 0)
        gate.update(Posture.QIYAM, 0.9f)
        gate.update(Posture.QIYAM, 0.9f)
        // Flicker — single different frame drops the hold back to 1.
        assertEquals(Posture.UNKNOWN, gate.update(Posture.RUKU, 0.9f))
        assertEquals(Posture.UNKNOWN, gate.update(Posture.QIYAM, 0.9f))
        assertEquals(Posture.UNKNOWN, gate.update(Posture.QIYAM, 0.9f))
        assertEquals(Posture.QIYAM, gate.update(Posture.QIYAM, 0.9f))
    }

    @Test
    fun lossGraceAbsorbsOneBadFrameWithoutLosingReportedPosture() {
        val gate = StablePostureGate(minFrames = 2, minConfidence = 0.5f, lossGraceFrames = 2)
        gate.update(Posture.QIYAM, 0.9f)
        assertEquals(Posture.QIYAM, gate.update(Posture.QIYAM, 0.9f))

        // Two low-confidence frames inside the grace — reported stays.
        assertEquals(Posture.QIYAM, gate.update(Posture.QIYAM, 0.1f))
        assertEquals(Posture.QIYAM, gate.update(Posture.QIYAM, 0.1f))

        // Third exceeds the grace — reset.
        assertEquals(Posture.UNKNOWN, gate.update(Posture.QIYAM, 0.1f))
    }

    @Test
    fun reportedPostureSticksUntilDifferentPostureStabilizes() {
        val gate = StablePostureGate(minFrames = 2, minConfidence = 0.5f, lossGraceFrames = 0)
        gate.update(Posture.QIYAM, 0.9f)
        gate.update(Posture.QIYAM, 0.9f)
        assertEquals(Posture.QIYAM, gate.currentPosture)

        // Not enough Ruku frames yet — still reports Qiyam.
        assertEquals(Posture.QIYAM, gate.update(Posture.RUKU, 0.9f))
        // Ruku holds long enough — now the reported posture flips.
        assertEquals(Posture.RUKU, gate.update(Posture.RUKU, 0.9f))
    }

    @Test
    fun unknownCandidateDoesNotBecomeReported() {
        val gate = StablePostureGate(minFrames = 2, minConfidence = 0f, lossGraceFrames = 0)
        repeat(10) { gate.update(Posture.UNKNOWN, 1f) }
        assertEquals(Posture.UNKNOWN, gate.currentPosture)
    }

    @Test
    fun resetForgetsEverything() {
        val gate = StablePostureGate(minFrames = 1, minConfidence = 0.5f, lossGraceFrames = 0)
        gate.update(Posture.QIYAM, 0.9f)
        assertEquals(Posture.QIYAM, gate.currentPosture)
        gate.reset()
        assertEquals(Posture.UNKNOWN, gate.currentPosture)
    }
}
