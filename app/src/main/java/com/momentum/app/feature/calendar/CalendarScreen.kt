package com.momentum.app.feature.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumBackHeader
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.domain.model.DayCompletionState
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun CalendarScreen(onBack: () -> Unit, viewModel: CalendarViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val firstDayOffset = state.month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value
    val completed = state.selectedHabits.count { it.second == DayCompletionState.COMPLETED }
    val due = state.selectedHabits.count { it.second != DayCompletionState.REST && it.second != DayCompletionState.NOT_DUE }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MomentumBackHeader("08 / HABIT HISTORY", "Calendar", onBack)
                Text("See your progress one day at a time.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month", modifier = Modifier.size(20.dp).clickable { viewModel.shiftMonth(-1) })
                        Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month", modifier = Modifier.size(20.dp).clickable { viewModel.shiftMonth(1) })
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { day -> Text(day, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    (0 until 6).forEach { week ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            (0 until 7).forEach { weekday ->
                                val index = week * 7 + weekday - firstDayOffset
                                val day = state.days.getOrNull(index)?.takeIf { index >= 0 && it.date.month == state.month.month }
                                if (day == null) Spacer(Modifier.weight(1f).size(35.dp)) else {
                                    val selected = day.date == state.selectedDate
                                    Column(modifier = Modifier.weight(1f).padding(vertical = 2.dp).clickable { viewModel.selectDate(day.date) }.semantics { contentDescription = day.date.toString() }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Surface(modifier = Modifier.size(31.dp), shape = RoundedCornerShape(8.dp), color = when { selected -> MaterialTheme.colorScheme.primary; day.completedCount > 0 -> MaterialTheme.colorScheme.primaryContainer; else -> MaterialTheme.colorScheme.surfaceVariant }) {
                                            Box(contentAlignment = Alignment.Center) { Text(day.date.dayOfMonth.toString(), style = MaterialTheme.typography.bodySmall, color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CalendarLegend("Complete", MaterialTheme.colorScheme.primary)
                        CalendarLegend("Missed", MaterialTheme.colorScheme.error)
                        CalendarLegend("Skipped", MaterialTheme.colorScheme.tertiary)
                        CalendarLegend("Rest", MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(state.selectedDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Locale.getDefault())), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text("$completed of $due complete", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("IN PROGRESS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.1.sp)
                    Text("You’re ${(if (due == 0) 0 else completed * 100 / due)}% there.", style = MaterialTheme.typography.headlineMedium)
                    Text("Completed: ${state.selectedHabits.filter { it.second == DayCompletionState.COMPLETED }.joinToString(", ") { it.first.name }.ifBlank { "Nothing yet" }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("STILL TO LOG", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.1.sp)
                    state.selectedHabits.filter { it.second != DayCompletionState.COMPLETED && it.second != DayCompletionState.REST }.forEach { (habit, completion) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(habit.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            Text(completion.name.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(Icons.Outlined.ChevronRight, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarLegend(label: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Box(Modifier.size(5.dp), contentAlignment = Alignment.Center) { Surface(Modifier.size(5.dp), shape = CircleShape, color = color) {} }
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
