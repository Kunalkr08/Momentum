package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.Habit
import java.time.LocalDate
import java.time.ZoneId

fun LocalDate.inHabitTimeZone(
    habit: Habit,
    displayZone: ZoneId = ZoneId.systemDefault(),
): LocalDate =
    atStartOfDay(displayZone)
        .withZoneSameInstant(ZoneId.of(habit.timeZoneId))
        .toLocalDate()
