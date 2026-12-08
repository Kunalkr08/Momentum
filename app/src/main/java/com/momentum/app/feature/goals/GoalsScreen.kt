package com.momentum.app.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.domain.model.Goal
import com.momentum.app.domain.usecase.GoalProgress

@Composable
fun GoalsScreen(
    onCreateGoal: () -> Unit,
    onBack: (() -> Unit)? = null,
    viewModel: GoalsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val activeGoals = state.goals.filter { it.status.name != "ARCHIVED" }
    val completedMilestones = activeGoals.sumOf { goal -> goal.milestones.count { it.completedAtEpochMillis != null } }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.Bottom) {
                if (onBack != null) {
                    Surface(modifier = Modifier.size(32.dp), shape = RoundedCornerShape(9.dp), color = MaterialTheme.colorScheme.surfaceVariant, onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", modifier = Modifier.padding(7.dp))
                    }
                }
                Column(modifier = Modifier.weight(1f).padding(start = if (onBack != null) 10.dp else 0.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("04 / DIRECTION", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.35.sp)
                    Text("Goals", style = MaterialTheme.typography.headlineLarge)
                    Text("Link daily habits to what you’re working toward.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Surface(modifier = Modifier.size(34.dp), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primary, onClick = onCreateGoal) {
                    Icon(Icons.Outlined.Add, contentDescription = "Create goal", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(8.dp))
                }
            }
        }
        if (state.isLoading) {
            item { CircularProgressIndicator() }
        } else if (state.error != null) {
            item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        } else {
            item {
                MomentumSurface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("IN PROGRESS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                        Text("${activeGoals.size} active goals", style = MaterialTheme.typography.headlineMedium)
                        Text("$completedMilestones milestones complete across all goals", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (activeGoals.isEmpty()) {
                item {
                    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Outlined.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("No goals yet", style = MaterialTheme.typography.titleLarge)
                            Text("Create a goal and link the habits that will help you get there.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            } else {
                items(activeGoals, key = { it.id }) { goal ->
                    GoalCard(
                        goal = goal,
                        progress = state.progressByGoalId[goal.id],
                        habitNames = goal.linkedHabitIds.mapNotNull { id -> state.habits.firstOrNull { it.id == id }?.name },
                        onArchive = { viewModel.archiveGoal(goal) },
                        onToggleMilestone = { id -> viewModel.toggleMilestone(goal, id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GoalCard(
    goal: Goal,
    progress: GoalProgress?,
    habitNames: List<String>,
    onArchive: () -> Unit,
    onToggleMilestone: (String) -> Unit,
) {
    val rate = progress?.completionRate ?: 0f
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(modifier = Modifier.size(30.dp), shape = RoundedCornerShape(9.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(Icons.Outlined.Flag, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.padding(7.dp))
                }
                Column(modifier = Modifier.weight(1f).padding(start = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(goal.title, style = MaterialTheme.typography.titleMedium)
                    Text(habitNames.ifEmpty { listOf("No linked habits") }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("${(rate * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
            }
            LinearProgressIndicator(progress = { rate }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
            goal.milestones.take(2).forEach { milestone ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = milestone.completedAtEpochMillis != null, onCheckedChange = { onToggleMilestone(milestone.id) }, modifier = Modifier.size(24.dp))
                    Text(milestone.title, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    if (milestone.completedAtEpochMillis != null) Icon(Icons.Outlined.Check, contentDescription = "Complete", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                }
            }
            if (goal.milestones.isEmpty()) {
                Text("Link milestones to make progress visible.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            goal.targetDateKey?.let { Text("Target $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            androidx.compose.material3.TextButton(onClick = onArchive) { Text("Archive goal") }
        }
    }
}
