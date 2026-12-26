package com.mua.prayertracker.camera

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.mua.prayertracker.vision.PoseEstimator
import com.mua.prayertracker.vision.PoseFrame

/**
 * CameraX [ImageAnalysis.Analyzer] that feeds each incoming frame into a
 * [PoseEstimator] and forwards the result to [onPose].
 *
 * The estimator is called on CameraX's own analyzer thread, which is the
 * single thread it binds to, so the implementation does not need to be
 * thread-safe beyond that invariant.
 *
 * If [onPose] throws, the exception is logged and the frame is dropped —
 * one bad callback must not shut the analysis pipeline down.
 */
class PoseFrameAnalyzer(
    private val estimator: PoseEstimator,
    private val onPose: (PoseFrame) -> Unit,
) : ImageAnalysis.Analyzer {

    override fun analyze(image: ImageProxy) {
        try {
            val rotated = image.toRotatedBitmap() ?: return
            val pose = estimator.estimate(rotated, image.imageInfo.timestamp / 1_000_000L)
            runCatching { onPose(pose) }.onFailure {
                Log.e(TAG, "onPose callback threw", it)
            }
        } catch (error: Throwable) {
            Log.e(TAG, "pose inference failed", error)
        } finally {
            image.close()
        }
    }

    private fun ImageProxy.toRotatedBitmap(): Bitmap? {
        val source = toBitmap()
        val degrees = imageInfo.rotationDegrees
        if (degrees == 0) return source
        val matrix = Matrix().apply { postRotate(degrees.toFloat()) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
    }

    private companion object {
        const val TAG = "PoseFrameAnalyzer"
    }
}
