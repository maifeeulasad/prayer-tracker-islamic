package com.mua.prayertracker.ui.screens.tracker

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.google.accompanist.permissions.shouldShowRationale
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mua.prayertracker.FeatureFlags
import com.mua.prayertracker.domain.location.ResolvedLocation
import com.mua.prayertracker.domain.location.formatDistance
import com.mua.prayertracker.domain.model.ForbiddenTime
import com.mua.prayertracker.domain.model.ForbiddenTimeType
import com.mua.prayertracker.domain.model.PrayerStatusSnapshot
import com.mua.prayertracker.ui.components.ForbiddenTimeCard
import com.mua.prayertracker.ui.components.PrayerCard
import com.mua.prayertracker.ui.components.PrayerClockRing
import com.mua.prayertracker.ui.components.SectionHeader
import com.mua.prayertracker.ui.screens.guidedprayer.GuidedPrayerScreen
import com.mua.prayertracker.ui.theme.GoldenAccent
import com.mua.prayertracker.ui.theme.IslamicGreen
import com.mua.prayertracker.ui.viewmodel.PrayerTrackerViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Main prayer tracker screen showing today's prayers.
 * Displays all five daily prayers with their respective units.
 */
@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun TrackerScreen(
    viewModel: PrayerTrackerViewModel = viewModel()
) {
    val prayers by viewModel.prayers.collectAsState()
    val completedUnits by viewModel.todayCompletedUnits.collectAsState()
    val prayerStatus by viewModel.prayerStatus.collectAsState()
    val prayerRanges by viewModel.prayerRanges.collectAsState()
    val forbiddenTimes by viewModel.forbiddenTimes.collectAsState()
    val resolvedLocation by viewModel.resolvedLocation.collectAsState()
    val manualDistanceMeters by viewModel.manualDistanceMeters.collectAsState()

    val locationPermissionsState = rememberMultiplePermissionsState(
        permissions = listOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION
        )
    )
    var hasRequestedPermission by rememberSaveable { mutableStateOf(false) }

    val hasLocationPermission = locationPermissionsState.permissions.any { permissionState ->
        permissionState.status.isGranted
    }
    val shouldShowRationale = locationPermissionsState.permissions.any { permissionState ->
        permissionState.status.shouldShowRationale
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            viewModel.loadPrayerTimesFromLocation()
        } else if (!hasRequestedPermission) {
            hasRequestedPermission = true
            locationPermissionsState.launchMultiplePermissionRequest()
        }
    }

    val dateFormat = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault())
    var guidedPrayerOpen by rememberSaveable { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (!hasLocationPermission) {
            LocationPermissionCard(
                shouldShowRationale = shouldShowRationale,
                onRequestPermission = {
                    hasRequestedPermission = true
                    locationPermissionsState.launchMultiplePermissionRequest()
                }
            )
        }

        // Header with date
        TrackerHeader(
            date = dateFormat.format(Date()),
            status = prayerStatus,
            location = resolvedLocation,
            distanceFromDeviceMeters = manualDistanceMeters
        )

        // Prayer list
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Circular 24-hour schedule glimpse, on top of the list
            if (prayerRanges.isNotEmpty()) {
                item {
                    PrayerClockRing(
                        ranges = prayerRanges,
                        status = prayerStatus,
                        forbiddenTimes = forbiddenTimes,
                    )
                }
            }

            // Daily Prayer Times Section
            item {
                SectionHeader(
                    title = "Daily Prayer Times",
                    subtitle = "Each prayer has a valid time window"
                )
            }

            items(prayers) { prayer ->
                val prayerRange = prayerRanges[prayer.type]
                val prayerTimeDisplay = prayerRange?.let {
                    "${it.startTimeFormatted} ~ ${it.endTimeFormatted}"
                } ?: prayer.time

                PrayerCard(
                    prayerType = prayer.type,
                    prayerTime = prayerTimeDisplay,
                    completedUnits = completedUnits,
                    onGroupToggle = { unitIds ->
                        viewModel.togglePrayerUnits(unitIds)
                    }
                )
            }

            // Forbidden Times Section
            item {
                Spacer(modifier = Modifier.height(16.dp))
                SectionHeader(
                    title = "Forbidden Times (Makruh)",
                    subtitle = "Prayer not allowed during these periods"
                )
            }

            val forbiddenTimesToDisplay = if (forbiddenTimes.isNotEmpty()) {
                forbiddenTimes
            } else {
                listOf(
                    ForbiddenTime(
                        type = ForbiddenTimeType.SUNRISE,
                        startTimeFormatted = "--:--",
                        endTimeFormatted = "--:--",
                        startTimeHours = 0.0,
                        endTimeHours = 0.0,
                        durationMinutes = 0,
                        description = "Forbidden during sunrise",
                        isCurrentlyActive = false
                    ),
                    ForbiddenTime(
                        type = ForbiddenTimeType.ZENITH,
                        startTimeFormatted = "--:--",
                        endTimeFormatted = "--:--",
                        startTimeHours = 0.0,
                        endTimeHours = 0.0,
                        durationMinutes = 0,
                        description = "Brief prohibition at solar noon",
                        isCurrentlyActive = false
                    ),
                    ForbiddenTime(
                        type = ForbiddenTimeType.SUNSET,
                        startTimeFormatted = "--:--",
                        endTimeFormatted = "--:--",
                        startTimeHours = 0.0,
                        endTimeHours = 0.0,
                        durationMinutes = 0,
                        description = "Forbidden during sunset",
                        isCurrentlyActive = false
                    )
                )
            }

            items(forbiddenTimesToDisplay) { forbiddenTime ->
                ForbiddenTimeCard(forbiddenTime = forbiddenTime)
            }

            // Bottom spacing
            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }

        if (FeatureFlags.GUIDED_PRAYER_CAMERA && !guidedPrayerOpen) {
            ExtendedFloatingActionButton(
                onClick = { guidedPrayerOpen = true },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = null,
                    )
                },
                text = { Text("Guided prayer") },
                containerColor = IslamicGreen,
                contentColor = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp),
            )
        }

        if (guidedPrayerOpen) {
            GuidedPrayerScreen(
                onClose = { guidedPrayerOpen = false },
                onMarkUnits = { unitIds -> viewModel.togglePrayerUnits(unitIds) },
            )
        }
    }
}

