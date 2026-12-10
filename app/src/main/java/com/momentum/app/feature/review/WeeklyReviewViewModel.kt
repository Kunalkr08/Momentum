package com.momentum.app.feature.review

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

data class WeeklyHabitReview(
    val habit: Habit,
    val summary: HabitCompletionSummary,
    val previousWeek: HabitCompletionSummary,
)

data class WeeklyReviewState(
    val weekStart: LocalDate = LocalDate.now().with(WeekFields.ISO.dayOfWeek(), 1),
    val weekEnd: LocalDate = LocalDate.now(),
    val habits: List<WeeklyHabitReview> = emptyList(),
    val summary: HabitCompletionSummary = HabitCompletionSummary(0, 0, 0, 0, 0),
    val previousWeek: HabitCompletionSummary = HabitCompletionSummary(0, 0, 0, 0, 0),
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class WeeklyReviewViewModel @Inject constructor(
    habitRepository: HabitRepository,
    logRepository: HabitLogRepository,
    analytics: HabitAnalytics,
) : ViewModel() {
    private val today = LocalDate.now()
    private val queryThrough = today.plusDays(1)
    private val historyStart = LocalDate.parse("1990-01-01")

    val state: StateFlow<WeeklyReviewState> = combine(
        habitRepository.observeHabits(),
        logRepository.observeAllLogs(historyStart.toString(), queryThrough.toString()),
    ) { habits, logs ->
        val reviews = habits
            .filter { it.status == com.momentum.app.domain.model.HabitStatus.ACTIVE }
            .map { habit ->
                val habitToday = LocalDate.now(ZoneId.of(habit.timeZoneId))
                val habitWeekStart = habitToday.with(WeekFields.ISO.dayOfWeek(), 1)
                WeeklyHabitReview(
                    habit = habit,
                    summary = analytics.summarize(habit, logs, habitWeekStart, habitToday, habitToday),
                    previousWeek = analytics.summarize(
                        habit,
                        logs,
                        habitWeekStart.minusWeeks(1),
                        habitWeekStart.minusDays(1),
                        habitToday,
                    ),
                )
            }
        WeeklyReviewState(
            weekStart = today.with(WeekFields.ISO.dayOfWeek(), 1),
            weekEnd = today.with(WeekFields.ISO.dayOfWeek(), 1).plusDays(6),
            habits = reviews,
            summary = HabitCompletionSummary(
                planned = reviews.sumOf { it.summary.planned },
                completed = reviews.sumOf { it.summary.completed },
                skipped = reviews.sumOf { it.summary.skipped },
                missed = reviews.sumOf { it.summary.missed },
                currentStreak = 0,
            ),
            previousWeek = HabitCompletionSummary(
                planned = reviews.sumOf { it.previousWeek.planned },
                completed = reviews.sumOf { it.previousWeek.completed },
                skipped = reviews.sumOf { it.previousWeek.skipped },
                missed = reviews.sumOf { it.previousWeek.missed },
                currentStreak = 0,
            ),
            isLoading = false,
        )
    }
        .catch { exception ->
            emit(WeeklyReviewState(isLoading = false, error = exception.message ?: "Could not load the weekly review."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WeeklyReviewState())
}
