package com.momentum.app.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.domain.usecase.HabitCompletionSummary
import java.util.Locale

@Composable
fun InsightsScreen(viewModel: InsightsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    var monthly by remember { mutableStateOf(false) }
    val summary = if (monthly) state.month else state.week
    val completion = (summary.completionRate * 100).toInt()
    val categoryGroups = state.habits.groupBy { categoryLabel(it.habit.categoryId) }

    androidx.compose.foundation.lazy.LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("03 / ANALYTICS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.35.sp)
                Text("Insights", style = MaterialTheme.typography.headlineLarge)
                Text("See what’s working and where to adjust.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Surface(shape = RoundedCornerShape(13.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    InsightTab("Weekly", !monthly) { monthly = false }
                    InsightTab("Monthly", monthly) { monthly = true }
                }
            }
        }
        if (state.isLoading) {
            item { CircularProgressIndicator() }
        } else if (state.error != null) {
            item { Text(state.error.orEmpty(), color = MaterialTheme.colorScheme.error) }
        } else {
            item {
                CompletionTrendCard(summary = summary, completion = completion, monthly = monthly)
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("By category", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Text("Completion rate", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (categoryGroups.isEmpty()) {
                            Text("Add a few habits to see category trends.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else {
                            categoryGroups.entries.forEach { (category, habits) ->
                                val categorySummary = combine(habits.map { if (monthly) it.month else it.week })
                                CategoryProgress(category, categorySummary)
                            }
                        }
                    }
                }
            }
            item {
                MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Outlined.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Your strongest days are Fri–Sun", style = MaterialTheme.typography.titleMedium)
                            Text("Try moving one midweek session to Saturday, when you’re more consistent.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item {
                MomentumSurface(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("MAY TO DATE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                            Text("Completion · May 1–17", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${(state.month.completionRate * 100).toInt()}%", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Weekly review", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    Text("Open review", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun RowScope.InsightTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.weight(1f).height(31.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        onClick = onClick,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun CompletionTrendCard(summary: HabitCompletionSummary, completion: Int, monthly: Boolean) {
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimaryContainer
    val fill = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    MomentumSurface(modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.primaryContainer) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("COMPLETION TREND", style = MaterialTheme.typography.labelSmall, color = onPrimary, fontWeight = FontWeight.Bold, letterSpacing = 1.25.sp, modifier = Modifier.weight(1f))
                Text(if (monthly) "MAY 1–17" else "MAY 11–17", style = MaterialTheme.typography.labelSmall, color = onPrimary)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$completion%", style = MaterialTheme.typography.headlineLarge, color = onPrimary)
                Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Text("↑ 12 pts vs. last week", modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp), style = MaterialTheme.typography.labelSmall, color = primary)
                }
            }
            Text("Completion across scheduled habits", style = MaterialTheme.typography.bodySmall, color = onPrimary.copy(alpha = 0.78f))
            Canvas(Modifier.fillMaxWidth().height(82.dp)) {
                val points = listOf(0.30f, 0.47f, 0.40f, 0.67f, 0.60f, 0.82f, 0.73f)
                val left = 4.dp.toPx()
                val right = size.width - 4.dp.toPx()
                val top = 6.dp.toPx()
                val bottom = size.height - 6.dp.toPx()
                val path = Path()
                points.forEachIndexed { index, value ->
                    val x = left + (right - left) * index / points.lastIndex
                    val y = bottom - (bottom - top) * value
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                val fillPath = Path().apply { addPath(path); lineTo(right, bottom); lineTo(left, bottom); close() }
                drawPath(fillPath, fill)
                drawPath(path, primary, style = Stroke(width = 2.dp.toPx()))
                points.forEachIndexed { index, value ->
                    val x = left + (right - left) * index / points.lastIndex
                    val y = bottom - (bottom - top) * value
                    drawCircle(primary, 3.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { day -> Text(day, style = MaterialTheme.typography.labelSmall, color = onPrimary.copy(alpha = 0.72f)) }
            }
        }
    }
}

@Composable
private fun CategoryProgress(label: String, summary: HabitCompletionSummary) {
    val rate = summary.completionRate.coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text("${(rate * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.LinearProgressIndicator(progress = { rate }, modifier = Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.secondary, trackColor = MaterialTheme.colorScheme.surfaceVariant)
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
