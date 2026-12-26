package com.mua.prayertracker.vision

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import com.google.android.gms.tflite.client.TfLiteInitializationOptions
import com.google.android.gms.tflite.java.TfLite
import kotlinx.coroutines.tasks.await
import org.tensorflow.lite.InterpreterApi
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel

/**
 * MoveNet SinglePose Lightning INT8 running through Play Services TFLite.
 *
 * Input tensor:  `[1, 192, 192, 3]` uint8, raw RGB.
 * Output tensor: `[1, 1, 17, 3]` float32 — `(y, x, score)` normalized to the
 * 192 × 192 input. The decoder reverses the letterbox padding and returns
 * coordinates normalized to the source bitmap.
 *
 * Reference: https://www.tensorflow.org/hub/tutorials/movenet
 */
class MoveNetPoseEstimator(
    context: Context,
    private val assetName: String = DEFAULT_ASSET,
    private val inputSize: Int = 192,
) : PoseEstimator {

    private val appContext = context.applicationContext
    private var interpreter: InterpreterApi? = null

    private val inputBuffer: ByteBuffer by lazy {
        ByteBuffer.allocateDirect(1 * inputSize * inputSize * 3)
            .order(ByteOrder.nativeOrder())
    }
    private val outputBuffer: Array<Array<Array<FloatArray>>> =
        Array(1) {
            Array(1) {
                Array(MOVENET_KEYPOINT_COUNT) {
                    FloatArray(MOVENET_FIELDS_PER_KEYPOINT)
                }
            }
        }

    // Reusable scratch bitmap for letterbox output — avoids per-frame alloc.
    private val scratchBitmap: Bitmap by lazy {
        Bitmap.createBitmap(inputSize, inputSize, Bitmap.Config.ARGB_8888)
    }
    private val scratchCanvas: Canvas by lazy { Canvas(scratchBitmap) }
    private val scratchPixels: IntArray by lazy { IntArray(inputSize * inputSize) }

    override suspend fun warmUp() {
        if (interpreter != null) return
        TfLite.initialize(
            appContext,
            TfLiteInitializationOptions.builder().build(),
        ).await()

        val model = loadModelFile()
        val options = InterpreterApi.Options()
            .setRuntime(InterpreterApi.Options.TfLiteRuntime.FROM_SYSTEM_ONLY)
        interpreter = InterpreterApi.create(model, options)
    }

    override fun estimate(bitmap: Bitmap, timestampMs: Long): PoseFrame {
        val interp = interpreter
            ?: throw IllegalStateException("MoveNetPoseEstimator.warmUp() has not completed")

        val letterbox = letterboxInto(bitmap, scratchBitmap, scratchCanvas)
        fillInput(scratchBitmap, inputBuffer, scratchPixels)
        inputBuffer.rewind()

        interp.run(inputBuffer, outputBuffer)

        return decodeMoveNetOutput(
            raw = outputBuffer[0][0],
            inputSize = inputSize,
            letterbox = letterbox,
            sourceWidth = bitmap.width,
            sourceHeight = bitmap.height,
            timestampMs = timestampMs,
        )
    }

    override fun close() {
        interpreter?.close()
        interpreter = null
    }

    private fun loadModelFile(): MappedByteBuffer {
        appContext.assets.openFd(assetName).use { fd ->
            FileInputStream(fd.fileDescriptor).use { stream ->
                return stream.channel.map(
                    FileChannel.MapMode.READ_ONLY,
                    fd.startOffset,
                    fd.declaredLength,
                )
            }
        }
    }

    /**
     * Draws [bitmap] into [target] centered, scaled to fit, with gray
     * padding on the longer-axis bars. Returns the [LetterboxBox] mapping
     * back to source coordinates.
     */
    private fun letterboxInto(bitmap: Bitmap, target: Bitmap, canvas: Canvas): LetterboxBox {
        val srcW = bitmap.width
        val srcH = bitmap.height
        val scale = minOf(inputSize / srcW.toFloat(), inputSize / srcH.toFloat())
        val scaledW = (srcW * scale).toInt()
        val scaledH = (srcH * scale).toInt()
        val padX = (inputSize - scaledW) / 2
        val padY = (inputSize - scaledH) / 2

        canvas.drawColor(LETTERBOX_FILL)
        val dest = Rect(padX, padY, padX + scaledW, padY + scaledH)
        canvas.drawBitmap(bitmap, null, dest, null)

        return LetterboxBox(
            padX = padX,
            padY = padY,
            scaledWidth = scaledW,
            scaledHeight = scaledH,
        )
    }

    private fun fillInput(bitmap: Bitmap, buffer: ByteBuffer, pixels: IntArray) {
        bitmap.getPixels(pixels, 0, inputSize, 0, 0, inputSize, inputSize)
        buffer.rewind()
        for (pixel in pixels) {
            buffer.put(((pixel shr 16) and 0xFF).toByte()) // R
            buffer.put(((pixel shr 8) and 0xFF).toByte())  // G
            buffer.put((pixel and 0xFF).toByte())           // B
        }
    }

    companion object {
        const val DEFAULT_ASSET: String = "movenet_singlepose_lightning_int8.tflite"
        private const val LETTERBOX_FILL = Color.DKGRAY
    }
}
