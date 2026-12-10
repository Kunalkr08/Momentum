package com.momentum.app.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumBackHeader
import com.momentum.app.core.designsystem.components.MomentumSurface
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun WeeklyReviewScreen(onBack: () -> Unit, viewModel: WeeklyReviewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val percentage = (state.summary.completionRate * 100).roundToInt()
    val previousPercentage = (state.previousWeek.completionRate * 100).roundToInt()
    val delta = percentage - previousPercentage
    val hasPreviousWeek = state.previousWeek.planned > 0
    val onTrack = state.habits
        .filter { it.summary.planned > 0 && it.summary.completed == it.summary.planned }
        .sortedByDescending { it.summary.completed }
    val needsAttention = state.habits
        .filter { it.summary.missed > 0 }
        .sortedByDescending { it.summary.missed }
        .take(3)
    val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())
    LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MomentumBackHeader("", "Weekly review", onBack)
                Text(
                    "${state.weekStart.format(dateFormat)} – ${state.weekEnd.format(dateFormat)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("This week so far", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                        if (hasPreviousWeek) {
                            val label = when {
                                delta > 0 -> "↑ $delta pts vs last week"
                                delta < 0 -> "↓ ${-delta} pts vs last week"
                                else -> "Same as last week"
                            }
                            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface) {
                                Text(label, modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                    Text("$percentage%", style = MaterialTheme.typography.headlineLarge)
                    Text("Completion across scheduled habits", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                        ReviewMetric("${state.summary.completed} / ${state.summary.planned}", "Check-ins done")
                        ReviewMetric("${state.summary.missed}", "Missed")
                        ReviewMetric("${state.summary.skipped}", "Skipped")
                    }
                }
            }
        }
        item { Text("On track", style = MaterialTheme.typography.titleLarge) }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (onTrack.isEmpty()) {
                        Text(
                            "Complete a scheduled habit and it will show up here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        onTrack.forEach { review ->
                            AchievementRow(
                                review.habit.name,
                                "${review.summary.completed} of ${review.summary.planned} scheduled ${if (review.summary.planned == 1) "day" else "days"} done",
                            )
                        }
                    }
                }
            }
        }
        item { Text("Room to improve", style = MaterialTheme.typography.titleLarge) }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (needsAttention.isEmpty()) {
                        Text(
                            "Nothing missed so far this week.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        needsAttention.forEach { review ->
                            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                                Surface(modifier = Modifier.size(28.dp), shape = RoundedCornerShape(9.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                                    Icon(Icons.Outlined.PriorityHigh, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(6.dp))
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(review.habit.name, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Missed ${review.summary.missed} of ${review.summary.planned} scheduled ${if (review.summary.planned == 1) "day" else "days"}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary, onClick = onBack) {
                Text("Done", modifier = Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}

@Composable
private fun ReviewMetric(value: String, label: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun AchievementRow(title: String, subtitle: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(modifier = Modifier.size(28.dp), shape = RoundedCornerShape(9.dp), color = MaterialTheme.colorScheme.primaryContainer) { Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(6.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(title, style = MaterialTheme.typography.bodyMedium); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
