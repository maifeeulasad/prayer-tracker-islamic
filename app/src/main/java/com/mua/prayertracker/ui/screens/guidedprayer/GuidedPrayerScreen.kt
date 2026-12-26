package com.mua.prayertracker.ui.screens.guidedprayer

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale
import androidx.compose.runtime.collectAsState
import com.mua.prayertracker.camera.CameraSession
import com.mua.prayertracker.camera.CameraXSession
import com.mua.prayertracker.camera.PoseFrameAnalyzer
import com.mua.prayertracker.salah.Posture
import com.mua.prayertracker.salah.SalahEvent
import com.mua.prayertracker.salah.SalahStage
import com.mua.prayertracker.salah.SalahStateMachine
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

/**
 * Milestone 1 of the guided-prayer camera tracker.
 *
 * Shows a full-screen CameraX viewfinder behind a `CAMERA` permission
 * gate. Pose estimation, classification, FSM, and the session summary
 * all arrive in later milestones — see `docs/camera-salah-tracker.md`.
 *
 * The screen owns a [CameraSession] through its composition lifecycle
 * only. Nothing is persisted here yet.
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun GuidedPrayerScreen(
    onClose: () -> Unit,
) {
    val cameraPermission = rememberPermissionState(Manifest.permission.CAMERA)
    var hasRequestedPermission by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!cameraPermission.status.isGranted && !hasRequestedPermission) {
            hasRequestedPermission = true
            cameraPermission.launchPermissionRequest()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (cameraPermission.status.isGranted) {
            CameraPreview(modifier = Modifier.fillMaxSize())
        } else {
            PermissionGate(
                shouldShowRationale = cameraPermission.status.shouldShowRationale,
                onRequestPermission = {
                    hasRequestedPermission = true
                    cameraPermission.launchPermissionRequest()
                },
            )
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Close guided prayer",
                tint = Color.White,
            )
        }

        Text(
            text = "Guided prayer · pose overlay (dev)",
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 24.dp),
        )
    }
}

@Composable
private fun CameraPreview(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    val session: CameraSession = remember { CameraXSession(context) }
    val estimator: PoseEstimator = remember { MoveNetPoseEstimator(context) }
    val classifier: PostureClassifier = remember { RuleBasedPostureClassifier() }
    val gate = remember { StablePostureGate() }
    val rakahFlow = remember { MutableStateFlow(0) }
    val stageFlow = remember { MutableStateFlow(SalahStage.IDLE) }
    val machine = remember {
        SalahStateMachine(targetRakahs = DEV_TARGET_RAKAHS) { event ->
            when (event) {
                is SalahEvent.RakahCompleted -> rakahFlow.value = event.rakahNumber
                is SalahEvent.StageChanged -> stageFlow.value = event.to
                is SalahEvent.SessionCompleted,
                is SalahEvent.SessionStarted -> Unit
            }
        }
    }
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val poseFlow = remember { MutableStateFlow<PoseFrame?>(null) }
    val postureFlow = remember { MutableStateFlow(Posture.UNKNOWN) }
    val pose by poseFlow.collectAsState()
    val posture by postureFlow.collectAsState()
    val rakah by rakahFlow.collectAsState()
    val stage by stageFlow.collectAsState()
    val previewView = remember {
        PreviewView(context).apply {
            // FIT_CENTER aligns the preview's content rect with the overlay's
            // coordinate space — see PoseOverlay.kt.
            scaleType = PreviewView.ScaleType.FIT_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val job = coroutineScope.launch {
            runCatching {
                estimator.warmUp()
                val analyzer = PoseFrameAnalyzer(estimator) { frame ->
                    poseFlow.value = frame
                    val features = PostureFeatureExtractor.extract(frame)
                    val classification = classifier.classify(features)
                    val gated = gate.update(
                        classification.posture,
                        classification.confidence,
                    )
                    postureFlow.value = gated
                    machine.onPosture(gated, frame.timestampMs)
                }
                session.start(
                    lifecycleOwner = lifecycleOwner,
                    previewView = previewView,
                    analyzer = analyzer,
                    analyzerExecutor = analyzerExecutor,
                )
            }.onFailure { Log.e(LOG_TAG, "camera / estimator init failed", it) }
        }
        onDispose {
            job.cancel()
            session.stop()
            estimator.close()
            analyzerExecutor.shutdown()
            poseFlow.value = null
        }
    }

    androidx.compose.foundation.layout.Box(modifier = modifier) {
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
            target = DEV_TARGET_RAKAHS,
            stage = stage,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 16.dp),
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
    androidx.compose.material3.Surface(
        modifier = modifier,
        color = Color(0xCC000000),
        contentColor = Color.White,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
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

/**
 * Hard-coded while we build; a prayer picker lands in M7.
 */
private const val DEV_TARGET_RAKAHS: Int = 2

@Composable
private fun PostureChip(
    posture: Posture,
    modifier: Modifier = Modifier,
) {
    val label = when (posture) {
        Posture.UNKNOWN -> "detecting…"
        Posture.QIYAM -> "Qiyam"
        Posture.RUKU -> "Ruku"
        Posture.SUJOOD -> "Sujood"
        Posture.JALSA -> "Jalsa"
    }
    androidx.compose.material3.Surface(
        modifier = modifier,
        color = Color(0xCC000000),
        contentColor = Color.White,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

private const val LOG_TAG = "GuidedPrayerScreen"

@Composable
private fun PermissionGate(
    shouldShowRationale: Boolean,
    onRequestPermission: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Camera access needed",
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = if (shouldShowRationale) {
                "The guided prayer tracker uses the camera on this device only — " +
                    "frames stay local, nothing is recorded or uploaded."
            } else {
                "Grant camera access to use the guided prayer tracker. " +
                    "All processing happens on this device."
            },
            color = Color.White,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 12.dp, bottom = 24.dp),
        )
        Button(onClick = onRequestPermission) { Text("Allow camera") }
    }
}

/**
 * Cheap pre-check used by the entry point so the FAB can avoid firing the
 * permission dialog on every tap once the user has already granted it.
 */
internal fun hasCameraPermission(context: android.content.Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
