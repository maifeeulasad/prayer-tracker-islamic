package com.mua.prayertracker.salah

/**
 * One instance of a tracked prayer. Wraps the [SalahStateMachine] and
 * records per-stage durations and the raw event stream.
 *
 * A session is single-use — after [end], create a new instance.
 */
class SalahSession(
    val prayer: PrayerContext,
    private val now: () -> Long = { System.currentTimeMillis() },
) {

    /** Who this session is for and how many rak'ahs to count toward. */
    data class PrayerContext(
        val prayerId: String,
        val category: String,
        val targetRakahs: Int,
        val unitIds: List<String>,
    )

    private val _events = mutableListOf<SalahEvent>()
    private val _stageDurationsMs = linkedMapOf<SalahStage, Long>()
    private var currentStage: SalahStage = SalahStage.IDLE
    private var currentStageEnteredAt: Long = 0L
    private var started: Boolean = false
    private var finished: Boolean = false

    private val machine = SalahStateMachine(prayer.targetRakahs) { event ->
        _events.add(event)
        when (event) {
            is SalahEvent.SessionStarted -> {
                currentStage = SalahStage.IDLE
                currentStageEnteredAt = event.atMs
            }
            is SalahEvent.StageChanged -> {
                val held = event.atMs - currentStageEnteredAt
                if (held > 0) {
                    _stageDurationsMs.merge(event.from, held) { a, b -> a + b }
                }
                currentStage = event.to
                currentStageEnteredAt = event.atMs
            }
            is SalahEvent.SessionCompleted -> finished = true
            is SalahEvent.RakahCompleted -> Unit
        }
    }

    private var confidenceSum: Double = 0.0
    private var confidenceSamples: Int = 0

    val rakahsCompleted: Int get() = machine.rakahsCompleted
    val stage: SalahStage get() = machine.stage
    val events: List<SalahEvent> get() = _events.toList()
    val isFinished: Boolean get() = finished

    /**
     * Running mean of per-frame classifier confidence seen between
     * [start] and [end]. Returns `null` if no confidence was recorded.
     */
    val meanFrameConfidence: Float?
        get() = if (confidenceSamples == 0) null
        else (confidenceSum / confidenceSamples).toFloat()

    /** Begin accepting postures. Idempotent. */
    fun start() {
        if (started) return
        started = true
    }

    /** Feed the current (post-gate) posture. No-op before [start]. */
    fun onPosture(posture: Posture, atMs: Long = now()) {
        if (!started || finished) return
        machine.onPosture(posture, atMs)
    }

    /**
     * Record the per-frame classifier confidence. Independent of posture
     * so a frame below the gate's threshold still counts toward the
     * mean. No-op outside the started-but-not-finished window.
     */
    fun observeFrameConfidence(confidence: Float) {
        if (!started || finished) return
        if (confidence.isNaN()) return
        confidenceSum += confidence.coerceIn(0f, 1f)
        confidenceSamples++
    }

    /**
     * End the session, close out the current stage's duration, and return
     * a [Summary].
     */
    fun end(atMs: Long = now()): Summary {
        if (started && !finished) {
            val held = atMs - currentStageEnteredAt
            if (held > 0) {
                _stageDurationsMs.merge(currentStage, held) { a, b -> a + b }
            }
            finished = true
        }
        return Summary(
            prayer = prayer,
            rakahsCompleted = rakahsCompleted,
            stageDurationsMs = _stageDurationsMs.toMap(),
            events = _events.toList(),
            endedAt = atMs,
            meanFrameConfidence = meanFrameConfidence,
        )
    }

    data class Summary(
        val prayer: PrayerContext,
        val rakahsCompleted: Int,
        val stageDurationsMs: Map<SalahStage, Long>,
        val events: List<SalahEvent>,
        val endedAt: Long,
        val meanFrameConfidence: Float? = null,
    ) {
        val reachedTarget: Boolean get() = rakahsCompleted >= prayer.targetRakahs
    }
}
