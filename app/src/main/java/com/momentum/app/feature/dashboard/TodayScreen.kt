package com.momentum.app.feature.dashboard

import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.momentum.app.core.designsystem.components.HabitGlyph
import com.momentum.app.core.designsystem.components.MomentumIconBadge
import com.momentum.app.core.designsystem.components.MomentumMasthead
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.domain.model.DayCompletionState
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitLogStatus
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.feature.finance.FinanceViewModel
import com.momentum.app.feature.finance.formatRupees
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.LocalDate
import java.util.Locale
import kotlin.math.min

@Composable
fun TodayScreen(
    onOpenHabit: (String) -> Unit,
    onAddHabit: () -> Unit,
    onOpenHabits: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenJournal: () -> Unit,
    onOpenActivity: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
    financeViewModel: FinanceViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val financeState by financeViewModel.state.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshToday() }
    var loggingHabit by remember { mutableStateOf<HabitTileUi?>(null) }
    val greeting = when (java.time.LocalTime.now().hour) {
        in 5..11 -> "Good morning,"
        in 12..16 -> "Good afternoon,"
        else -> "Good evening,"
    }

    val groupedHabits = remember(state.habits, state.categories) {
        state.habits.groupBy { tile ->
            state.categories.firstOrNull { it.id == tile.habit.categoryId }?.name ?: "Personal growth"
        }
    }
    val spentToday = financeState.transactions
        .filter { transaction ->
            transaction.type == com.momentum.app.domain.model.FinanceTransactionType.EXPENSE &&
                java.time.Instant.ofEpochMilli(transaction.dateTimeEpochMillis)
                    .atZone(java.time.ZoneId.systemDefault()).toLocalDate() == state.date
        }
        .sumOf { it.amountMinor }
    val budgetLeft = financeState.budgets.sumOf { it.limitMinor } -
        financeState.transactions.filter { it.type == com.momentum.app.domain.model.FinanceTransactionType.EXPENSE }
            .sumOf { it.amountMinor }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp),
    ) {
        item { MomentumMasthead(onCalendar = onOpenCalendar) }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    state.date.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.ENGLISH)).uppercase(Locale.ENGLISH),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    letterSpacing = 1.45.sp,
                )
                Text(
                    "$greeting ${state.displayName.ifBlank { "there" }}.",
                    style = MaterialTheme.typography.headlineLarge,
                )
            }
        }
        state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
        item {
            DailyMomentumCard(
                completed = state.completedCount,
                total = state.dueHabits.size,
                progress = state.completionFraction,
            )
        }
        item {
            MomentumSurface(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MomentumIconBadge("wallet", MaterialTheme.colorScheme.primary, size = 33.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Finance", style = MaterialTheme.typography.titleMedium)
                        Text("${formatRupees(spentToday)} spent today", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("${formatRupees(budgetLeft)} left", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text("${state.date.month.name.take(3).lowercase().replaceFirstChar(Char::uppercase)} budget", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Open finance", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Today’s plan", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Row(
                    modifier = Modifier.clickable(onClick = onOpenHabits),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text("All habits", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        if (state.isLoading) {
            item { Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (groupedHabits.isEmpty()) {
            item { EmptyHabitsCard(onAddHabit) }
        } else {
            groupedHabits.toList().forEach { (category, tiles) ->
                item(key = category) {
                    TodayPlanGroup(
                        category = category,
                        tiles = tiles,
                        onOpenHabit = onOpenHabit,
                        onComplete = { tile ->
                            if (tile.habit.trackingType == HabitTrackingType.BOOLEAN) viewModel.toggleBoolean(tile.habit, tile.log)
                            else loggingHabit = tile
                        },
                    )
                }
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
private fun DailyMomentumCard(completed: Int, total: Int, progress: Float) {
    MomentumSurface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("DAILY MOMENTUM", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.45.sp)
                    Text("$completed of $total", style = MaterialTheme.typography.headlineMedium)
                    Text("habits complete", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(modifier = Modifier.size(100.dp), contentAlignment = Alignment.Center) {
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    val progressColor = MaterialTheme.colorScheme.primary
                    Canvas(Modifier.fillMaxWidth().size(100.dp)) {
                        val stroke = 8.dp.toPx()
                        drawArc(trackColor, -90f, 360f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                        drawArc(progressColor, -90f, 360f * progress.coerceIn(0f, 1f), false, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                    }
                    Text("${(progress * 100).toInt()}%", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text("ϟ", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text("5-day streak", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                listOf("T", "W", "T", "F", "S", "S", "M").forEachIndexed { index, day ->
                    val active = index >= (7 - min(7, total.coerceAtLeast(0)))
                    Surface(modifier = Modifier.size(19.dp), shape = RoundedCornerShape(5.dp), color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer) {
                        Box(contentAlignment = Alignment.Center) { Text(day, style = MaterialTheme.typography.labelSmall, color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TodayPlanGroup(
    category: String,
    tiles: List<HabitTileUi>,
    onOpenHabit: (String) -> Unit,
    onComplete: (HabitTileUi) -> Unit,
) {
    val completed = tiles.count { it.completionState == DayCompletionState.COMPLETED }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(category.uppercase(Locale.ENGLISH), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, letterSpacing = 1.45.sp, modifier = Modifier.weight(1f))
            Text("$completed/${tiles.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MomentumSurface(modifier = Modifier.fillMaxWidth()) {
            Column {
                tiles.forEachIndexed { index, tile ->
                    TodayPlanRow(tile = tile, onOpen = { onOpenHabit(tile.habit.id) }, onComplete = { onComplete(tile) })
                    if (index < tiles.lastIndex) Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                }
            }
        }
    }
}

@Composable
private fun TodayPlanRow(tile: HabitTileUi, onOpen: () -> Unit, onComplete: () -> Unit) {
    val complete = tile.completionState == DayCompletionState.COMPLETED
    val accent = runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(tile.habit.colorHex)) }.getOrDefault(MaterialTheme.colorScheme.secondary)
    Row(modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MomentumIconBadge(tile.habit.iconName, accent)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(tile.habit.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (complete) "${targetLabel(tile)} · complete" else targetLabel(tile), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Surface(modifier = Modifier.size(26.dp).clickable(onClick = onComplete), shape = RoundedCornerShape(10.dp), color = if (complete) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer) {
            Box(contentAlignment = Alignment.Center) { Icon(if (complete) Icons.Outlined.Check else Icons.Outlined.Add, contentDescription = if (complete) "Undo ${tile.habit.name}" else "Log ${tile.habit.name}", modifier = Modifier.size(17.dp), tint = if (complete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary) }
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

@Composable
private fun WeekStrip(
    selectedDate: LocalDate,
    onSelectDate: (LocalDate) -> Unit,
) {
    val startOfWeek = selectedDate.with(DayOfWeek.MONDAY)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        (0L..6L).forEach { offset ->
            val date = startOfWeek.plusDays(offset)
            val selected = date == selectedDate
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onSelectDate(date) }
                    .padding(horizontal = 7.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    date.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                ) {
                    Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
                        Text(
                            date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyProgressCard(
    completed: Int,
    total: Int,
    progress: Float,
    onCalendar: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "TODAY'S PROGRESS",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.76f),
                    )
                    Spacer(Modifier.height(5.dp))
                    Text(
                        "$completed of $total completed",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Text(
                    "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f),
            )
            TextButton(
                onClick = onCalendar,
                contentPadding = PaddingValues(0.dp),
            ) {
                Icon(Icons.Outlined.CalendarMonth, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("View your calendar", color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
fun HabitProgressRow(
    tile: HabitTileUi,
    categoryName: String?,
    onOpen: () -> Unit,
    onSkip: () -> Unit,
    onComplete: () -> Unit,
) {
    val habit = tile.habit
    val isComplete = tile.completionState == DayCompletionState.COMPLETED
    var menuExpanded by remember(habit.id) { mutableStateOf(false) }
    val accent = runCatching { android.graphics.Color.parseColor(habit.colorHex) }
        .getOrDefault(android.graphics.Color.GREEN)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            HabitGlyph(
                iconName = habit.iconName,
                color = androidx.compose.ui.graphics.Color(accent),
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(habit.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(3.dp))
                Text(
                    listOfNotNull(categoryName, targetLabel(tile)).joinToString("  ·  "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (tile.log?.status == HabitLogStatus.IN_PROGRESS && habit.targetValue > 0) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { (tile.log.value / tile.log.targetValueSnapshot).toFloat().coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (tile.completionState == DayCompletionState.REST ||
                    tile.completionState == DayCompletionState.NOT_DUE
                ) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        if (habit.frequency == HabitFrequency.WEEKLY) "Flexible weekly goal" else "Rest day",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            if (habit.trackingType == HabitTrackingType.BOOLEAN) {
                IconButton(onClick = onComplete) {
                    Icon(
                        imageVector = if (isComplete) Icons.Outlined.CheckCircle else Icons.Outlined.Check,
                        contentDescription = if (isComplete) "Undo ${habit.name}" else "Complete ${habit.name}",
                        tint = if (isComplete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                OutlinedButton(onClick = onComplete, contentPadding = PaddingValues(horizontal = 12.dp)) {
                    Text(if (tile.log == null) "Log" else "Update")
                }
            }
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Outlined.MoreVert, contentDescription = "More actions for ${habit.name}")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Skip this day") },
                        onClick = {
                            menuExpanded = false
                            onSkip()
                        },
                        enabled = tile.completionState != DayCompletionState.REST &&
                            tile.completionState != DayCompletionState.NOT_DUE &&
                            tile.completionState != DayCompletionState.COMPLETED,
                    )
                }
            }
        }
    }
}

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

@Composable
private fun EmptyHabitsCard(onAddHabit: () -> Unit) {
    Card(shape = RoundedCornerShape(22.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Start with one small habit", style = MaterialTheme.typography.titleMedium)
            Text(
                "Choose something meaningful and make it part of today.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onAddHabit) { Text("Create a habit") }
        }
    }
}

@Composable
private fun QuickAction(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(76.dp),
        contentPadding = PaddingValues(8.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}

