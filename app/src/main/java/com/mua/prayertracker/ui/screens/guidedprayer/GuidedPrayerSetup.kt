package com.mua.prayertracker.ui.screens.guidedprayer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.mua.prayertracker.domain.model.PrayerCategory
import com.mua.prayertracker.domain.model.PrayerType
import com.mua.prayertracker.domain.model.PrayerUnitCatalog
import com.mua.prayertracker.salah.SalahSession

/**
 * Setup card — picks the prayer and portion and builds a
 * [SalahSession.PrayerContext] from [PrayerUnitCatalog].
 *
 * Only groups that the catalog actually knows about are offered, so the
 * resulting unit ids always match ones the repository can toggle.
 */
@Composable
internal fun GuidedPrayerSetup(
    initialPrayer: PrayerType,
    initialCategory: PrayerCategory,
    onStart: (SalahSession.PrayerContext) -> Unit,
    modifier: Modifier = Modifier,
) {
    var prayer by rememberSaveable { mutableStateOf(initialPrayer) }
    val groups = remember(prayer) { PrayerUnitCatalog.groupsFor(prayer) }
    var category by rememberSaveable(prayer) {
        val initial = if (groups.any { it.category == initialCategory }) initialCategory
        else groups.first().category
        mutableStateOf(initial)
    }

    val selectedGroup = groups.firstOrNull { it.category == category }
    val targetRakahs = selectedGroup?.unitIds?.size ?: 0

    Column(
        modifier = modifier
            .padding(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            "Guided prayer",
            color = Color.White,
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            "The camera tracks your postures on this device only. Pick which prayer you're about to start.",
            color = Color.White.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyMedium,
        )

        Spacer(Modifier.height(8.dp))
        Text("Prayer", color = Color.White, style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PrayerType.entries.forEach { type ->
                FilterChip(
                    selected = type == prayer,
                    onClick = { prayer = type },
                    label = { Text(type.displayName) },
                )
            }
        }

        Text("Portion", color = Color.White, style = MaterialTheme.typography.labelLarge)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            groups.forEach { group ->
                FilterChip(
                    selected = category == group.category,
                    onClick = { category = group.category },
                    label = { Text("${group.category.displayName} · ${group.unitIds.size}") },
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            if (selectedGroup == null) {
                "Pick a portion to continue."
            } else {
                "You'll be guided through $targetRakahs rak'ah${if (targetRakahs == 1) "" else "s"}."
            },
            color = Color.White,
            style = MaterialTheme.typography.bodySmall,
        )

        Button(
            onClick = {
                selectedGroup?.let {
                    onStart(
                        SalahSession.PrayerContext(
                            prayerId = prayer.name.lowercase(),
                            category = category.name.lowercase(),
                            targetRakahs = targetRakahs,
                            unitIds = it.unitIds,
                        )
                    )
                }
            },
            enabled = selectedGroup != null,
            modifier = Modifier
                .align(Alignment.End)
                .padding(top = 8.dp),
        ) { Text("Start") }
    }
}
