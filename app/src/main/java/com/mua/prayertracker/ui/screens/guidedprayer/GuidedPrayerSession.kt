package com.mua.prayertracker.ui.screens.guidedprayer

import android.util.Log
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mua.prayertracker.camera.CameraSession
import com.mua.prayertracker.camera.CameraXSession
import com.mua.prayertracker.camera.PoseFrameAnalyzer
import com.mua.prayertracker.salah.Posture
import com.mua.prayertracker.salah.SalahSession
import com.mua.prayertracker.salah.SalahStage
import com.mua.prayertracker.salah.StablePostureGate
import com.mua.prayertracker.vision.MoveNetPoseEstimator
import com.mua.prayertracker.vision.PoseEstimator
import com.mua.prayertracker.vision.PoseFrame
import com.mua.prayertracker.vision.PostureClassifier
import com.mua.prayertracker.vision.PostureFeatureExtractor
import com.mua.prayertracker.vision.RuleBasedPostureClassifier
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

private const val TAG = "GuidedPrayerSession"

/**
 * Running phase: camera preview + pose overlay + FSM-driven HUD.
 * Calls [onSessionEnded] exactly once, when the user hits End or the
 * FSM reaches the target rak'ah count.
 */
@Composable
internal fun GuidedPrayerSession(
    prayerContext: SalahSession.PrayerContext,
    onSessionEnded: (SalahSession.Summary) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val cameraSession: CameraSession = remember { CameraXSession(context) }
    val estimator: PoseEstimator = remember { MoveNetPoseEstimator(context) }
    val classifier: PostureClassifier = remember { RuleBasedPostureClassifier() }
    val gate = remember { StablePostureGate() }
    val session = remember(prayerContext) { SalahSession(prayerContext) }

    val poseFlow = remember { MutableStateFlow<PoseFrame?>(null) }
    val postureFlow = remember { MutableStateFlow(Posture.UNKNOWN) }
    val stageFlow = remember { MutableStateFlow(SalahStage.IDLE) }
    val rakahFlow = remember { MutableStateFlow(0) }

    val pose by poseFlow.collectAsState()
    val posture by postureFlow.collectAsState()
    val stage by stageFlow.collectAsState()
    val rakah by rakahFlow.collectAsState()

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        session.start()
        val job = coroutineScope.launch {
            runCatching {
                estimator.warmUp()
                val analyzer = PoseFrameAnalyzer(estimator) { frame ->
                    poseFlow.value = frame
                    val features = PostureFeatureExtractor.extract(frame)
                    val classification = classifier.classify(features)
                    val gated = gate.update(classification.posture, classification.confidence)
                    postureFlow.value = gated
                    session.observeFrameConfidence(classification.confidence)
                    session.onPosture(gated, frame.timestampMs)
                    stageFlow.value = session.stage
                    rakahFlow.value = session.rakahsCompleted
                }
                cameraSession.start(
                    lifecycleOwner = lifecycleOwner,
                    previewView = previewView,
                    analyzer = analyzer,
                    analyzerExecutor = analyzerExecutor,
                )
            }.onFailure { Log.e(TAG, "camera / estimator init failed", it) }
        }
        onDispose {
            job.cancel()
            cameraSession.stop()
            estimator.close()
            analyzerExecutor.shutdown()
            poseFlow.value = null
        }
    }

    // Auto-end when the FSM finishes the target.
    LaunchedEffect(session, stage) {
        if (stage == SalahStage.DONE && !session.isFinished) {
            // The session marks itself finished when DONE fires; gate the
            // callback on just-finished to avoid duplicate deliveries.
        }
        if (session.isFinished) {
            onSessionEnded(session.end())
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize(),
        )
        PoseOverlay(
            pose = pose,
            modifier = Modifier.fillMaxSize(),
        )
        PostureChip(
            posture = posture,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 16.dp, top = 16.dp),
        )
        SessionHud(
            rakah = rakah,
            target = prayerContext.targetRakahs,
            stage = stage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp),
        )
        Button(
            onClick = { onSessionEnded(session.end()) },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp),
        ) { Text("End session") }
    }
}

@Composable
private fun PostureChip(posture: Posture, modifier: Modifier = Modifier) {
    val label = when (posture) {
        Posture.UNKNOWN -> "detecting…"
        Posture.QIYAM -> "Qiyam"
        Posture.RUKU -> "Ruku"
        Posture.SUJOOD -> "Sujood"
        Posture.JALSA -> "Jalsa"
    }
    Surface(
        modifier = modifier,
        color = Color(0xCC000000),
        contentColor = Color.White,
        shape = RoundedCornerShape(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun SessionHud(
    rakah: Int,
    target: Int,
    stage: SalahStage,
    modifier: Modifier = Modifier,
) {
    val stageLabel = when (stage) {
        SalahStage.IDLE -> "Waiting for Qiyam"
        SalahStage.QIYAM -> "Qiyam"
        SalahStage.RUKU -> "Ruku"
        SalahStage.QAUMAH -> "Qaumah"
        SalahStage.SUJOOD_1 -> "Sujood 1"
        SalahStage.JALSA_BETWEEN -> "Jalsa (between)"
        SalahStage.SUJOOD_2 -> "Sujood 2"
        SalahStage.JALSA_FINAL -> "Jalsa (Tashahhud)"
        SalahStage.DONE -> "Session complete"
    }
    Surface(
        modifier = modifier,
        color = Color(0xCC000000),
        contentColor = Color.White,
        shape = RoundedCornerShape(12.dp),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Rak'ah $rakah / $target",
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                text = stageLabel,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
