package com.mua.prayertracker.ui.screens.guidedprayer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mua.prayertracker.salah.SalahSession
import com.mua.prayertracker.salah.SalahStage

/**
 * Observational summary of what the camera saw during the session.
 *
 * The disclaimer at the top is mandatory — the quality readout the user
 * sees must not be mistaken for a religious verdict. The §15 scoring
 * from docs/camera-salah-tracker.md arrives in M8.
 */
@Composable
internal fun GuidedPrayerSummary(
    summary: SalahSession.Summary,
    onDiscardAndClose: () -> Unit,
    onMarkUnitsAndClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .padding(horizontal = 20.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text(
                text = "Session summary",
                color = Color.White,
                style = MaterialTheme.typography.headlineSmall,
            )
            Spacer(Modifier.height(8.dp))
            DisclaimerCard()
        }

        item {
            HeaderRow(
                reached = summary.reachedTarget,
                rakahs = summary.rakahsCompleted,
                target = summary.prayer.targetRakahs,
            )
        }

        val rows = postureRows(summary.stageDurationsMs)
        if (rows.isNotEmpty()) {
            item {
                Text(
                    "Camera observations",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(rows) { row -> PostureRow(row) }
        }

        item {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onDiscardAndClose,
                    modifier = Modifier.weight(1f),
                ) { Text("Discard") }
                Button(
                    onClick = onMarkUnitsAndClose,
                    modifier = Modifier.weight(1f),
                    enabled = summary.reachedTarget,
                ) {
                    Text(
                        if (summary.reachedTarget) "Mark completed"
                        else "Not yet reached"
                    )
                }
            }
        }
    }
}

@Composable
private fun DisclaimerCard() {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1C1C1C),
        contentColor = Color.White,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = "This is what the camera observed. It does not say whether your " +
                "prayer was religiously accepted — that is between you and Allah.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun HeaderRow(reached: Boolean, rakahs: Int, target: Int) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF263238),
        contentColor = Color.White,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (reached) "Target reached" else "Session ended early",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "$rakahs of $target rak'ah${if (target == 1) "" else "s"} tracked",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun PostureRow(row: PostureSummaryRow) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF1A1A1A),
        contentColor = Color.White,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(row.label, style = MaterialTheme.typography.bodyLarge)
            Text(row.durationText, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

internal data class PostureSummaryRow(val label: String, val durationText: String)

internal fun postureRows(durationsMs: Map<SalahStage, Long>): List<PostureSummaryRow> =
    SalahStage.entries
        .filter { it != SalahStage.IDLE && it != SalahStage.DONE }
        .mapNotNull { stage ->
            val ms = durationsMs[stage] ?: return@mapNotNull null
            if (ms <= 0L) null
            else PostureSummaryRow(
                label = stageLabel(stage),
                durationText = formatDuration(ms),
            )
        }

private fun stageLabel(stage: SalahStage): String = when (stage) {
    SalahStage.IDLE -> "Idle"
    SalahStage.QIYAM -> "Qiyam"
    SalahStage.RUKU -> "Ruku"
    SalahStage.QAUMAH -> "Qaumah (standing after Ruku)"
    SalahStage.SUJOOD_1 -> "Sujood 1"
    SalahStage.JALSA_BETWEEN -> "Jalsa (between Sujoods)"
    SalahStage.SUJOOD_2 -> "Sujood 2"
    SalahStage.JALSA_FINAL -> "Jalsa (Tashahhud)"
    SalahStage.DONE -> "Done"
}

internal fun formatDuration(ms: Long): String {
    if (ms < 1000L) return "${ms} ms"
    val totalSeconds = ms / 1000L
    if (totalSeconds < 60L) return "${totalSeconds} s"
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
