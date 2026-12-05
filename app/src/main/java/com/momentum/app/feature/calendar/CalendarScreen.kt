package com.momentum.app.feature.calendar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.domain.model.DayCompletionState
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

@Composable
fun CalendarScreen(
    onBack: () -> Unit,
    viewModel: CalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val firstDayOffset = state.month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Go back") }
                Column(modifier = Modifier.weight(1f)) {
                    Text("YOUR HISTORY", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text("Calendar", style = MaterialTheme.typography.headlineMedium)
                }
            }
        }
        state.error?.let { error ->
            item { Text(error, color = MaterialTheme.colorScheme.error) }
        }
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.shiftMonth(-1) }) {
                            Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous month")
                        }
                        Text(
                            state.month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleLarge,
                            textAlign = TextAlign.Center,
                        )
                        IconButton(onClick = { viewModel.shiftMonth(1) }) {
                            Icon(Icons.Outlined.ChevronRight, contentDescription = "Next month")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEachIndexed { index, day ->
                            Text(
                                day,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    (0 until 6).forEach { week ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            (0 until 7).forEach { weekday ->
                                val index = week * 7 + weekday - firstDayOffset
                                val day = state.days.getOrNull(index)
                                    ?.takeIf { index >= 0 && it.date.month == state.month.month }
                                if (day == null) {
                                    Spacer(modifier = Modifier.weight(1f).size(40.dp))
                                } else {
                                    val selected = day.date == state.selectedDate
                                    val completed = day.completedCount > 0
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(vertical = 2.dp)
                                            .clickable { viewModel.selectDate(day.date) }
                                            .semantics {
                                                contentDescription = day.date.format(
                                                    DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)
                                                        .withLocale(Locale.getDefault()),
                                                )
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Surface(
                                            modifier = Modifier.size(36.dp),
                                            shape = CircleShape,
                                            color = when {
                                                selected -> MaterialTheme.colorScheme.primary
                                                completed -> MaterialTheme.colorScheme.primaryContainer
                                                else -> MaterialTheme.colorScheme.surface
                                            },
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    day.date.dayOfMonth.toString(),
                                                    color = when {
                                                        selected -> MaterialTheme.colorScheme.onPrimary
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                )
                                            }
                                        }
                                        Box(
                                            Modifier
                                                .size(4.dp),
                                        ) {
                                            if (completed) {
                                                Surface(
                                                    modifier = Modifier.fillMaxSize(),
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.primary,
                                                ) {}
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(
                state.selectedDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(Locale.getDefault())),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        if (state.selectedHabits.isEmpty()) {
            item {
                Text("No active habits to show for this date.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(state.selectedHabits.size) { index ->
                val (habit, completion) = state.selectedHabits[index]
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(habit.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            completion.name.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase),
                            color = when (completion) {
                                DayCompletionState.COMPLETED -> MaterialTheme.colorScheme.primary
                                DayCompletionState.MISSED -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
