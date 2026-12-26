package com.mua.prayertracker.ui.screens.guidedprayer

import com.mua.prayertracker.salah.SalahStage
import org.junit.Assert.assertEquals
import org.junit.Test

class GuidedPrayerSummaryTest {

    @Test
    fun formatDuration_rendersMillisSecondsAndMinutes() {
        assertEquals("250 ms", formatDuration(250))
        assertEquals("5 s", formatDuration(5_000))
        assertEquals("1:05", formatDuration(65_000))
        assertEquals("10:00", formatDuration(600_000))
    }

    @Test
    fun postureRows_skipsIdleAndDoneAndZeroDurations() {
        val rows = postureRows(
            mapOf(
                SalahStage.IDLE to 1000L,
                SalahStage.QIYAM to 5000L,
                SalahStage.RUKU to 0L,
                SalahStage.SUJOOD_1 to 4000L,
                SalahStage.DONE to 9999L,
            )
        )
        val labels = rows.map { it.label }
        assertEquals(listOf("Qiyam", "Sujood 1"), labels)
    }

    @Test
    fun postureRows_preserveStageOrder() {
        val rows = postureRows(
            mapOf(
                SalahStage.SUJOOD_2 to 3000L,
                SalahStage.QIYAM to 5000L,
                SalahStage.RUKU to 2000L,
            )
        )
        // Stage order in the enum is Qiyam, Ruku, …, Sujood_2.
        assertEquals(listOf("Qiyam", "Ruku", "Sujood 2"), rows.map { it.label })
    }
}
