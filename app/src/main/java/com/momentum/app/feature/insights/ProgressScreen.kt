package com.momentum.app.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsWalk
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumIcon
import com.momentum.app.core.designsystem.components.MomentumListCard
import com.momentum.app.core.designsystem.components.MomentumListRow
import com.momentum.app.core.designsystem.components.MomentumProgressBar
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.MomentumScreenTitle
import com.momentum.app.core.designsystem.components.MomentumSegmented
import com.momentum.app.core.designsystem.components.MomentumStatTile
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.components.ScreenContentPadding
import com.momentum.app.core.designsystem.components.SectionHeader
import com.momentum.app.domain.model.GoalStatus
import com.momentum.app.domain.usecase.HabitCompletionSummary
import com.momentum.app.feature.goals.GoalsViewModel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The Progress tab: completion stats, this week's chart, categories, goals,
 * and entry points to Calendar, Weekly review, Journal and Activity.
 */
@Composable
fun ProgressScreen(
    onOpenGoals: () -> Unit,
    onCreateGoal: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenJournal: () -> Unit,
    onOpenActivity: () -> Unit,
    viewModel: InsightsViewModel = hiltViewModel(),
    goalsViewModel: GoalsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val goalsState by goalsViewModel.state.collectAsState()
    var monthly by remember { mutableStateOf(false) }
    val summary = if (monthly) state.month else state.week
    val categoryGroups = state.habits.groupBy { categoryLabel(it.habit.categoryId) }
    val activeGoals = goalsState.goals.filter { it.status == GoalStatus.ACTIVE }

    LazyColumn(
        contentPadding = ScreenContentPadding,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item { MomentumScreenTitle(title = "Progress") }
        item {
            MomentumSegmented(
                options = listOf(false to "Week", true to "Month"),
                selected = monthly,
                onSelect = { monthly = it },
            )
        }
        if (state.isLoading) {
            item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (state.error != null) {
            item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MomentumStatTile("${(summary.completionRate * 100).roundToInt()}%", "Completion", Modifier.weight(1f))
                    MomentumStatTile("${state.bestStreak}", "Best streak", Modifier.weight(1f))
                    MomentumStatTile("${summary.completed}", "Check-ins", Modifier.weight(1f))
                }
            }
            item { WeekChartCard(state.weekDayRates) }
            item { SectionHeader(title = "By category") }
            item {
                MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (categoryGroups.isEmpty()) {
                            Text(
                                "Add a few habits to see how each area is going.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            categoryGroups.entries.forEach { (category, habits) ->
                                CategoryProgress(category, combine(habits.map { if (monthly) it.month else it.week }))
                            }
                        }
                    }
                }
            }
        }
        item {
            SectionHeader(
                title = "Goals",
                trailing = if (activeGoals.isEmpty()) "New goal" else "See all",
                onTrailingClick = if (activeGoals.isEmpty()) onCreateGoal else onOpenGoals,
            )
        }
        item {
            if (activeGoals.isEmpty()) {
                MomentumSurface(modifier = Modifier.fillMaxWidth(), onClick = onCreateGoal) {
                    Text(
                        "Set a goal and link habits to it to track bigger outcomes.",
                        modifier = Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                val shown = activeGoals.take(3)
                MomentumListCard {
                    shown.forEachIndexed { index, goal ->
                        val progress = goalsState.progressByGoalId[goal.id]
                        val rate = progress?.completionRate ?: 0f
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(goal.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${(rate * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            MomentumProgressBar(progress = rate)
                            Text(
                                if (progress == null || progress.plannedCheckIns == 0) {
                                    "Link habits to start tracking"
                                } else {
                                    "${progress.completedCheckIns} of ${progress.plannedCheckIns} check-ins"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (index < shown.lastIndex) MomentumRowDivider(startInset = 16.dp)
                    }
                }
            }
        }
        item { SectionHeader(title = "More") }
        item {
            val neutral = MaterialTheme.colorScheme.onSurfaceVariant
            MomentumListCard {
                MomentumListRow(
                    title = "Calendar",
                    subtitle = "See every day at a glance",
                    leading = { MomentumIcon(Icons.Outlined.CalendarMonth, neutral, neutral = true) },
                    showChevron = true,
                    onClick = onOpenCalendar,
                )
                MomentumRowDivider()
                MomentumListRow(
                    title = "Weekly review",
                    subtitle = "Reflect on your week",
                    leading = { MomentumIcon(Icons.Outlined.Refresh, neutral, neutral = true) },
                    showChevron = true,
                    onClick = onOpenReview,
                )
                MomentumRowDivider()
                MomentumListRow(
                    title = "Journal",
                    subtitle = "Write today's entry",
                    leading = { MomentumIcon(Icons.Outlined.EditNote, neutral, neutral = true) },
                    showChevron = true,
                    onClick = onOpenJournal,
                )
                MomentumRowDivider()
                MomentumListRow(
                    title = "Activity",
                    subtitle = "Steps, distance and trends",
                    leading = { MomentumIcon(Icons.AutoMirrored.Outlined.DirectionsWalk, neutral, neutral = true) },
                    showChevron = true,
                    onClick = onOpenActivity,
                )
            }
        }
    }
}

@Composable
private fun WeekChartCard(rates: List<Float?>) {
    val today = LocalDate.now()
    val weekStart = today.with(WeekFields.ISO.dayOfWeek(), 1)
    val range = "${weekStart.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))} – " +
        weekStart.plusDays(6).format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()))
    MomentumSurface(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("This week", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text(range, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(
                modifier = Modifier.fillMaxWidth().height(140.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                DayOfWeek.values().forEachIndexed { index, day ->
                    val rate = rates.getOrNull(index)
                    val isToday = index == today.dayOfWeek.value - 1
                    Column(
                        modifier = Modifier.fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(modifier = Modifier.weight(1f).width(24.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow),
                            )
                            val fraction = (rate ?: 0f).coerceIn(0f, 1f)
                            if (fraction > 0f) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(fraction)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (fraction >= 1f) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                                        ),
                                )
                            }
                        }
                        Text(
                            day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isToday) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryProgress(label: String, summary: HabitCompletionSummary) {
    val rate = summary.completionRate.coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("${(rate * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        MomentumProgressBar(progress = rate)
    }
}

private fun categoryLabel(id: String?): String = when (id?.lowercase(Locale.ENGLISH)) {
    "health", "health_fitness" -> "Health & fitness"
    "interview", "interview_prep" -> "Interview prep"
    "personal", "personal_growth" -> "Personal growth"
    else -> id?.replace('_', ' ')?.replaceFirstChar(Char::uppercase) ?: "Personal growth"
}

private fun combine(summaries: List<HabitCompletionSummary>): HabitCompletionSummary = HabitCompletionSummary(
    planned = summaries.sumOf { it.planned },
    completed = summaries.sumOf { it.completed },
    skipped = summaries.sumOf { it.skipped },
    missed = summaries.sumOf { it.missed },
    currentStreak = 0,
)
