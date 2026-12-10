package com.momentum.app.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.LocalFireDepartment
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.momentum.app.core.designsystem.components.MomentumAvatar
import com.momentum.app.core.designsystem.components.MomentumIcon
import com.momentum.app.core.designsystem.components.MomentumIconBadge
import com.momentum.app.core.designsystem.components.MomentumListCard
import com.momentum.app.core.designsystem.components.MomentumPrimaryButton
import com.momentum.app.core.designsystem.components.MomentumProgressBar
import com.momentum.app.core.designsystem.components.MomentumProgressRing
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.components.ScreenContentPadding
import com.momentum.app.core.designsystem.components.SectionHeader
import com.momentum.app.core.designsystem.components.habitAccentColor
import com.momentum.app.domain.model.DayCompletionState
import com.momentum.app.domain.model.FinanceTransactionType
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.feature.activity.ActivitySummaryViewModel
import com.momentum.app.feature.finance.FinanceViewModel
import com.momentum.app.feature.finance.formatRupees
import com.momentum.app.feature.insights.InsightsViewModel
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TodayScreen(
    onOpenHabit: (String) -> Unit,
    onAddHabit: () -> Unit,
    onOpenHabits: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenFinance: () -> Unit,
    onOpenActivity: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
    financeViewModel: FinanceViewModel = hiltViewModel(),
    insightsViewModel: InsightsViewModel = hiltViewModel(),
    activityViewModel: ActivitySummaryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val financeState by financeViewModel.state.collectAsState()
    val insights by insightsViewModel.state.collectAsState()
    val activity by activityViewModel.state.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshToday()
        activityViewModel.refreshToday()
    }
    var loggingHabit by remember { mutableStateOf<HabitTileUi?>(null) }
    val greeting = when (java.time.LocalTime.now().hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
    val name = state.displayName.trim()
    val spentToday = financeState.transactions
        .filter { transaction ->
            transaction.type == FinanceTransactionType.EXPENSE &&
                java.time.Instant.ofEpochMilli(transaction.dateTimeEpochMillis)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate() == state.date
        }
        .sumOf { it.amountMinor }
    val budgetMinor = financeState.budgets.sumOf { it.limitMinor }
    val spentMonth = financeState.transactions.filter { it.type == FinanceTransactionType.EXPENSE }.sumOf { it.amountMinor }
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
        contentPadding = ScreenContentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
        state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
        item {
            DailyProgressCard(
                completed = state.completedCount,
                total = state.dueHabits.size,
                progress = state.completionFraction,
                streak = insights.bestStreak,
                weekRates = insights.weekDayRates,
                todayIndex = state.date.dayOfWeek.value - 1,
            )
        }
        item {
            SectionHeader(title = "Today", trailing = "All habits", onTrailingClick = onOpenHabits)
        }
        if (state.isLoading) {
            item { Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (orderedHabits.isEmpty()) {
            item { EmptyHabitsCard(onAddHabit) }
        } else {
            item {
                MomentumListCard {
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
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SummaryTile(
                    icon = Icons.AutoMirrored.Outlined.DirectionsWalk,
                    accent = MaterialTheme.colorScheme.primary,
                    title = "${"%,d".format(Locale.getDefault(), activity.steps)} steps",
                    subtitle = "${(activity.progress * 100).toInt()}% of goal",
                    onClick = onOpenActivity,
                    modifier = Modifier.weight(1f),
                )
                SummaryTile(
                    icon = Icons.Outlined.AccountBalanceWallet,
                    accent = MaterialTheme.colorScheme.onSurfaceVariant,
                    title = "${formatRupees(spentToday)} spent",
                    subtitle = if (budgetMinor > 0) "${formatRupees((budgetMinor - spentMonth).coerceAtLeast(0))} left" else "Today",
                    onClick = onOpenFinance,
                    modifier = Modifier.weight(1f),
                    neutral = true,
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
private fun DailyProgressCard(
    completed: Int,
    total: Int,
    progress: Float,
    streak: Int,
    weekRates: List<Float?>,
    todayIndex: Int,
) {
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (total == 0) "Nothing due today" else "$completed of $total done",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    if (streak > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.LocalFireDepartment, contentDescription = null, tint = Color(0xFFE07A2E), modifier = Modifier.size(18.dp))
                            Text(
                                "$streak-day streak",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    } else {
                        Text(
                            if (total == 0) "Enjoy your rest day." else "Check off a habit to start a streak.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                MomentumProgressRing(progress = progress, modifier = Modifier.size(72.dp)) {
                    Text("${(progress * 100).roundToInt()}%", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DayOfWeek.values().forEachIndexed { index, day ->
                    val rate = weekRates.getOrNull(index)
                    val isToday = index == todayIndex
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                        )
                        val fill = when {
                            rate == null -> MaterialTheme.colorScheme.surfaceContainerHigh
                            rate >= 1f -> MaterialTheme.colorScheme.primary
                            rate > 0f -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        Surface(
                            modifier = Modifier.size(28.dp),
                            shape = CircleShape,
                            color = fill,
                            border = if (isToday) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                        ) {}
                    }
                }
            }
        }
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
private fun SummaryTile(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    neutral: Boolean = false,
) {
    MomentumSurface(modifier = modifier, onClick = onClick) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MomentumIcon(icon = icon, color = accent, size = 36.dp, neutral = neutral)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun EmptyHabitsCard(onAddHabit: () -> Unit) {
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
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