@Composable
private fun LocationPermissionCard(
    shouldShowRationale: Boolean,
    onRequestPermission: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Enable location for accurate prayer times",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = if (shouldShowRationale) {
                    "Allow location so the app can calculate prayer times for your area."
                } else {
                    "Prayer times are currently preview values until location access is allowed."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(onClick = onRequestPermission) {
                Text("Grant location permission")
            }
        }
    }
}

/**
 * Header section of the tracker screen.
 * Shows the effective location (device or manually set) and, when the
 * location was set manually, the distance from the current device position.
 */
@Composable
private fun TrackerHeader(
    date: String,
    status: PrayerStatusSnapshot,
    location: ResolvedLocation?,
    distanceFromDeviceMeters: Double?
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = IslamicGreen
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(
            modifier = Modifier.padding(20.dp)
        ) {
            Text(
                text = date,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
            )

            Spacer(modifier = Modifier.height(8.dp))

            val current = status.current
            val next = status.next
            when {
                current != null && next != null -> {
                    Text(
                        text = "Now: ${current.displayName} · ${status.currentEndsIn ?: ""} left",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "Next: ${next.displayName} in ${status.nextStartsIn ?: ""}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                    )
                }
                current != null -> {
                    Text(
                        text = "Now: ${current.displayName} · ${status.currentEndsIn ?: ""} left",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                next != null -> {
                    Text(
                        text = "Next: ${next.displayName} in ${status.nextStartsIn ?: ""}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
                else -> {
                    Text(
                        text = "All prayers completed for today!",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (location != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "Location",
                        tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${location.point.formatted()} · ${if (location.isManual) "Manual" else "Device"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                    )
                }

                val distanceText = formatDistance(distanceFromDeviceMeters)
                if (location.isManual && distanceText != null) {
                    Text(
                        text = "$distanceText from device location",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)
                    )
                }
            } else {
                Text(
                    text = "Location unavailable",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Decorative golden accent
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.3f)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(GoldenAccent)
            )
        }
    }
}
