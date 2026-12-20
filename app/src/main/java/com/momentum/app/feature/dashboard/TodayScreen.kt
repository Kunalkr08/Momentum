package com.momentum.app.feature.dashboard

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.momentum.app.core.designsystem.components.MomentumAvatar
import com.momentum.app.core.designsystem.components.MomentumIcon
import com.momentum.app.core.designsystem.components.MomentumIconBadge
import com.momentum.app.core.designsystem.components.MomentumPrimaryButton
import com.momentum.app.core.designsystem.components.MomentumProgressBar
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.components.SectionHeader
import com.momentum.app.core.designsystem.components.habitAccentColor
import com.momentum.app.domain.model.DayCompletionState
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.feature.insights.InsightsViewModel
import com.momentum.app.feature.news.NewsViewModel.Companion.SCORES as NEWS_SCORES
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TodayScreen(
    onOpenHabit: (String) -> Unit,
    onAddHabit: () -> Unit,
    onOpenHabits: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenNews: (topic: String?) -> Unit,
    onOpenArticle: (id: String) -> Unit,
    onOpenMatch: (id: String) -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
    insightsViewModel: InsightsViewModel = hiltViewModel(),
    briefViewModel: HomeBriefViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val insights by insightsViewModel.state.collectAsState()
    val brief by briefViewModel.state.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshToday()
        briefViewModel.refresh()
    }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { briefViewModel.keepLiveScoreFresh() }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        briefViewModel.onLocationPermissionResult(granted)
    }
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        briefViewModel.onCalendarPermissionResult(granted)
    }
    var loggingHabit by remember { mutableStateOf<HabitTileUi?>(null) }
    val greeting = when (java.time.LocalTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    val name = state.displayName.trim()
    // Habits due today first, then the rest (rest days, flexible weekly habits).
    val orderedHabits = remember(state.habits) {
        state.habits.sortedBy { tile ->
            when (tile.completionState) {
                DayCompletionState.REST, DayCompletionState.NOT_DUE -> 1
                else -> 0
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        state.date.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        if (name.isBlank()) greeting else "$greeting, $name",
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MomentumAvatar(name = name, onClick = onOpenProfile, modifier = Modifier.padding(start = 12.dp))
            }
        }
        state.error?.let { error ->
            item { Text(error, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 20.dp)) }
        }
        item {
            MorningBriefCard(
                brief = brief,
                completed = state.completedCount,
                total = state.dueHabits.size,
                progress = state.completionFraction,
                streak = insights.bestStreak,
                onShowWeather = { locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                onShowCalendar = { calendarPermission.launch(Manifest.permission.READ_CALENDAR) },
                onOpenFinance = onOpenFinance,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = "Today",
                    trailing = "All habits",
                    onTrailingClick = onOpenHabits,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
                when {
                    state.isLoading -> Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    orderedHabits.isEmpty() -> EmptyHabitsCard(onAddHabit)
                    else -> MomentumSurface(modifier = Modifier.fillMaxWidth(), shape = HomeCardShape) {
                        Column(modifier = Modifier.padding(vertical = 6.dp)) {
                            orderedHabits.forEachIndexed { index, tile ->
                                TodayHabitRow(
                                    tile = tile,
                                    onOpen = { onOpenHabit(tile.habit.id) },
                                    onComplete = {
                                        if (tile.habit.trackingType == HabitTrackingType.BOOLEAN) {
                                            viewModel.toggleBoolean(tile.habit, tile.log)
                                        } else {
                                            loggingHabit = tile
                                        }
                                    },
                                )
                                if (index < orderedHabits.lastIndex) MomentumRowDivider()
                            }
                        }
                    }
                }
            }
        }
        if (!brief.scores.isEmpty) {
            item(key = "scores") {
                ScoresSection(
                    board = brief.scores,
                    onSeeAll = { onOpenNews(NEWS_SCORES) },
                    onOpenMatch = onOpenMatch,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
        if (brief.topStories.isNotEmpty()) {
            item(key = "top-stories") {
                TopStoriesSection(
                    stories = brief.topStories,
                    onSeeAll = { onOpenNews(null) },
                    onOpenStory = { story -> onOpenArticle(story.id) },
                )
            }
        }
    }

    loggingHabit?.let { tile ->
        HabitProgressEntryDialog(
            tile = tile,
            onDismiss = { loggingHabit = null },
            onSave = { value, start, end ->
                viewModel.recordProgress(tile.habit, value, start, end)
                loggingHabit = null
            },
        )
    }
}

@Composable
private fun TodayHabitRow(tile: HabitTileUi, onOpen: () -> Unit, onComplete: () -> Unit) {
    val complete = tile.completionState == DayCompletionState.COMPLETED
    val notDue = tile.completionState == DayCompletionState.REST || tile.completionState == DayCompletionState.NOT_DUE
    val accent = habitAccentColor(tile.habit.colorHex)
    val inProgress = tile.log != null && !complete && tile.habit.targetValue > 0 &&
        tile.habit.trackingType != HabitTrackingType.BOOLEAN
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        MomentumIconBadge(tile.habit.iconName, accent)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                tile.habit.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (complete) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (complete) TextDecoration.LineThrough else null,
            )
            if (inProgress) {
                val log = tile.log!!
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MomentumProgressBar(
                        progress = (log.value / log.targetValueSnapshot).toFloat(),
                        height = 4.dp,
                        color = accent,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${log.value.toInt()} / ${tile.habit.targetValue.toInt()} ${tile.habit.targetUnit}".trim(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    when {
                        notDue && tile.habit.frequency == HabitFrequency.WEEKLY -> "Flexible this week"
                        tile.completionState == DayCompletionState.REST -> "Rest day"
                        notDue -> "Not scheduled today"
                        complete -> "${targetLabel(tile)} · done"
                        else -> targetLabel(tile)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        CheckButton(
            complete = complete,
            showPlus = tile.habit.trackingType != HabitTrackingType.BOOLEAN && !complete,
            habitName = tile.habit.name,
            onClick = onComplete,
        )
    }
}

@Composable
private fun CheckButton(complete: Boolean, showPlus: Boolean, habitName: String, onClick: () -> Unit) {
    val description = when {
        complete -> "Undo $habitName"
        showPlus -> "Log $habitName"
        else -> "Complete $habitName"
    }
    Surface(
        onClick = onClick,
        modifier = Modifier.size(44.dp).semantics { contentDescription = description },
        shape = CircleShape,
        color = if (complete) MaterialTheme.colorScheme.primary else Color.Transparent,
        border = if (complete) null else androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(contentAlignment = Alignment.Center) {
            when {
                complete -> Icon(Icons.Outlined.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(22.dp))
                showPlus -> Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                else -> Unit
            }
        }
    }
}

@Composable
private fun EmptyHabitsCard(onAddHabit: () -> Unit) {
    MomentumSurface(modifier = Modifier.fillMaxWidth(), shape = HomeCardShape) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MomentumIcon(icon = Icons.Outlined.Check, color = MaterialTheme.colorScheme.primary, size = 52.dp)
            Text("Start with one small habit", style = MaterialTheme.typography.titleLarge)
            Text(
                "Choose something meaningful and make it part of today.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            MomentumPrimaryButton(text = "Create a habit", onClick = onAddHabit)
        }
    }
}

@Composable
fun HabitProgressEntryDialog(
    tile: HabitTileUi,
    onDismiss: () -> Unit,
    onSave: (value: Double, startTimeMinutes: Int?, endTimeMinutes: Int?) -> Unit,
) {
    val timeBased = tile.habit.trackingType == HabitTrackingType.TIME_BASED
    var valueText by remember(tile.habit.id) { mutableStateOf(tile.log?.value?.toString() ?: "0") }
    var startText by remember(tile.habit.id) {
        mutableStateOf(tile.log?.startTimeMinutes?.let(::formatClock).orEmpty())
    }
    var endText by remember(tile.habit.id) {
        mutableStateOf(tile.log?.endTimeMinutes?.let(::formatClock).orEmpty())
    }
    var error by remember(tile.habit.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log ${tile.habit.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Target: ${tile.habit.targetValue.toInt()} ${tile.habit.targetUnit}".trim(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (timeBased) {
                    OutlinedTextField(
                        value = startText,
                        onValueChange = { startText = it; error = null },
                        label = { Text("Start time (HH:mm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    )
                    OutlinedTextField(
                        value = endText,
                        onValueChange = { endText = it; error = null },
                        label = { Text("End time (HH:mm)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    )
                } else {
                    OutlinedTextField(
                        value = valueText,
                        onValueChange = { valueText = it; error = null },
                        label = { Text("Progress") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = {
                if (timeBased) {
                    val start = parseClock(startText)
                    val end = parseClock(endText)
                    if (start == null || end == null || start == end) {
                        error = "Enter valid start and end times (HH:mm)."
                    } else {
                        val durationMinutes = (end - start + 24 * 60) % (24 * 60)
                        onSave(durationMinutes.toDouble(), start, end)
                    }
                } else {
                    val value = valueText.toDoubleOrNull()
                    if (value == null || value < 0 || !value.isFinite()) {
                        error = "Enter a valid non-negative number."
                    } else {
                        onSave(value, null, null)
                    }
                }
            }) { Text("Save progress") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

private fun parseClock(value: String): Int? {
    val parts = value.split(':')
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    if (hour !in 0..23 || minute !in 0..59) return null
    return hour * 60 + minute
}

private fun formatClock(minutes: Int): String =
    "%02d:%02d".format(Locale.ROOT, minutes / 60, minutes % 60)

private fun targetLabel(tile: HabitTileUi): String {
    val habit = tile.habit
    return when (habit.trackingType) {
        HabitTrackingType.BOOLEAN -> "Daily"
        HabitTrackingType.NUMERIC,
        HabitTrackingType.COUNT,
        HabitTrackingType.DURATION,
        HabitTrackingType.TIME_BASED,
        -> "${habit.targetValue.toInt()} ${habit.targetUnit}".trim()
    }
}

