package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.DayCompletionState
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitLog
import com.momentum.app.domain.model.HabitLogStatus
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import javax.inject.Inject

data class HabitCompletionSummary(
    val planned: Int,
    val completed: Int,
    val skipped: Int,
    val missed: Int,
    val currentStreak: Int,
) {
    val completionRate: Float
        get() = if (planned == 0) 0f else completed.toFloat() / planned
}

class HabitAnalytics @Inject constructor(
    private val calculateDayState: CalculateDayStateUseCase,
) {
    fun summarize(
        habit: Habit,
        logs: List<HabitLog>,
        from: LocalDate,
        through: LocalDate,
        today: LocalDate,
    ): HabitCompletionSummary {
        require(!through.isBefore(from)) { "The summary end date must not precede its start date." }
        val habitStart = localDateCreated(habit)
        val effectiveStart = maxOf(from, habitStart)
        if (through.isBefore(effectiveStart)) return HabitCompletionSummary(0, 0, 0, 0, 0)

        val history = logs.asSequence()
            .filter { it.habitId == habit.id && it.dateKey <= today.toString() }
            .associateBy { it.dateKey }
        val byDate = logs.asSequence()
            .filter { it.habitId == habit.id && it.dateKey >= effectiveStart.toString() && it.dateKey <= through.toString() }
            .associateBy { it.dateKey }

        var planned = 0
        var completed = 0
        var skipped = 0
        var missed = 0
        if (habit.frequency == HabitFrequency.WEEKLY && habit.scheduleDaysMask == 0) {
            var weekStart = effectiveStart.with(WeekFields.ISO.dayOfWeek(), 1)
            while (!weekStart.isAfter(through)) {
                val weekEnd = weekStart.plusDays(6)
                val first = maxOf(weekStart, effectiveStart)
                val last = minOf(weekEnd, through, today)
                if (!last.isBefore(first)) {
                    val quotaEnd = if (through.isBefore(today)) minOf(weekEnd, through) else weekEnd
                    val eligibleDays = generateSequence(first) { day ->
                        day.plusDays(1).takeIf { !it.isAfter(quotaEnd) }
                    }.count { !isRestDay(habit, it) }
                    val weeklyQuota = minOf(habit.targetCountPerWeek, eligibleDays)
                    val days = generateSequence(first) { day ->
                        day.plusDays(1).takeIf { !it.isAfter(last) }
                    }.filterNot { isRestDay(habit, it) }.toList()
                    val completedThisWeek = days.count { byDate[it.toString()]?.status == HabitLogStatus.COMPLETED }
                    val skippedThisWeek = days.count { byDate[it.toString()]?.status == HabitLogStatus.SKIPPED }
                    val completedWithinQuota = minOf(completedThisWeek, weeklyQuota)
                    val skippedWithinQuota = minOf(
                        skippedThisWeek,
                        (weeklyQuota - completedWithinQuota).coerceAtLeast(0),
                    )
                    planned += weeklyQuota
                    completed += completedWithinQuota
                    skipped += skippedWithinQuota
                    if (!weekEnd.isAfter(today)) {
                        missed += (weeklyQuota - completedThisWeek - skippedThisWeek).coerceAtLeast(0)
                    }
                }
                weekStart = weekStart.plusWeeks(1)
            }
        } else {
            var date = effectiveStart
            while (!date.isAfter(minOf(through, today))) {
                val state = calculateDayState(
                    habit = habit,
                    date = date,
                    log = byDate[date.toString()],
                    today = today,
                )
                when (state) {
                    DayCompletionState.COMPLETED -> {
                        planned++
                        completed++
                    }
                    DayCompletionState.SKIPPED -> {
                        planned++
                        skipped++
                    }
                    DayCompletionState.MISSED -> {
                        planned++
                        missed++
                    }
                    DayCompletionState.NOT_STARTED,
                    DayCompletionState.IN_PROGRESS,
                    -> planned++
                    DayCompletionState.REST,
                    DayCompletionState.NOT_DUE,
                    -> Unit
                }
                date = date.plusDays(1)
            }
        }

        return HabitCompletionSummary(
            planned = planned,
            completed = completed,
            skipped = skipped,
            missed = missed,
            currentStreak = currentStreak(habit, history, today, habitStart),
        )
    }

    fun isRestDay(habit: Habit, date: LocalDate): Boolean {
        val bit = 1 shl (date.dayOfWeek.value - 1)
        return habit.restDaysMask and bit != 0
    }

    private fun currentStreak(
        habit: Habit,
        logs: Map<String, HabitLog>,
        today: LocalDate,
        habitStart: LocalDate,
    ): Int {
        if (habit.frequency == HabitFrequency.WEEKLY && habit.scheduleDaysMask == 0) {
            if (weeklyThreshold(habit, today.with(WeekFields.ISO.dayOfWeek(), 1)) == 0) return 0
            return weeklyStreak(habit, logs, today, habitStart)
        }
        var date = today
        var streak = 0
        var isToday = true
        while (!date.isBefore(habitStart)) {
            val log = logs[date.toString()]
            val state = calculateDayState(habit, date, log, today)
            when {
                state == DayCompletionState.REST || state == DayCompletionState.NOT_DUE -> Unit
                isToday && (state == DayCompletionState.NOT_STARTED || state == DayCompletionState.IN_PROGRESS) -> Unit
                state == DayCompletionState.COMPLETED -> streak++
                else -> break
            }
            date = date.minusDays(1)
            isToday = false
        }
        return streak
    }

    private fun weeklyStreak(
        habit: Habit,
        logs: Map<String, HabitLog>,
        today: LocalDate,
        habitStart: LocalDate,
    ): Int {
        var weekStart = today.with(WeekFields.ISO.dayOfWeek(), 1)
        var streak = 0
        val currentWeekCount = countWeeklyCompletions(habit, logs, weekStart, today)
        val weeklyThreshold = weeklyThreshold(habit, weekStart)
        if (currentWeekCount >= weeklyThreshold) {
            streak++
        }
        weekStart = weekStart.minusWeeks(1)

        while (!weekStart.plusDays(6).isBefore(habitStart)) {
            if (countWeeklyCompletions(habit, logs, weekStart, weekStart.plusDays(6)) <
                weeklyThreshold(habit, weekStart)
            ) {
                break
            }
            streak++
            weekStart = weekStart.minusWeeks(1)
        }
        return streak
    }

    private fun countWeeklyCompletions(
        habit: Habit,
        logs: Map<String, HabitLog>,
        from: LocalDate,
        through: LocalDate,
    ): Int {
        var date = maxOf(from, through.minusDays(6))
        var completed = 0
        while (!date.isAfter(through)) {
            if (!isRestDay(habit, date) && logs[date.toString()]?.status == HabitLogStatus.COMPLETED) completed++
            date = date.plusDays(1)
        }
        return completed
    }

    private fun weeklyThreshold(habit: Habit, weekStart: LocalDate): Int {
        val availableDays = (0L..6L).count { offset ->
            !isRestDay(habit, weekStart.plusDays(offset))
        }
        return minOf(habit.targetCountPerWeek, availableDays)
    }

    private fun localDateCreated(habit: Habit): LocalDate =
        java.time.Instant.ofEpochMilli(habit.createdAtEpochMillis)
            .atZone(ZoneId.of(habit.timeZoneId))
            .toLocalDate()
}
