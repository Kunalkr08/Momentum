package com.momentum.app.feature.habitdetails

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.HabitGlyph
import com.momentum.app.core.designsystem.components.SectionHeader
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitLog
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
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
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) { CircularProgressIndicator() }
        return
    }
    if (state.error != null || habit == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Go back") }
            Text(state.error ?: "This habit is no longer available.", color = MaterialTheme.colorScheme.error)
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Go back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("HABIT DETAILS", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(habit.name, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = { onEdit(habit.id) }) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit ${habit.name}")
                }
            }
        }
        item { HabitOverviewCard(habit, state.logs) }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionHeader("Recent history", trailing = "30 days")
            }
        }
        if (state.logs.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(20.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("No progress logged yet.", style = MaterialTheme.typography.titleMedium)
                        Text("Your history will appear here as you track this habit.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            items(state.logs.reversed(), key = { it.dateKey }) { log ->
                HistoryRow(log)
            }
        }
    }
}

@Composable
private fun HabitOverviewCard(habit: Habit, logs: List<HabitLog>) {
    val latest = logs.lastOrNull()
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HabitGlyph(habit.iconName, MaterialTheme.colorScheme.primary)
                Spacer(Modifier.padding(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(habit.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (habit.description.isBlank()) "Keep showing up for yourself." else habit.description,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OverviewMetric(
                    title = "TARGET",
                    value = "${habit.targetValue.toInt()} ${habit.targetUnit}".trim(),
                    modifier = Modifier.weight(1f),
                )
                OverviewMetric(
                    title = "FREQUENCY",
                    value = if (habit.frequency.name == "DAILY") "Daily" else "${habit.targetCountPerWeek}× / week",
                    modifier = Modifier.weight(1f),
                )
                OverviewMetric(
                    title = "LOGGED",
                    value = "${logs.size} days",
                    modifier = Modifier.weight(1f),
                )
            }
            if (latest != null) {
                Text(
                    "Latest: ${latest.value.toInt()} ${latest.unitSnapshot} · ${latest.dateKey}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun OverviewMetric(title: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun HistoryRow(log: HabitLog) {
    val date = LocalDate.parse(log.dateKey)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault())),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text("${log.value.toInt()} ${log.unitSnapshot}".trim(), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(
                log.status.name.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase),
                style = MaterialTheme.typography.labelLarge,
                color = if (log.status.name == "COMPLETED") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
