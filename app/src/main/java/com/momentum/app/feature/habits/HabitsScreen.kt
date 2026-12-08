package com.momentum.app.feature.habits

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumIconBadge
import com.momentum.app.core.designsystem.components.MomentumMasthead
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.feature.dashboard.HabitProgressEntryDialog
import com.momentum.app.feature.dashboard.HabitTileUi
import com.momentum.app.feature.dashboard.TodayViewModel

@Composable
fun HabitsScreen(
    onOpenHabit: (String) -> Unit,
    onAddHabit: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var loggingHabit by remember { mutableStateOf<HabitTileUi?>(null) }
    val visibleHabits = state.habits.filter { tile ->
        (selectedCategory == null || tile.habit.categoryId == selectedCategory) &&
            (search.isBlank() || tile.habit.name.contains(search, ignoreCase = true))
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(17.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("02 / ROUTINE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Text("Habits", style = MaterialTheme.typography.headlineLarge)
                    Text("Build a routine you can actually keep.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(
                    modifier = Modifier.size(34.dp).clickable(onClick = onAddHabit),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Add, contentDescription = "Add a habit", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(19.dp))
                    }
                }
            }
        }
        item {
            MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    androidx.compose.foundation.text.BasicTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.weight(1f).padding(start = 9.dp),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                        decorationBox = { innerTextField ->
                            if (search.isBlank()) Text("Search habits", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            innerTextField()
                        },
                    )
                }
            }
        }
        item {
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                HabitFilterChip("All", selectedCategory == null) { selectedCategory = null }
                state.categories.forEach { category ->
                    HabitFilterChip(category.name, selectedCategory == category.id) {
                        selectedCategory = if (selectedCategory == category.id) null else category.id
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Weekly schedule", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text("${visibleHabits.size} active", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (state.isLoading) {
            item { Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (visibleHabits.isEmpty()) {
            item {
                MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        if (search.isBlank()) "No habits in this category yet." else "No habits match your search.",
                        modifier = Modifier.padding(18.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            item { ScheduleTable(habits = visibleHabits, onOpenHabit = onOpenHabit) }
            item {
                Surface(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onAddHabit),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary,
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 11.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(17.dp))
                        Text("Add habit", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
        }
        state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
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
private fun HabitFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(9.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Text(label, modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp), style = MaterialTheme.typography.labelMedium, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ScheduleTable(habits: List<HabitTileUi>, onOpenHabit: (String) -> Unit) {
    val days = listOf("M", "T", "W", "T", "F", "S", "S")
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(vertical = 10.dp)) {
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("HABIT", modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                days.forEach { day ->
                    Text(day, modifier = Modifier.width(21.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                }
            }
            habits.forEachIndexed { index, tile ->
                if (index > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { onOpenHabit(tile.habit.id) }.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val accent = habitColor(tile)
                    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MomentumIconBadge(tile.habit.iconName, accent, size = 30.dp)
                        Text(tile.habit.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    (0..6).forEach { dayIndex ->
                        Box(modifier = Modifier.width(21.dp), contentAlignment = Alignment.Center) {
                            val scheduled = tile.habit.scheduleDaysMask == 0 || tile.habit.scheduleDaysMask and (1 shl dayIndex) != 0
                            val rest = tile.habit.restDaysMask and (1 shl dayIndex) != 0
                            Box(Modifier.size(6.dp).clip(RoundedCornerShape(50)).background(if (scheduled && !rest) accent else MaterialTheme.colorScheme.outlineVariant))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitListRow(tile: HabitTileUi, categoryName: String?, onOpen: () -> Unit, onComplete: () -> Unit) {
    val accent = habitColor(tile)
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.clickable(onClick = onOpen).padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MomentumIconBadge(tile.habit.iconName, accent)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tile.habit.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(categoryName ?: "Routine", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(modifier = Modifier.size(27.dp).clickable(onClick = onComplete), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Box(contentAlignment = Alignment.Center) { Text(if (tile.log == null) "+" else "✓", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}

private fun habitColor(tile: HabitTileUi): Color =
    runCatching { Color(android.graphics.Color.parseColor(tile.habit.colorHex)) }.getOrDefault(Color(0xFFC9BCFF))
