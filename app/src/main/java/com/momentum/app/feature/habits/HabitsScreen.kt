package com.momentum.app.feature.habits

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.SectionHeader
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.feature.dashboard.HabitProgressEntryDialog
import com.momentum.app.feature.dashboard.HabitProgressRow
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
    var loggingHabit by remember { mutableStateOf<com.momentum.app.feature.dashboard.HabitTileUi?>(null) }
    val visibleHabits = state.habits.filter { tile ->
        (selectedCategory == null || tile.habit.categoryId == selectedCategory) &&
            (search.isBlank() || tile.habit.name.contains(search, ignoreCase = true))
    }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "YOUR ROUTINES",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(5.dp))
                    Text("Habits", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "Build consistency, one day at a time.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onAddHabit) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add a habit")
                }
            }
        }
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search habits") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
            )
        }
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All") },
                )
                state.categories.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category.id,
                        onClick = {
                            selectedCategory = if (selectedCategory == category.id) null else category.id
                        },
                        label = { Text(category.name) },
                    )
                }
            }
        }
        item {
            SectionHeader("Active habits", trailing = "${visibleHabits.size}")
        }
        state.error?.let { error ->
            item { Text(error, color = MaterialTheme.colorScheme.error) }
        }
        if (state.isLoading) {
            item {
                CircularProgressIndicator(modifier = Modifier.padding(24.dp))
            }
        } else if (visibleHabits.isEmpty()) {
            item {
                Text(
                    if (search.isBlank()) "No habits in this category yet." else "No habits match your search.",
                    modifier = Modifier.padding(vertical = 24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(visibleHabits, key = { it.habit.id }) { tile ->
                HabitProgressRow(
                    tile = tile,
                    categoryName = state.categories.firstOrNull { it.id == tile.habit.categoryId }?.name,
                    onOpen = { onOpenHabit(tile.habit.id) },
                    onSkip = { viewModel.skipDay(tile.habit) },
                    onComplete = {
                        if (tile.habit.trackingType == HabitTrackingType.BOOLEAN) {
                            viewModel.toggleBoolean(tile.habit, tile.log)
                        } else {
                            loggingHabit = tile
                        }
                    },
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
