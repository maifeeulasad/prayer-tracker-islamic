package com.mua.prayertracker.ui.screens.guidedprayer

import android.Manifest
import android.content.pm.PackageManager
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
import kotlinx.coroutines.launch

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
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        val job = coroutineScope.launch {
            runCatching { session.start(lifecycleOwner, previewView) }
        }
        onDispose {
            job.cancel()
            session.stop()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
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
