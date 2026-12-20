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
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitLogStatus
import com.momentum.app.domain.model.HabitTrackingType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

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
                DetailStatCard(
                    "CURRENT STREAK",
                    if (state.currentStreak == 1) "1 day" else "${state.currentStreak} days",
                    if (habit.frequency == HabitFrequency.WEEKLY && habit.scheduleDaysMask == 0) "Weeks on target" else "Scheduled days",
                    Modifier.weight(1f),
                )
                DetailStatCard(
                    "LAST 30 DAYS",
                    "${state.completedLast30} of ${state.plannedLast30}",
                    if (state.plannedLast30 == 0) "Nothing due yet" else "${state.completedLast30 * 100 / state.plannedLast30}% completed",
                    Modifier.weight(1f),
                )
            }
        }
        item { ThisWeekCard(habit, state.logs, state.today) }
        item { ConsistencyCard(state.logs, state.today) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Completion history", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            }
        }
        if (state.logs.isEmpty()) {
            item { Text("No progress logged yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(state.logs.sortedByDescending { it.dateKey }.take(RECENT_LOGS), key = { it.dateKey }) { log -> HistoryRow(log) }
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
private fun ThisWeekCard(habit: Habit, logs: List<HabitLog>, today: LocalDate) {
    val weekStart = today.with(DayOfWeek.MONDAY)
    val days = (0L..6L).map { weekStart.plusDays(it) }
    val byDate = logs.associateBy { it.dateKey }
    val target = habit.targetValue.takeIf { it > 0 } ?: 1.0
    val fractions = days.map { day ->
        val log = byDate[day.toString()]
        when {
            log == null -> 0f
            log.status == HabitLogStatus.COMPLETED -> 1f
            habit.trackingType == HabitTrackingType.BOOLEAN -> 0f
            else -> (log.value / target).toFloat().coerceIn(0f, 1f)
        }
    }
    val doneThisWeek = days.count { byDate[it.toString()]?.status == HabitLogStatus.COMPLETED }
    val rangeFormat = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("This week", style = MaterialTheme.typography.titleMedium)
                    Text(if (doneThisWeek == 1) "1 day done" else "$doneThisWeek days done", style = MaterialTheme.typography.headlineMedium)
                }
                Text(
                    "${weekStart.format(rangeFormat)} – ${weekStart.plusDays(6).format(rangeFormat)}".uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(modifier = Modifier.fillMaxWidth().height(58.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                days.forEachIndexed { index, day ->
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val fraction = fractions[index]
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height((40 * fraction.coerceAtLeast(0.06f)).dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (fraction > 0f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Text(
                            day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal,
                            color = if (day == today) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsistencyCard(logs: List<HabitLog>, today: LocalDate) {
    val completedDays = logs.filter { it.status == HabitLogStatus.COMPLETED }.map { it.dateKey }.toSet()
    val partialDays = logs.filter { it.status == HabitLogStatus.IN_PROGRESS }.map { it.dateKey }.toSet()
    // Five full weeks, Monday first, ending with the current week.
    val gridStart = today.with(DayOfWeek.MONDAY).minusWeeks(4)
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Consistency", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text("LAST 5 WEEKS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            (0 until 35).chunked(7).forEach { week ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    week.forEach { offset ->
                        val date = gridStart.plusDays(offset.toLong())
                        val key = date.toString()
                        val color = when {
                            date.isAfter(today) -> Color.Transparent
                            key in completedDays -> MaterialTheme.colorScheme.primary
                            key in partialDays -> MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        Box(modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LegendDot(MaterialTheme.colorScheme.primary)
                Text("Done", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LegendDot(MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                Text("Partly done", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color) {
    Box(modifier = Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
}

@Composable
private fun HistoryRow(log: HabitLog) {
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                when (log.status) {
                    HabitLogStatus.COMPLETED -> "✓"
                    HabitLogStatus.SKIPPED -> "–"
                    HabitLogStatus.IN_PROGRESS -> "•"
                },
                color = if (log.status == HabitLogStatus.COMPLETED) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 8.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(LocalDate.parse(log.dateKey).format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())), style = MaterialTheme.typography.bodyMedium)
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

private fun habitSummary(habit: Habit): String {
    val kind = when (habit.trackingType) {
        HabitTrackingType.DURATION -> "Duration habit · ${formatTarget(habit)}"
        HabitTrackingType.NUMERIC -> "Numeric habit · ${formatTarget(habit)}"
        HabitTrackingType.COUNT -> "Count habit · ${formatTarget(habit)}"
        HabitTrackingType.TIME_BASED -> "Time habit"
        HabitTrackingType.BOOLEAN -> "Checkbox habit"
    }
    return "$kind · ${scheduleSummary(habit)}"
}

private fun formatTarget(habit: Habit): String {
    val value = habit.targetValue
    val number = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
    return "$number ${habit.targetUnit}".trim()
}

private fun scheduleSummary(habit: Habit): String {
    if (habit.frequency == HabitFrequency.WEEKLY && habit.scheduleDaysMask == 0) {
        return "${habit.targetCountPerWeek}× per week"
    }
    val days = DayOfWeek.entries.filter { habit.scheduleDaysMask == 0 || habit.scheduleDaysMask and (1 shl (it.value - 1)) != 0 }
    return when {
        days.size == 7 -> "Every day"
        days == DayOfWeek.entries.take(5) -> "Weekdays"
        days == DayOfWeek.entries.drop(5) -> "Weekends"
        else -> days.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
    }
}

private const val RECENT_LOGS = 5
