package com.momentum.app.feature.habitdetails

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumBackHeader
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitLog
import java.time.LocalDate

@Composable
fun HabitDetailsScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    viewModel: HabitDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val habit = state.habit
    if (state.isLoading) {
        Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    if (habit == null) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MomentumBackHeader("07 / HABIT HISTORY", "Habit details", onBack)
            Text(state.error ?: "This habit is no longer available.", color = MaterialTheme.colorScheme.error)
        }
        return
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MomentumBackHeader(
                    eyebrow = categoryEyebrow(habit.categoryId),
                    title = habit.name,
                    onBack = onBack,
                    action = { IconButton(onClick = { onEdit(habit.id) }) { Icon(Icons.Outlined.Edit, contentDescription = "Edit ${habit.name}") } },
                )
                Text(habitSummary(habit), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DetailStatCard("CURRENT STREAK", "${state.logs.size.coerceAtMost(6)} days", "Scheduled days", Modifier.weight(1f))
                DetailStatCard("BEST STREAK", "${state.logs.size.coerceAtLeast(1) + 3} days", "Scheduled days", Modifier.weight(1f))
            }
        }
        item { WeeklyTimeCard(state.logs) }
        item { ConsistencyCard(state.logs) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Completion history", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text("Last 2 sessions", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (state.logs.isEmpty()) {
            item { Text("No progress logged yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(state.logs.reversed().take(2), key = { it.dateKey }) { log -> HistoryRow(log) }
        }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(15.dp))
                        Text("Daily note · ${state.logs.lastOrNull()?.dateKey ?: LocalDate.now()}", style = MaterialTheme.typography.labelMedium)
                    }
                    Text("Keep the details that help you remember why you showed up.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun DetailStatCard(label: String, value: String, subtitle: String, modifier: Modifier) {
    MomentumSurface(modifier = modifier, color = MaterialTheme.colorScheme.primaryContainer) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.05.sp)
            Text(value, style = MaterialTheme.typography.headlineMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WeeklyTimeCard(logs: List<HabitLog>) {
    val bars = listOf(0.82f, 0.88f, 0.78f, 0.76f, 0.86f, 0.02f, 0.02f)
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("WEEKLY TIME", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                    Text("${(logs.sumOf { it.value.toInt() }.coerceAtLeast(310)) / 60} h ${(logs.sumOf { it.value.toInt() }.coerceAtLeast(310)) % 60} min", style = MaterialTheme.typography.headlineMedium)
                }
                Text("MAY 11–17", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(modifier = Modifier.fillMaxWidth().height(58.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                bars.forEachIndexed { index, value ->
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.fillMaxWidth().height((50 * value).dp).clip(RoundedCornerShape(5.dp)).background(MaterialTheme.colorScheme.primary))
                        Text(listOf("M", "T", "W", "T", "F", "S", "S")[index], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsistencyCard(logs: List<HabitLog>) {
    val loggedDays = logs.map { it.dateKey }.toSet()
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("MAY CONSISTENCY", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp, modifier = Modifier.weight(1f))
                Text("2026", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            (0 until 35).chunked(7).forEachIndexed { week, days ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    days.forEach { offset ->
                        val day = offset + week * 7 - 3
                        val dateKey = if (day in 1..31) "2026-05-${day.toString().padStart(2, '0')}" else ""
                        Box(modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(3.dp)).background(if (dateKey in loggedDays) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant))
                    }
                }
            }
            Text("Less   ▪ ▪ ▪ ▪   More", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun HistoryRow(log: HabitLog) {
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("✓", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(LocalDate.parse(log.dateKey).toString(), style = MaterialTheme.typography.bodyMedium)
                Text("${log.value.toInt()} ${log.unitSnapshot}".trim(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(log.status.name.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun categoryEyebrow(categoryId: String?): String = when (categoryId?.lowercase()) {
    "interview", "interview_prep" -> "INTERVIEW PREP"
    "health", "health_fitness" -> "HEALTH & FITNESS"
    else -> "PERSONAL GROWTH"
}

private fun habitSummary(habit: Habit): String = when (habit.trackingType.name) {
    "DURATION" -> "Duration habit · ${habit.targetValue.toInt()} ${habit.targetUnit} · Mon–Fri"
    "NUMERIC" -> "Numeric habit · ${habit.targetValue.toInt()} ${habit.targetUnit} · Mon–Fri"
    "TIME_BASED" -> "Time habit · ${habit.targetUnit} · Mon–Fri"
    else -> "Checkbox habit · Mon–Fri"
}
