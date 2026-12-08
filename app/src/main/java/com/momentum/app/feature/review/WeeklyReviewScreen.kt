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

@Composable
fun WeeklyReviewScreen(onBack: () -> Unit, viewModel: WeeklyReviewViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val percentage = (state.summary.completionRate * 100).toInt()
    val strongest = state.habits.maxByOrNull { it.summary.completionRate }
    val weakest = state.habits.minByOrNull { it.summary.completionRate }
    LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MomentumBackHeader("WEEK IN REVIEW", "Weekly review", onBack)
                Text(
                    "${state.weekStart.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()))} – ${state.weekEnd.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()))} · Your weekly check-in",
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
                        Text("✧  A STRONGER WEEK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp, modifier = Modifier.weight(1f))
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) { Text("↑ 12 pts", modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary) }
                    }
                    Text("$percentage%", style = MaterialTheme.typography.headlineLarge)
                    Text("Completion across scheduled habits", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(30.dp)) {
                        ReviewMetric("${strongest?.summary?.completed ?: 0} / ${strongest?.summary?.planned ?: 0}", strongest?.habit?.name ?: "DSA sessions")
                        ReviewMetric("${state.habits.getOrNull(1)?.summary?.completed ?: 0} / ${state.habits.getOrNull(1)?.summary?.planned ?: 0}", state.habits.getOrNull(1)?.habit?.name ?: "Gym sessions")
                    }
                }
            }
        }
        item { Text("Achievements", style = MaterialTheme.typography.titleLarge) }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AchievementRow("Kept every ${strongest?.habit?.name ?: "DSA"} session", "Five scheduled sessions, no misses.")
                    AchievementRow("Made every ${state.habits.getOrNull(1)?.habit?.name ?: "gym"} session", "Four workouts completed as planned.")
                }
            }
        }
        item { Text("Room to improve", style = MaterialTheme.typography.titleLarge) }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(modifier = Modifier.size(28.dp), shape = RoundedCornerShape(9.dp), color = MaterialTheme.colorScheme.tertiaryContainer) { Icon(Icons.Outlined.PriorityHigh, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(6.dp)) }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${weakest?.habit?.name ?: "Protein"} dipped midweek", style = MaterialTheme.typography.bodyMedium)
                        Text("Try logging lunch before your afternoon meetings.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item { Text("Next week’s priorities", style = MaterialTheme.typography.titleLarge) }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PriorityRow("Do one timed mock interview", "Reserve a 45-minute block on Friday.")
                    PriorityRow("Prep two high-protein lunches", "Make Monday and Tuesday easier.")
                }
            }
        }
        item {
            Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary, onClick = onBack) {
                Text("Done for this week", modifier = Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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

@Composable
private fun PriorityRow(title: String, subtitle: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(modifier = Modifier.size(28.dp), shape = RoundedCornerShape(9.dp), color = MaterialTheme.colorScheme.secondaryContainer) { Icon(Icons.Outlined.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(6.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(title, style = MaterialTheme.typography.bodyMedium); Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
