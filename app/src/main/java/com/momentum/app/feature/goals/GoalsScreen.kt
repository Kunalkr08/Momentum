package com.momentum.app.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.domain.model.Goal
import com.momentum.app.domain.usecase.GoalProgress

@Composable
fun GoalsScreen(
    onCreateGoal: () -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: GoalsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to profile")
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("MAKE IT MEANINGFUL", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text("Goals", style = MaterialTheme.typography.headlineLarge)
                    Text("Turn steady habits into something bigger.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onCreateGoal) {
                    Icon(Icons.Outlined.Add, contentDescription = "Create goal")
                }
            }
        }
        if (state.isLoading) {
            item { CircularProgressIndicator() }
        } else if (state.goals.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(22.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("No goals yet", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "Create a goal and link the habits that will help you get there.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(onClick = onCreateGoal) { Text("Create a goal") }
                    }
                }
            }
        } else {
            items(state.goals, key = { it.id }) { goal ->
                GoalCard(
                    goal = goal,
                    progress = state.progressByGoalId[goal.id],
                    onArchive = { viewModel.archiveGoal(goal) },
                    onToggleMilestone = { id -> viewModel.toggleMilestone(goal, id) },
                )
            }
        }
        state.error?.let { message ->
            item { Text(message, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun GoalCard(
    goal: Goal,
    progress: GoalProgress?,
    onArchive: () -> Unit,
    onToggleMilestone: (String) -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(goal.title, style = MaterialTheme.typography.titleLarge)
                    Text(goal.status.name.lowercase().replaceFirstChar(Char::uppercase), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (goal.status.name != "ARCHIVED") {
                    TextButton(onClick = onArchive) { Text("Archive") }
                }
            }
            if (goal.description.isNotBlank()) Text(goal.description)
            goal.targetDateKey?.let {
                Text("Target date · $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (goal.linkedHabitIds.isNotEmpty()) {
                Text(
                    "${progress?.completedCheckIns ?: 0} / ${progress?.plannedCheckIns ?: 0} linked check-ins",
                    style = MaterialTheme.typography.labelMedium,
                )
                LinearProgressIndicator(
                    progress = { progress?.completionRate ?: 0f },
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            } else {
                Text(
                    "Link habits to track progress toward this goal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            goal.milestones.forEach { milestone ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = milestone.completedAtEpochMillis != null,
                        onCheckedChange = { onToggleMilestone(milestone.id) },
                        enabled = goal.status.name != "ARCHIVED",
                    )
                    Text(milestone.title, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
