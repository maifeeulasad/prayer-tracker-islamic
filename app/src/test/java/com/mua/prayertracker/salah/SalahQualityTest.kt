package com.mua.prayertracker.salah

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SalahQualityTest {

    private val ctx = SalahSession.PrayerContext(
        prayerId = "fajr",
        category = "fard",
        targetRakahs = 2,
        unitIds = listOf("fajr_fard_1", "fajr_fard_2"),
    )

    private fun summary(
        durations: Map<SalahStage, Long>,
        rakahs: Int = ctx.targetRakahs,
        meanConfidence: Float? = null,
    ) = SalahSession.Summary(
        prayer = ctx,
        rakahsCompleted = rakahs,
        stageDurationsMs = durations,
        events = emptyList(),
        endedAt = 0L,
        meanFrameConfidence = meanConfidence,
    )

    @Test
    fun completionIsOneHundredWhenTargetReached() {
        val report = SalahQuality.report(summary(mapOf(SalahStage.QIYAM to 10_000L)))
        assertEquals(100, report.completionScore)
    }

    @Test
    fun completionIsRatioWhenNotReached() {
        val report = SalahQuality.report(
            summary(mapOf(SalahStage.QIYAM to 10_000L), rakahs = 1)
        )
        assertEquals(50, report.completionScore)
    }

    @Test
    fun timingIsOneHundredWhenEveryStageMeetsItsMinimum() {
        val report = SalahQuality.report(
            summary(
                mapOf(
                    SalahStage.QIYAM to 10_000L,
                    SalahStage.RUKU to 3_000L,
                    SalahStage.SUJOOD_1 to 2_000L,
                    SalahStage.JALSA_BETWEEN to 1_000L,
                )
            )
        )
        assertEquals(100, report.timingScore)
    }

    @Test
    fun timingDocksShortStage() {
        val report = SalahQuality.report(
            summary(
                mapOf(
                    SalahStage.QIYAM to 1_000L,   // short (<3 s)
                    SalahStage.RUKU to 3_000L,
                )
            )
        )
        assertEquals(50, report.timingScore)
        val flags = report.postureFlags[SalahStage.QIYAM] ?: emptyList()
        assertTrue(SalahQualityFlag.TOO_SHORT in flags)
    }

    @Test
    fun unusuallyLongStageIsFlagged() {
        val report = SalahQuality.report(
            summary(mapOf(SalahStage.SUJOOD_1 to 100_000L))
        )
        val flags = report.postureFlags[SalahStage.SUJOOD_1] ?: emptyList()
        assertTrue(SalahQualityFlag.UNUSUALLY_LONG in flags)
    }

    @Test
    fun detectionScoreUsesMeanFrameConfidence() {
        val report = SalahQuality.report(
            summary(mapOf(SalahStage.QIYAM to 10_000L), meanConfidence = 0.73f)
        )
        assertEquals(73, report.detectionScore)
    }

    @Test
    fun detectionScoreIsNullWhenNoConfidenceRecorded() {
        val report = SalahQuality.report(summary(mapOf(SalahStage.QIYAM to 10_000L)))
        assertNull(report.detectionScore)
    }

    @Test
    fun overallScoreAveragesOnlyMeasuredComponents() {
        val report = SalahQuality.report(
            summary(mapOf(SalahStage.QIYAM to 10_000L), meanConfidence = 0.5f)
        )
        // timing=100, completion=100, detection=50 → 83
        assertEquals(83, report.overallScore)
    }
}
