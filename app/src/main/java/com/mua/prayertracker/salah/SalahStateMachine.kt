package com.mua.prayertracker.salah

/**
 * One state in a rak'ah.
 *
 * `QAUMAH` ("standing after Ruku") and the two Sujoods are deliberately
 * kept separate from `QIYAM` and the raw `SUJOOD` posture: the state
 * machine cares about **which** standing or prostration this is, the
 * single-frame classifier can't see the difference.
 */
enum class SalahStage {
    /** No Qiyam has been detected yet. */
    IDLE,

    /** Opening Qiyam / Qiyam after a completed rak'ah. */
    QIYAM,
    RUKU,

    /** Standing up after Ruku. */
    QAUMAH,

    SUJOOD_1,

    /** Short sitting between the two Sujoods of a rak'ah. */
    JALSA_BETWEEN,

    SUJOOD_2,

    /** Sitting after the second Sujood (Tashahhud / Jalsa before standing). */
    JALSA_FINAL,

    /** Target rak'ah count reached. */
    DONE,
}

/** Events the state machine emits as the prayer progresses. */
sealed class SalahEvent {
    abstract val atMs: Long

    data class SessionStarted(
        val targetRakahs: Int,
        override val atMs: Long,
    ) : SalahEvent()

    data class StageChanged(
        val from: SalahStage,
        val to: SalahStage,
        override val atMs: Long,
    ) : SalahEvent()

    data class RakahCompleted(
        val rakahNumber: Int,
        override val atMs: Long,
    ) : SalahEvent()

    data class SessionCompleted(
        val rakahsCompleted: Int,
        val targetRakahs: Int,
        override val atMs: Long,
    ) : SalahEvent()
}

/**
 * Pure-logic state machine for a single Salah session.
 *
 * Feed [onPosture] from the [StablePostureGate]. The machine decides what
 * each posture means based on the current [stage] (e.g. SUJOOD after
 * QAUMAH is the first Sujood, SUJOOD after JALSA_BETWEEN is the second).
 *
 * Not thread-safe — single-threaded use from the analyzer thread.
 *
 * `UNKNOWN` postures are ignored: the stage sticks through brief loss of
 * vision, and the gate itself already decided what "lost" means.
 */
class SalahStateMachine(
    private val targetRakahs: Int,
    private val onEvent: (SalahEvent) -> Unit = {},
) {

    init {
        require(targetRakahs in 1..10) {
            "targetRakahs must be in 1..10 (was $targetRakahs)"
        }
    }

    var stage: SalahStage = SalahStage.IDLE
        private set

    var rakahsCompleted: Int = 0
        private set

    private var started: Boolean = false

    fun onPosture(posture: Posture, atMs: Long) {
        if (!started) {
            started = true
            emit(SalahEvent.SessionStarted(targetRakahs, atMs))
        }
        if (posture == Posture.UNKNOWN || stage == SalahStage.DONE) return

        val next = transition(stage, posture) ?: return
        if (next == stage) return

        val previous = stage
        stage = next
        emit(SalahEvent.StageChanged(previous, next, atMs))

        if (previous == SalahStage.JALSA_BETWEEN && next == SalahStage.SUJOOD_2) {
            rakahsCompleted++
            emit(SalahEvent.RakahCompleted(rakahsCompleted, atMs))
            if (rakahsCompleted >= targetRakahs) {
                val wasFinished = stage
                stage = SalahStage.DONE
                emit(SalahEvent.StageChanged(wasFinished, SalahStage.DONE, atMs))
                emit(
                    SalahEvent.SessionCompleted(
                        rakahsCompleted = rakahsCompleted,
                        targetRakahs = targetRakahs,
                        atMs = atMs,
                    )
                )
            }
        }
    }

    private fun transition(current: SalahStage, posture: Posture): SalahStage? =
        when (current) {
            SalahStage.IDLE -> if (posture == Posture.QIYAM) SalahStage.QIYAM else null
            SalahStage.QIYAM -> if (posture == Posture.RUKU) SalahStage.RUKU else null
            SalahStage.RUKU -> if (posture == Posture.QIYAM) SalahStage.QAUMAH else null
            SalahStage.QAUMAH -> if (posture == Posture.SUJOOD) SalahStage.SUJOOD_1 else null
            SalahStage.SUJOOD_1 ->
                if (posture == Posture.JALSA) SalahStage.JALSA_BETWEEN else null
            SalahStage.JALSA_BETWEEN ->
                if (posture == Posture.SUJOOD) SalahStage.SUJOOD_2 else null
            SalahStage.SUJOOD_2 -> when (posture) {
                Posture.QIYAM -> SalahStage.QIYAM
                Posture.JALSA -> SalahStage.JALSA_FINAL
                else -> null
            }
            SalahStage.JALSA_FINAL ->
                if (posture == Posture.QIYAM) SalahStage.QIYAM else null
            SalahStage.DONE -> null
        }

    private fun emit(event: SalahEvent) = onEvent(event)
}
