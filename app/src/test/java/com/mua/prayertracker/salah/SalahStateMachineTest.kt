package com.mua.prayertracker.salah

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SalahStateMachineTest {

    private val events = mutableListOf<SalahEvent>()
    private fun fsm(target: Int = 2): SalahStateMachine {
        events.clear()
        return SalahStateMachine(target) { events.add(it) }
    }

    private fun SalahStateMachine.rakahSequence(startMs: Long = 0L) {
        var t = startMs
        onPosture(Posture.QIYAM, t); t += 1000
        onPosture(Posture.RUKU, t); t += 1000
        onPosture(Posture.QIYAM, t); t += 1000       // QAUMAH
        onPosture(Posture.SUJOOD, t); t += 1000      // SUJOOD_1
        onPosture(Posture.JALSA, t); t += 1000       // JALSA_BETWEEN
        onPosture(Posture.SUJOOD, t); t += 1000      // SUJOOD_2 → rak'ah complete
    }

    @Test
    fun invalidTargetThrows() {
        assertThrows(IllegalArgumentException::class.java) { SalahStateMachine(0) }
        assertThrows(IllegalArgumentException::class.java) { SalahStateMachine(11) }
    }

    @Test
    fun firstPostureEmitsSessionStarted() {
        val machine = fsm(target = 2)
        machine.onPosture(Posture.QIYAM, atMs = 10L)
        assertTrue(events.first() is SalahEvent.SessionStarted)
        assertEquals(2, (events.first() as SalahEvent.SessionStarted).targetRakahs)
    }

    @Test
    fun oneRakahIncrementsCountAndEmitsRakahCompleted() {
        val machine = fsm(target = 4)
        machine.rakahSequence()
        assertEquals(1, machine.rakahsCompleted)
        val rakahEvents = events.filterIsInstance<SalahEvent.RakahCompleted>()
        assertEquals(1, rakahEvents.size)
        assertEquals(1, rakahEvents.first().rakahNumber)
        assertEquals(SalahStage.SUJOOD_2, machine.stage)
    }

    @Test
    fun twoRakahPrayerCompletesAtTarget() {
        val machine = fsm(target = 2)
        machine.rakahSequence(0L)
        // Stand up for rak'ah 2.
        machine.onPosture(Posture.QIYAM, 10_000L)
        assertEquals(SalahStage.QIYAM, machine.stage)
        machine.rakahSequence(11_000L)
        assertEquals(2, machine.rakahsCompleted)
        assertEquals(SalahStage.DONE, machine.stage)
        assertTrue(events.any { it is SalahEvent.SessionCompleted })
    }

    @Test
    fun unknownPosturesAreIgnored() {
        val machine = fsm()
        machine.onPosture(Posture.QIYAM, 0L)
        val stageAfterStart = machine.stage
        repeat(5) { machine.onPosture(Posture.UNKNOWN, 100L * it) }
        assertEquals(stageAfterStart, machine.stage)
    }

    @Test
    fun invalidTransitionIsIgnored() {
        val machine = fsm()
        machine.onPosture(Posture.QIYAM, 0L)
        // From QIYAM, SUJOOD is not a valid next posture.
        machine.onPosture(Posture.SUJOOD, 100L)
        assertEquals(SalahStage.QIYAM, machine.stage)
    }

    @Test
    fun repeatedSamePostureDoesNotEmitDuplicateStageChange() {
        val machine = fsm()
        machine.onPosture(Posture.QIYAM, 0L)
        machine.onPosture(Posture.QIYAM, 100L)
        machine.onPosture(Posture.QIYAM, 200L)
        val stageChanges = events.filterIsInstance<SalahEvent.StageChanged>()
        assertEquals(1, stageChanges.size)
    }

    @Test
    fun jalsaFinalAfterSecondSujoodOptional() {
        val machine = fsm(target = 2)
        machine.rakahSequence(0L)
        machine.onPosture(Posture.JALSA, 7_000L)  // Sits for Tashahhud instead of standing.
        assertEquals(SalahStage.JALSA_FINAL, machine.stage)
        machine.onPosture(Posture.QIYAM, 10_000L)  // Then stands for rak'ah 2.
        assertEquals(SalahStage.QIYAM, machine.stage)
        machine.rakahSequence(11_000L)
        assertEquals(2, machine.rakahsCompleted)
        assertEquals(SalahStage.DONE, machine.stage)
    }

    @Test
    fun afterDoneNoMoreTransitions() {
        val machine = fsm(target = 1)
        machine.rakahSequence(0L)
        machine.onPosture(Posture.QIYAM, 7_000L)
        machine.onPosture(Posture.RUKU, 8_000L)
        assertEquals(SalahStage.DONE, machine.stage)
    }

    @Test
    fun rakahCompletesOnJalsaToSujoodEdge() {
        // The rak'ah event should fire *exactly* at the second Sujood of
        // the current rak'ah, not later.
        val machine = fsm(target = 4)
        machine.rakahSequence(0L)
        val rakah = events.filterIsInstance<SalahEvent.RakahCompleted>().first()
        assertEquals(5_000L, rakah.atMs)
    }
}
