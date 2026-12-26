package com.mua.prayertracker.ui.screens.guidedprayer

import android.Manifest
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale
import com.mua.prayertracker.domain.model.PrayerCategory
import com.mua.prayertracker.domain.model.PrayerType
import com.mua.prayertracker.salah.SalahSession

/**
 * Three-phase flow for the camera-based prayer tracker.
 *
 *  1. SETUP   — pick prayer + portion, request camera permission.
 *  2. RUNNING — viewfinder + pose overlay + FSM counters.
 *  3. SUMMARY — durations, flagged postures, "mark units completed" CTA.
 *
 * Nothing persists until the user explicitly taps "Mark completed" in the
 * summary sheet, which calls [onMarkUnits] with the catalog unit ids for
 * the chosen prayer + portion.
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun GuidedPrayerScreen(
    onClose: () -> Unit,
    onMarkUnits: (List<String>) -> Unit,
    initialPrayer: PrayerType = PrayerType.FAJR,
) {
    val cameraPermission = rememberPermissionState(Manifest.permission.CAMERA)
    var hasRequestedPermission by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!cameraPermission.status.isGranted && !hasRequestedPermission) {
            hasRequestedPermission = true
            cameraPermission.launchPermissionRequest()
        }
    }

    var phase by rememberSaveable { mutableStateOf(Phase.SETUP) }
    var context by remember { mutableStateOf<SalahSession.PrayerContext?>(null) }
    var summary by remember { mutableStateOf<SalahSession.Summary?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        if (!cameraPermission.status.isGranted) {
            CameraPermissionGate(
                shouldShowRationale = cameraPermission.status.shouldShowRationale,
                onRequestPermission = {
                    hasRequestedPermission = true
                    cameraPermission.launchPermissionRequest()
                },
            )
        } else {
            when (phase) {
                Phase.SETUP -> GuidedPrayerSetup(
                    initialPrayer = initialPrayer,
                    initialCategory = PrayerCategory.FARD,
                    modifier = Modifier.fillMaxSize(),
                    onStart = { picked ->
                        context = picked
                        phase = Phase.RUNNING
                    },
                )

                Phase.RUNNING -> context?.let { ctx ->
                    GuidedPrayerSession(
                        prayerContext = ctx,
                        modifier = Modifier.fillMaxSize(),
                        onSessionEnded = { ended ->
                            summary = ended
                            phase = Phase.SUMMARY
                        },
                    )
                }

                Phase.SUMMARY -> summary?.let { s ->
                    GuidedPrayerSummary(
                        summary = s,
                        modifier = Modifier.fillMaxSize(),
                        onDiscardAndClose = onClose,
                        onMarkUnitsAndClose = {
                            onMarkUnits(s.prayer.unitIds)
                            onClose()
                        },
                    )
                }
            }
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
    }
}

internal enum class Phase { SETUP, RUNNING, SUMMARY }

@Composable
internal fun CameraPermissionGate(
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
