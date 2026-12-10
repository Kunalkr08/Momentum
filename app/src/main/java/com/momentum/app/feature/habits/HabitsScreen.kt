package com.momentum.app.feature.habits

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumChip
import com.momentum.app.core.designsystem.components.MomentumIconBadge
import com.momentum.app.core.designsystem.components.MomentumListCard
import com.momentum.app.core.designsystem.components.MomentumListRow
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.MomentumScreenTitle
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.components.ScreenContentPadding
import com.momentum.app.core.designsystem.components.SectionHeader
import com.momentum.app.core.designsystem.components.habitAccentColor
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitTrackingType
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
    val visibleHabits = state.habits.filter { tile ->
        (selectedCategory == null || tile.habit.categoryId == selectedCategory) &&
            (search.isBlank() || tile.habit.name.contains(search, ignoreCase = true))
    }
    val categoryNames = state.categories.associate { it.id to it.name }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = ScreenContentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            MomentumScreenTitle(
                title = "Habits",
                trailing = {
                    Button(
                        onClick = onAddHabit,
                        modifier = Modifier.height(44.dp),
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 16.dp),
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                        Text("New", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
                    }
                },
            )
        }
        item {
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Row(modifier = Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    BasicTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 10.dp)
                            .semantics { contentDescription = "Search habits" },
                        singleLine = true,
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                        decorationBox = { innerTextField ->
                            Box {
                                if (search.isEmpty()) {
                                    Text("Search habits", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                innerTextField()
                            }
                        },
                    )
                }
            }
        }
        if (state.categories.isNotEmpty()) {
            item {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MomentumChip("All", selectedCategory == null, onClick = { selectedCategory = null })
                    state.categories.forEach { category ->
                        MomentumChip(category.name, selectedCategory == category.id, onClick = {
                            selectedCategory = if (selectedCategory == category.id) null else category.id
                        })
                    }
                }
            }
        }
        item { SectionHeader(title = "${visibleHabits.size} active", trailing = "This week, M–S") }
        if (state.isLoading) {
            item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (visibleHabits.isEmpty()) {
            item {
                MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        when {
                            state.habits.isEmpty() -> "No habits yet. Tap New to create your first one."
                            search.isBlank() -> "No habits in this category yet."
                            else -> "No habits match your search."
                        },
                        modifier = Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            item {
                MomentumListCard {
                    visibleHabits.forEachIndexed { index, tile ->
                        val accent = habitAccentColor(tile.habit.colorHex)
                        MomentumListRow(
                            title = tile.habit.name,
                            subtitle = listOfNotNull(scheduleLabel(tile.habit), categoryNames[tile.habit.categoryId]).joinToString(" · "),
                            leading = { MomentumIconBadge(tile.habit.iconName, accent) },
                            trailing = { ScheduleDots(tile.habit, accent) },
                            onClick = { onOpenHabit(tile.habit.id) },
                        )
                        if (index < visibleHabits.lastIndex) MomentumRowDivider()
                    }
                }
            }
        }
        state.error?.let { error -> item { Text(error, color = MaterialTheme.colorScheme.error) } }
    }
}

@Composable
private fun ScheduleDots(habit: Habit, accent: androidx.compose.ui.graphics.Color) {
    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val scheduled = (0..6).filter { dayIndex ->
        val bit = 1 shl dayIndex
        (habit.scheduleDaysMask == 0 || habit.scheduleDaysMask and bit != 0) && habit.restDaysMask and bit == 0
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.semantics {
            contentDescription = "Scheduled on " + scheduled.joinToString(", ") { dayNames[it] }
        },
    ) {
        (0..6).forEach { dayIndex ->
            Box(
                Modifier
                    .size(8.dp)
                    .background(
                        if (dayIndex in scheduled) accent else MaterialTheme.colorScheme.surfaceContainerHigh,
                        CircleShape,
                    ),
            )
        }
    }
}

private fun scheduleLabel(habit: Habit): String {
    val target = when (habit.trackingType) {
        HabitTrackingType.BOOLEAN -> null
        else -> "${habit.targetValue.toInt()} ${habit.targetUnit}".trim()
    }
    val cadence = when {
        habit.frequency == HabitFrequency.WEEKLY && habit.scheduleDaysMask == 0 -> "${habit.targetCountPerWeek}× a week"
        habit.scheduleDaysMask == 0 || habit.scheduleDaysMask == 0b1111111 -> "Daily"
        else -> {
            val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
            (0..6).filter { habit.scheduleDaysMask and (1 shl it) != 0 }.joinToString(", ") { names[it] }
        }
    }
    return listOfNotNull(cadence, target).joinToString(" · ")
}
