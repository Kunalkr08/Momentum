package com.momentum.app.feature.goals

import android.app.DatePickerDialog
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun GoalEditorScreen(
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: GoalsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var targetDate by remember { mutableStateOf<LocalDate?>(null) }
    var milestones by remember { mutableStateOf("") }
    var linkedHabitIds by remember { mutableStateOf(emptySet<String>()) }

    LaunchedEffect(viewModel) {
        viewModel.savedEvents.collect { onSaved() }
    }

    LazyColumn(
        modifier = Modifier.imePadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "GOALS / CREATE",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text("Create a goal", style = MaterialTheme.typography.headlineSmall)
                }
            }
        }
        item {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Goal title") },
                placeholder = { Text("e.g. Run my first 10K") },
                singleLine = true,
            )
        }
        item {
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Why does it matter?") },
                placeholder = { Text("Describe what you want to achieve") },
                minLines = 3,
            )
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Target date", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = {
                            val initialDate = targetDate ?: LocalDate.now()
                            DatePickerDialog(
                                context,
                                { _, year, month, day ->
                                    targetDate = LocalDate.of(year, month + 1, day)
                                },
                                initialDate.year,
                                initialDate.monthValue - 1,
                                initialDate.dayOfMonth,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Outlined.CalendarMonth, contentDescription = null)
                        Spacer(Modifier.size(8.dp))
                        Text(
                            targetDate?.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.getDefault()))
                                ?: "Choose a date (optional)",
                        )
                    }
                    if (targetDate != null) {
                        TextButton(onClick = { targetDate = null }) { Text("Clear") }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Linked habits", style = MaterialTheme.typography.titleMedium)
                when {
                    state.isLoading -> CircularProgressIndicator()
                    state.habits.isEmpty() -> Text(
                        "Create habits first to track progress toward this goal.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    else -> state.habits.forEach { habit ->
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        linkedHabitIds = if (habit.id in linkedHabitIds) {
                                            linkedHabitIds - habit.id
                                        } else {
                                            linkedHabitIds + habit.id
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(
                                    checked = habit.id in linkedHabitIds,
                                    onCheckedChange = { checked ->
                                        linkedHabitIds = if (checked) linkedHabitIds + habit.id
                                        else linkedHabitIds - habit.id
                                    },
                                )
                                Text(habit.name, modifier = Modifier.padding(start = 8.dp))
                            }
                        }
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = milestones,
                onValueChange = { milestones = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Milestones") },
                placeholder = { Text("e.g. Build a plan, Complete week one") },
                supportingText = { Text("Optional. Separate milestones with commas.") },
                minLines = 2,
            )
        }
        state.error?.let { message ->
            item { Text(message, color = MaterialTheme.colorScheme.error) }
        }
        item {
            Button(
                onClick = {
                    viewModel.createGoal(
                        title = title,
                        description = description,
                        targetDate = targetDate?.toString(),
                        linkedHabitIds = linkedHabitIds,
                        milestoneTitles = milestones.split(','),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = title.isNotBlank() && !state.isLoading,
            ) {
                Text("Create goal")
            }
        }
    }
}
