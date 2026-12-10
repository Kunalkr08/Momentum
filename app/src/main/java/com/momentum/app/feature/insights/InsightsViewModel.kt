package com.momentum.app.feature.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.usecase.HabitAnalytics
import com.momentum.app.domain.usecase.HabitCompletionSummary
import com.momentum.app.domain.repository.HabitLogRepository
import com.momentum.app.domain.repository.HabitRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HabitInsight(
    val habit: Habit,
    val week: HabitCompletionSummary,
    val month: HabitCompletionSummary,
)

data class InsightsState(
    val habits: List<HabitInsight> = emptyList(),
    val week: HabitCompletionSummary = HabitCompletionSummary(0, 0, 0, 0, 0),
    val month: HabitCompletionSummary = HabitCompletionSummary(0, 0, 0, 0, 0),
    /** Completion rate for each day of this week, Monday first. Null for days still ahead. */
    val weekDayRates: List<Float?> = List(7) { null },
    /** The longest current streak among active habits. */
    val bestStreak: Int = 0,
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class InsightsViewModel @Inject constructor(
    habitRepository: HabitRepository,
    logRepository: HabitLogRepository,
    analytics: HabitAnalytics,
) : ViewModel() {
    private val queryThrough = LocalDate.now().plusDays(2)
    private val historyStart = LocalDate.parse("1990-01-01")

    val state: StateFlow<InsightsState> = combine(
        habitRepository.observeHabits(),
        logRepository.observeAllLogs(historyStart.toString(), queryThrough.toString()),
    ) { habits, logs ->
        val active = habits.filter { it.status == com.momentum.app.domain.model.HabitStatus.ACTIVE }
        val insights = active.map { habit ->
            val today = LocalDate.now(ZoneId.of(habit.timeZoneId))
            HabitInsight(
                habit = habit,
                week = analytics.summarize(
                    habit,
                    logs,
                    today.with(WeekFields.ISO.dayOfWeek(), 1),
                    today,
                    today,
                ),
                month = analytics.summarize(habit, logs, today.withDayOfMonth(1), today, today),
            )
        }
        val today = LocalDate.now()
        val weekStart = today.with(WeekFields.ISO.dayOfWeek(), 1)
        val weekDayRates = (0L..6L).map { offset ->
            val day = weekStart.plusDays(offset)
            if (day.isAfter(today)) {
                null
            } else {
                val daySummary = combineSummaries(active.map { habit -> analytics.summarize(habit, logs, day, day, today) })
                if (daySummary.planned == 0) null else daySummary.completed.toFloat() / daySummary.planned
            }
        }
        InsightsState(
            habits = insights,
            week = combineSummaries(insights.map { it.week }),
            month = combineSummaries(insights.map { it.month }),
            weekDayRates = weekDayRates,
            bestStreak = insights.maxOfOrNull { it.month.currentStreak } ?: 0,
            isLoading = false,
        )
    }
        .catch { exception ->
            emit(InsightsState(isLoading = false, error = exception.message ?: "Could not load insights."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsState())

    private fun combineSummaries(summaries: List<HabitCompletionSummary>) = HabitCompletionSummary(
        planned = summaries.sumOf { it.planned },
        completed = summaries.sumOf { it.completed },
        skipped = summaries.sumOf { it.skipped },
        missed = summaries.sumOf { it.missed },
        currentStreak = 0,
    )
}
