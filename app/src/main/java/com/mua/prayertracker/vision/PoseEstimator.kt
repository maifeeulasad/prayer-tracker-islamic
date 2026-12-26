package com.mua.prayertracker.vision

import android.graphics.Bitmap

/**
 * Inference wrapper around a pose-estimation model.
 *
 * Implementations are **not** thread-safe — bind one instance to the
 * single analyzer thread that drives it.
 */
interface PoseEstimator : AutoCloseable {

    /**
     * Prepare the model — load weights, resolve the runtime, allocate
     * tensors. Safe to call more than once; later calls are no-ops.
     *
     * Not called from the analyzer thread, so it may block on IO.
     */
    suspend fun warmUp()

    /**
     * Run the model on one RGB [bitmap]. The bitmap is treated as the
     * rotated, display-correct view of the frame; its own width/height
     * become the output's `sourceWidth` / `sourceHeight`.
     *
     * @throws IllegalStateException if [warmUp] has not completed.
     */
    fun estimate(bitmap: Bitmap, timestampMs: Long): PoseFrame

    override fun close()
}
