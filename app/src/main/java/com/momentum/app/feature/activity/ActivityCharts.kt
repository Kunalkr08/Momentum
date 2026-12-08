package com.momentum.app.feature.activity

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp
import com.momentum.app.domain.model.DailyActivity
import com.momentum.app.domain.model.HourlyActivity
import java.time.format.TextStyle
import java.util.Locale

@Composable
internal fun StepsBarChart(
    values: List<ChartValue>,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val baseline = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(144.dp),
    ) {
        val maxSteps = values.maxOfOrNull { it.steps }?.coerceAtLeast(1L) ?: 1L
        val slotWidth = size.width / values.size.coerceAtLeast(1)
        val barWidth = (slotWidth * 0.56f).coerceAtLeast(2.dp.toPx())
        val chartHeight = size.height - 4.dp.toPx()
        drawLine(
            color = baseline,
            start = Offset(0f, chartHeight),
            end = Offset(size.width, chartHeight),
            strokeWidth = 1.dp.toPx(),
        )
        values.forEachIndexed { index, value ->
            val barHeight = (value.steps.toFloat() / maxSteps * chartHeight).coerceAtLeast(2.dp.toPx())
            drawRoundRect(
                color = primary,
                topLeft = Offset(
                    x = index * slotWidth + (slotWidth - barWidth) / 2f,
                    y = chartHeight - barHeight,
                ),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
        }
    }
}

@Composable
internal fun ChartLabels(
    labels: List<String>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        labels.forEach { label ->
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

internal data class ChartValue(
    val steps: Long,
    val label: String,
)

internal fun List<DailyActivity>.toDailyChartValues(): List<ChartValue> =
    map { activity ->
        ChartValue(
            steps = activity.totalSteps,
            label = activity.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
        )
    }

internal fun List<HourlyActivity>.toHourlyChartValues(): List<ChartValue> =
    map { activity ->
        ChartValue(
            steps = activity.steps,
            label = activity.hourStart.atZone(java.time.ZoneId.systemDefault()).hour.toString(),
        )
    }
