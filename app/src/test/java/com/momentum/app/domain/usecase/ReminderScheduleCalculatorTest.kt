package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitStatus
import com.momentum.app.domain.model.Reminder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReminderScheduleCalculatorTest {
    @Test
    fun `uses today's time when it has not passed`() {
        val now = ZonedDateTime.of(2026, 1, 5, 8, 0, 0, 0, ZoneId.of("UTC")).toInstant()

        val next = ReminderScheduleCalculator.nextTriggerEpochMillis(
            reminder(timeMinutes = 9 * 60),
            habit(),
            now,
        )

        assertEquals(
            ZonedDateTime.of(2026, 1, 5, 9, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(),
            next,
        )
    }

    @Test
    fun `skips rest days and uses habit timezone`() {
        val zone = ZoneId.of("America/Los_Angeles")
        val localNow = ZonedDateTime.of(2026, 1, 5, 8, 0, 0, 0, zone)
        val nextDay = LocalDate.of(2026, 1, 6)

        val next = ReminderScheduleCalculator.nextTriggerEpochMillis(
            reminder(timeMinutes = 9 * 60),
            habit(zoneId = zone.id, restDaysMask = dayMask(DayOfWeek.MONDAY)),
            localNow.toInstant(),
        )

        assertEquals(
            ZonedDateTime.of(nextDay, LocalTime.of(9, 0), zone).toInstant().toEpochMilli(),
            next,
        )
    }

    @Test
    fun `returns no trigger when reminder days conflict with habit schedule`() {
        val monday = dayMask(DayOfWeek.MONDAY)
        val now = ZonedDateTime.of(2026, 1, 5, 8, 0, 0, 0, ZoneId.of("UTC")).toInstant()

        val next = ReminderScheduleCalculator.nextTriggerEpochMillis(
            reminder(timeMinutes = 9 * 60, daysMask = monday),
            habit(scheduleDaysMask = dayMask(DayOfWeek.TUESDAY)),
            now,
        )

        assertNull(next)
    }

    @Test
    fun `returns no trigger for disabled reminders or habits with no eligible days`() {
        val now = ZonedDateTime.of(2026, 1, 5, 8, 0, 0, 0, ZoneId.of("UTC")).toInstant()

        assertNull(
            ReminderScheduleCalculator.nextTriggerEpochMillis(
                reminder(timeMinutes = 9 * 60).copy(enabled = false),
                habit(),
                now,
            ),
        )
        assertNull(
            ReminderScheduleCalculator.nextTriggerEpochMillis(
                reminder(timeMinutes = 9 * 60),
                habit(restDaysMask = 0b1111111),
                now,
            ),
        )
        assertNull(
            ReminderScheduleCalculator.nextTriggerEpochMillis(
                reminder(timeMinutes = 9 * 60),
                habit().copy(status = HabitStatus.PAUSED),
                now,
            ),
        )
    }

    @Test
    fun `moves a passed reminder to the next eligible day`() {
        val now = ZonedDateTime.of(2026, 1, 5, 10, 0, 0, 0, ZoneId.of("UTC")).toInstant()

        val next = ReminderScheduleCalculator.nextTriggerEpochMillis(
            reminder(timeMinutes = 9 * 60),
            habit(),
            now,
        )

        assertEquals(
            ZonedDateTime.of(2026, 1, 6, 9, 0, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(),
            next,
        )
    }

    private fun reminder(timeMinutes: Int, daysMask: Int = 0) = Reminder(
        id = "reminder",
        habitId = "habit",
        timeMinutes = timeMinutes,
        daysOfWeekMask = daysMask,
    )

    private fun habit(
        zoneId: String = "UTC",
        scheduleDaysMask: Int = 0,
        restDaysMask: Int = 0,
    ) = Habit(
        id = "habit",
        name = "Read",
        scheduleDaysMask = scheduleDaysMask,
        restDaysMask = restDaysMask,
        timeZoneId = zoneId,
        createdAtEpochMillis = 0L,
        updatedAtEpochMillis = 0L,
    )

    private fun dayMask(day: DayOfWeek) = 1 shl (day.value - 1)
}
