package com.mua.prayertracker.camera

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.lifecycle.LifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Camera lifecycle wrapper.
 *
 * Interface-first so tests can supply a fake without CameraX on the
 * classpath, and so the pose pipeline (milestones ≥ 2) can push its own
 * [androidx.camera.core.ImageAnalysis.Analyzer] in without touching the
 * viewfinder UI.
 */
interface CameraSession {

    /**
     * Bind a [Preview] use case to [previewView] for the given
     * [lifecycleOwner]; attach [analyzer] to an [ImageAnalysis] use case
     * when non-null. Later calls replace the previous binding.
     */
    suspend fun start(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int = CameraSelector.LENS_FACING_BACK,
        analyzer: ImageAnalysis.Analyzer? = null,
        analyzerExecutor: Executor? = null,
    )

    /** Release all currently bound use cases. Safe to call multiple times. */
    fun stop()
}

/**
 * [CameraSession] backed by [ProcessCameraProvider]. One instance per
 * screen — holds no cross-screen state.
 */
class CameraXSession(context: Context) : CameraSession {

    private val appContext = context.applicationContext
    private val providerFuture: ListenableFuture<ProcessCameraProvider> =
        ProcessCameraProvider.getInstance(appContext)
    private var provider: ProcessCameraProvider? = null

    override suspend fun start(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        lensFacing: Int,
        analyzer: ImageAnalysis.Analyzer?,
        analyzerExecutor: Executor?,
    ) {
        val cameraProvider = awaitProvider()

        val preview = Preview.Builder().build().also {
            it.surfaceProvider = previewView.surfaceProvider
        }

        val selector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        cameraProvider.unbindAll()

        val useCases = buildList {
            add(preview)
            if (analyzer != null && analyzerExecutor != null) {
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { it.setAnalyzer(analyzerExecutor, analyzer) }
                add(analysis)
            }
        }

        cameraProvider.bindToLifecycle(
            lifecycleOwner,
            selector,
            *useCases.toTypedArray(),
        )
    }

    override fun stop() {
        provider?.unbindAll()
    }

    private suspend fun awaitProvider(): ProcessCameraProvider {
        provider?.let { return it }
        return suspendCancellableCoroutine { continuation ->
            providerFuture.addListener(
                {
                    try {
                        val resolved = providerFuture.get()
                        provider = resolved
                        continuation.resume(resolved)
                    } catch (error: Throwable) {
                        continuation.resumeWithException(error)
                    }
                },
                androidx.core.content.ContextCompat.getMainExecutor(appContext),
            )
        }
    }
}
