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
import com.mua.prayertracker.camera.CameraSession
import com.mua.prayertracker.camera.CameraXSession
import com.mua.prayertracker.camera.PoseFrameAnalyzer
import com.mua.prayertracker.vision.MoveNetPoseEstimator
import com.mua.prayertracker.vision.PoseEstimator
import com.mua.prayertracker.vision.PoseFrame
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
            text = "Guided prayer · viewfinder (milestone 1)",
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
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val job = coroutineScope.launch {
            runCatching {
                estimator.warmUp()
                val analyzer = PoseFrameAnalyzer(estimator, ::logPose)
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
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
    )
}

/**
 * Milestone 2 only logs pose output to logcat so a developer can see the
 * pipeline running. The overlay lands in M3, the classifier in M4.
 */
private var lastLoggedAt: Long = 0L
private const val LOG_INTERVAL_MS = 500L
private const val LOG_TAG = "GuidedPrayerScreen"
private fun logPose(pose: PoseFrame) {
    val now = System.currentTimeMillis()
    if (now - lastLoggedAt < LOG_INTERVAL_MS) return
    lastLoggedAt = now
    Log.i(
        LOG_TAG,
        "pose ts=${pose.timestampMs} mean=%.2f tracked=%d src=%dx%d".format(
            pose.meanScore,
            pose.tracked(),
            pose.sourceWidth,
            pose.sourceHeight,
        ),
    )
}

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
