package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.Habit
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

fun LocalDate.inHabitTimeZone(
    habit: Habit,
    displayZone: ZoneId = ZoneId.systemDefault(),
    now: Instant = Instant.now(),
): LocalDate {
    val habitZone = ZoneId.of(habit.timeZoneId)
    if (this == now.atZone(displayZone).toLocalDate()) {
        return now.atZone(habitZone).toLocalDate()
    }
    return atStartOfDay(displayZone)
        .withZoneSameInstant(habitZone)
        .toLocalDate()
}
