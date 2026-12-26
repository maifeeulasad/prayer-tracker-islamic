package com.mua.prayertracker.salah

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SalahSessionTest {

    private val prayer = SalahSession.PrayerContext(
        prayerId = "fajr",
        category = "fard",
        targetRakahs = 2,
        unitIds = listOf("fajr_fard_1", "fajr_fard_2"),
    )

    @Test
    fun posturesBeforeStartAreIgnored() {
        val session = SalahSession(prayer) { 0L }
        session.onPosture(Posture.QIYAM, 100L)
        assertEquals(SalahStage.IDLE, session.stage)
    }

    @Test
    fun stageDurationsAggregateAcrossStageChanges() {
        val session = SalahSession(prayer) { 0L }
        session.start()
        session.onPosture(Posture.QIYAM, 0L)
        session.onPosture(Posture.RUKU, 10_000L)       // QIYAM held 10 s
        session.onPosture(Posture.QIYAM, 15_000L)      // RUKU held 5 s → QAUMAH
        session.onPosture(Posture.SUJOOD, 18_000L)     // QAUMAH held 3 s → SUJOOD_1
        val summary = session.end(20_000L)              // SUJOOD_1 held 2 s

        assertEquals(10_000L, summary.stageDurationsMs[SalahStage.QIYAM])
        assertEquals(5_000L, summary.stageDurationsMs[SalahStage.RUKU])
        assertEquals(3_000L, summary.stageDurationsMs[SalahStage.QAUMAH])
        assertEquals(2_000L, summary.stageDurationsMs[SalahStage.SUJOOD_1])
    }

    @Test
    fun summaryReflectsTargetReached() {
        val session = SalahSession(prayer) { 0L }
        session.start()
        rakah(session, startMs = 0L)
        session.onPosture(Posture.QIYAM, 7_000L)
        rakah(session, startMs = 8_000L)
        val summary = session.end(15_000L)
        assertEquals(2, summary.rakahsCompleted)
        assertTrue(summary.reachedTarget)
    }

    @Test
    fun endIsIdempotent_butReturnsConsistentSummary() {
        val session = SalahSession(prayer) { 0L }
        session.start()
        session.onPosture(Posture.QIYAM, 0L)
        val first = session.end(5_000L)
        val second = session.end(9_999L)
        assertEquals(first.stageDurationsMs, second.stageDurationsMs)
    }

    @Test
    fun eventsFlowContainsLifecycleMarkers() {
        val session = SalahSession(prayer) { 0L }
        session.start()
        session.onPosture(Posture.QIYAM, 0L)
        val summary = session.end(100L)
        assertNotNull(summary.events.firstOrNull { it is SalahEvent.SessionStarted })
        assertTrue(summary.events.any { it is SalahEvent.StageChanged })
    }

    @Test
    fun targetReachedAutomaticallyFinishes() {
        val session = SalahSession(prayer) { 0L }
        session.start()
        rakah(session, startMs = 0L)
        session.onPosture(Posture.QIYAM, 7_000L)
        rakah(session, startMs = 8_000L)
        assertTrue(session.isFinished)
        // Further postures are ignored.
        session.onPosture(Posture.RUKU, 20_000L)
        assertFalse(session.stage == SalahStage.RUKU)
    }

    private fun rakah(session: SalahSession, startMs: Long) {
        var t = startMs
        session.onPosture(Posture.QIYAM, t); t += 1000
        session.onPosture(Posture.RUKU, t); t += 1000
        session.onPosture(Posture.QIYAM, t); t += 1000    // QAUMAH
        session.onPosture(Posture.SUJOOD, t); t += 1000   // SUJOOD_1
        session.onPosture(Posture.JALSA, t); t += 1000    // JALSA_BETWEEN
        session.onPosture(Posture.SUJOOD, t)              // SUJOOD_2 → rak'ah done
    }
}
