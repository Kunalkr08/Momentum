package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitStatus
import com.momentum.app.domain.model.Reminder
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

object ReminderScheduleCalculator {
    private const val ALL_DAYS_MASK = 0b1111111

    fun nextTriggerEpochMillis(
        reminder: Reminder,
        habit: Habit,
        now: Instant = Instant.now(),
    ): Long? {
        if (!reminder.enabled || habit.status != HabitStatus.ACTIVE) return null

        val zone = ZoneId.of(habit.timeZoneId)
        val localNow = now.atZone(zone)
        val habitDays = habit.scheduleDaysMask.takeIf { it != 0 } ?: ALL_DAYS_MASK
        val reminderDays = reminder.daysOfWeekMask.takeIf { it != 0 } ?: habitDays
        val eligibleDays = reminderDays and habitDays and habit.restDaysMask.inv() and ALL_DAYS_MASK
        if (eligibleDays == 0) return null

        val time = LocalTime.of(reminder.timeMinutes / 60, reminder.timeMinutes % 60)
        for (offset in 0L..7L) {
            val date = localNow.toLocalDate().plusDays(offset)
            val dayBit = 1 shl (date.dayOfWeek.value - 1)
            if (eligibleDays and dayBit == 0) continue

            val candidate = ZonedDateTime.of(date, time, zone)
            if (candidate.isAfter(localNow)) return candidate.toInstant().toEpochMilli()
        }
        return null
    }
}
