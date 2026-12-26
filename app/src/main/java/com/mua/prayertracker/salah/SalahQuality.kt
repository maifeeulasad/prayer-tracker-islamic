package com.mua.prayertracker.salah

/**
 * Observational quality report over a finished [SalahSession.Summary].
 *
 * Nothing here evaluates religious validity. All sub-scores are capped at
 * 100 and framed as "camera observations" in the UI — see
 * `docs/camera-salah-tracker.md` §15 for the full policy and the copy
 * that must appear above the readout.
 */
import kotlin.math.roundToInt

data class SalahQualityReport(
    /** 0..100, fraction of tracked stages whose duration met the minimum. */
    val timingScore: Int,
    /** 0..100, `rakahsCompleted / targetRakahs`. */
    val completionScore: Int,
    /**
     * 0..100 or `null` when no frame confidence was recorded.
     * Mean per-frame classifier confidence across the session.
     */
    val detectionScore: Int?,
    val postureFlags: Map<SalahStage, List<SalahQualityFlag>>,
) {
    /** Simple arithmetic mean of the sub-scores that were measured. */
    val overallScore: Int
        get() {
            val values = buildList {
                add(timingScore)
                add(completionScore)
                detectionScore?.let(::add)
            }
            return (values.sum().toFloat() / values.size).toInt()
        }
}

enum class SalahQualityFlag { TOO_SHORT, UNUSUALLY_LONG }

object SalahQuality {

    /**
     * Minimum durations per posture (ms) — anything below earns a
     * [SalahQualityFlag.TOO_SHORT]. Taken from docs/camera-salah-tracker.md §15.2.
     */
    private val MIN_DURATIONS_MS: Map<SalahStage, Long> = mapOf(
        SalahStage.QIYAM to 3_000L,
        SalahStage.RUKU to 1_500L,
        SalahStage.QAUMAH to 1_000L,
        SalahStage.SUJOOD_1 to 1_500L,
        SalahStage.SUJOOD_2 to 1_500L,
        SalahStage.JALSA_BETWEEN to 800L,
        SalahStage.JALSA_FINAL to 800L,
    )

    /** Beyond this an [SalahQualityFlag.UNUSUALLY_LONG] note is attached. */
    private const val UNUSUALLY_LONG_MS: Long = 90_000L

    /**
     * Build a report from [summary]. [meanFrameConfidence] defaults to the
     * summary's own [SalahSession.Summary.meanFrameConfidence] so callers
     * usually just pass the summary.
     */
    fun report(
        summary: SalahSession.Summary,
        meanFrameConfidence: Float? = summary.meanFrameConfidence,
    ): SalahQualityReport {
        val flags = buildFlags(summary.stageDurationsMs)

        val tracked = summary.stageDurationsMs.filter { (stage, ms) ->
            stage in MIN_DURATIONS_MS && ms > 0L
        }
        val passed = tracked.count { (stage, ms) ->
            ms >= (MIN_DURATIONS_MS[stage] ?: 0L)
        }
        val timing = if (tracked.isEmpty()) 0 else (100 * passed / tracked.size)
        val completion = if (summary.prayer.targetRakahs == 0) 0
        else (100 * summary.rakahsCompleted / summary.prayer.targetRakahs).coerceIn(0, 100)
        val detection = meanFrameConfidence?.let {
            (it.coerceIn(0f, 1f) * 100f).roundToInt()
        }

        return SalahQualityReport(
            timingScore = timing,
            completionScore = completion,
            detectionScore = detection,
            postureFlags = flags,
        )
    }

    private fun buildFlags(durations: Map<SalahStage, Long>): Map<SalahStage, List<SalahQualityFlag>> {
        if (durations.isEmpty()) return emptyMap()
        val result = linkedMapOf<SalahStage, List<SalahQualityFlag>>()
        for ((stage, ms) in durations) {
            val min = MIN_DURATIONS_MS[stage] ?: continue
            val flags = buildList {
                if (ms in 1 until min) add(SalahQualityFlag.TOO_SHORT)
                if (ms > UNUSUALLY_LONG_MS) add(SalahQualityFlag.UNUSUALLY_LONG)
            }
            if (flags.isNotEmpty()) result[stage] = flags
        }
        return result
    }
}
