package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.DayCompletionState
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitLog
import com.momentum.app.domain.model.HabitLogStatus
import com.momentum.app.domain.model.HabitTrackingType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CalculateDayStateUseCaseTest {
    private val useCase = CalculateDayStateUseCase()
    private val today = LocalDate.parse("2026-12-04")
    private val habit = Habit(
        id = "habit",
        name = "Read",
        trackingType = HabitTrackingType.BOOLEAN,
        timeZoneId = "UTC",
        createdAtEpochMillis = 0,
        updatedAtEpochMillis = 0,
    )

    @Test
    fun `explicit rest day remains rest instead of missed`() {
        val saturday = LocalDate.parse("2026-12-05")
        val withSaturdayRest = habit.copy(restDaysMask = 1 shl (saturday.dayOfWeek.value - 1))

        assertEquals(DayCompletionState.REST, useCase(withSaturdayRest, saturday, null, today))
    }

    @Test
    fun `unselected daily weekday is not due`() {
        val monday = LocalDate.parse("2026-11-30")
        val scheduledTuesdayOnly = habit.copy(scheduleDaysMask = 1 shl 1)

        assertEquals(DayCompletionState.NOT_DUE, useCase(scheduledTuesdayOnly, monday, null, today))
    }

    @Test
    fun `flexible weekly habit is not marked missed on an arbitrary day`() {
        val weeklyHabit = habit.copy(frequency = HabitFrequency.WEEKLY, targetCountPerWeek = 3)
        val monday = LocalDate.parse("2026-11-30")

        assertEquals(DayCompletionState.NOT_DUE, useCase(weeklyHabit, monday, null, today))
    }

    @Test
    fun `logged status is returned for the requested date`() {
        val log = HabitLog(
            habitId = habit.id,
            dateKey = today.toString(),
            value = 0.0,
            targetValueSnapshot = 1.0,
            unitSnapshot = "",
            status = HabitLogStatus.SKIPPED,
            recordedAtEpochMillis = 1,
        )

        assertEquals(DayCompletionState.SKIPPED, useCase(habit, today, log, today))
    }
}
