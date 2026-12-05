package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitLog
import com.momentum.app.domain.model.HabitLogStatus
import com.momentum.app.domain.model.Goal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class HabitAnalyticsTest {
    private val analytics = HabitAnalytics(CalculateDayStateUseCase())

    @Test
    fun `weekly streak counts the current week only once`() {
        val habit = weeklyHabit(target = 3)
        val today = LocalDate.parse("2026-03-20")
        val currentWeek = today.with(java.time.DayOfWeek.MONDAY)
        val logs = listOf(
            completed(habit, currentWeek.minusWeeks(1), 0.0),
            completed(habit, currentWeek.minusWeeks(1).plusDays(1), 1.0),
            completed(habit, currentWeek.minusWeeks(1).plusDays(2), 2.0),
            completed(habit, currentWeek, 3.0),
            completed(habit, currentWeek.plusDays(1), 4.0),
            completed(habit, currentWeek.plusDays(2), 5.0),
        )

        val summary = analytics.summarize(habit, logs, currentWeek, today, today)

        assertEquals(2, summary.currentStreak)
    }

    @Test
    fun `rest day does not count as a missed daily habit`() {
        val yesterday = LocalDate.parse("2026-03-19")
        val today = yesterday.plusDays(1)
        val habit = dailyHabit().copy(
            restDaysMask = 1 shl (yesterday.dayOfWeek.value - 1),
        )

        val summary = analytics.summarize(habit, emptyList(), yesterday, yesterday, today)

        assertEquals(0, summary.planned)
        assertEquals(0, summary.missed)
    }

    @Test
    fun `skipped day is not counted as missed while other planned days remain`() {
        val today = LocalDate.parse("2026-03-20")
        val restDate = today.minusDays(3)
        val missedDate = today.minusDays(2)
        val skippedDate = today.minusDays(1)
        val habit = dailyHabit().copy(
            restDaysMask = 1 shl (restDate.dayOfWeek.value - 1),
        )

        val summary = analytics.summarize(
            habit = habit,
            logs = listOf(
                HabitLog(
                    habitId = habit.id,
                    dateKey = skippedDate.toString(),
                    value = 0.0,
                    targetValueSnapshot = 1.0,
                    unitSnapshot = "",
                    status = HabitLogStatus.SKIPPED,
                    recordedAtEpochMillis = 1,
                ),
            ),
            from = restDate,
            through = skippedDate,
            today = today,
        )

        assertEquals(2, summary.planned)
        assertEquals(1, summary.skipped)
        assertEquals(1, summary.missed)
    }

    @Test
    fun `display date converts to the habit timezone at its local-day boundary`() {
        val habit = baseHabit()
        val displayDate = LocalDate.parse("2026-03-20")

        val habitDate = displayDate.inHabitTimeZone(
            habit = habit,
            displayZone = ZoneId.of("Pacific/Kiritimati"),
        )

        assertEquals(LocalDate.parse("2026-03-19"), habitDate)
    }

    @Test
    fun `current display date uses the current instant in the habit timezone`() {
        val habit = baseHabit()
        val displayDate = LocalDate.parse("2026-03-20")

        val habitDate = displayDate.inHabitTimeZone(
            habit = habit,
            displayZone = ZoneId.of("Asia/Kolkata"),
            now = Instant.parse("2026-03-20T01:00:00Z"),
        )

        assertEquals(displayDate, habitDate)
        val summary = analytics.summarize(
            habit = habit,
            logs = listOf(completed(habit, habitDate, 0.0)),
            from = habitDate,
            through = habitDate,
            today = habitDate,
        )
        assertEquals(1, summary.completed)
    }

    @Test
    fun `goal progress aggregates only linked habit check ins`() {
        val today = LocalDate.parse("2026-03-20")
        val completedHabit = baseHabit().copy(id = "completed")
        val pendingHabit = baseHabit().copy(id = "pending")
        val goal = Goal(
            id = "goal",
            title = "Build a routine",
            startDateKey = today.toString(),
            linkedHabitIds = setOf(completedHabit.id, pendingHabit.id),
        )
        val completedLog = completed(completedHabit, today, 0.0)

        val progress = CalculateGoalProgressUseCase(analytics).invoke(
            goal = goal,
            habits = listOf(completedHabit, pendingHabit, baseHabit().copy(id = "unlinked")),
            logs = listOf(completedLog),
            asOfDate = today,
            displayZone = ZoneId.of("UTC"),
        )

        assertEquals(2, progress.plannedCheckIns)
        assertEquals(1, progress.completedCheckIns)
        assertEquals(0.5f, progress.completionRate)
    }

    @Test
    fun `weekly habit with every weekday marked as rest has no streak`() {
        val today = LocalDate.parse("2026-03-20")
        val habit = weeklyHabit(target = 3).copy(restDaysMask = 127)

        val summary = analytics.summarize(habit, emptyList(), today, today, today)

        assertEquals(0, summary.currentStreak)
    }

    @Test
    fun `weekly skips cannot exceed the flexible weekly quota`() {
        val today = LocalDate.parse("2026-03-20")
        val monday = today.with(java.time.DayOfWeek.MONDAY)
        val habit = weeklyHabit(target = 2)
        val skippedLogs = (1L..3L).map { offset ->
            HabitLog(
                habitId = habit.id,
                dateKey = monday.plusDays(offset).toString(),
                value = 0.0,
                targetValueSnapshot = 1.0,
                unitSnapshot = "",
                status = HabitLogStatus.SKIPPED,
                recordedAtEpochMillis = offset,
            )
        }
        val logs = skippedLogs + completed(habit, monday, 0.0)

        val summary = analytics.summarize(habit, logs, monday, today, today)

        assertEquals(2, summary.planned)
        assertEquals(1, summary.completed)
        assertEquals(1, summary.skipped)
        assertEquals(0, summary.missed)
    }

    @Test
    fun `unfinished current week keeps the full weekly target as its denominator`() {
        val monday = LocalDate.parse("2026-03-16")
        val habit = weeklyHabit(target = 3)
        val logs = listOf(completed(habit, monday, 0.0))

        val summary = analytics.summarize(habit, logs, monday, monday, monday)

        assertEquals(3, summary.planned)
        assertEquals(1, summary.completed)
        assertEquals(0, summary.missed)
    }

    private fun weeklyHabit(target: Int) = baseHabit().copy(
        frequency = HabitFrequency.WEEKLY,
        targetCountPerWeek = target,
    )

    private fun dailyHabit() = baseHabit()

    private fun baseHabit() = Habit(
        id = "habit",
        name = "Read",
        timeZoneId = "UTC",
        createdAtEpochMillis = LocalDate.parse("2026-03-01")
            .atStartOfDay(ZoneId.of("UTC"))
            .toInstant()
            .toEpochMilli(),
        updatedAtEpochMillis = 0,
    )

    private fun completed(habit: Habit, date: LocalDate, time: Double) = HabitLog(
        habitId = habit.id,
        dateKey = date.toString(),
        value = 1.0,
        targetValueSnapshot = 1.0,
        unitSnapshot = "",
        status = HabitLogStatus.COMPLETED,
        recordedAtEpochMillis = date.toEpochDay() + time.toLong(),
    )
}
