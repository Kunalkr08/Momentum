package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.DayCompletionState
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitLog
import com.momentum.app.domain.model.HabitLogStatus
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

class CalculateDayStateUseCase @Inject constructor() {
    operator fun invoke(
        habit: Habit,
        date: LocalDate,
        log: HabitLog?,
        today: LocalDate = LocalDate.now(ZoneId.of(habit.timeZoneId)),
    ): DayCompletionState {
        val dayBit = 1 shl (date.dayOfWeek.value - 1)
        val isRestDay = habit.restDaysMask and dayBit != 0
        val isScheduled = when {
            isRestDay -> false
            habit.frequency == HabitFrequency.DAILY ->
                habit.scheduleDaysMask == 0 || habit.scheduleDaysMask and dayBit != 0
            habit.scheduleDaysMask != 0 -> habit.scheduleDaysMask and dayBit != 0
            else -> false
        }

        if (log != null) {
            return when (log.status) {
                HabitLogStatus.COMPLETED -> DayCompletionState.COMPLETED
                HabitLogStatus.SKIPPED -> DayCompletionState.SKIPPED
                HabitLogStatus.IN_PROGRESS -> DayCompletionState.IN_PROGRESS
            }
        }
        if (isRestDay) return DayCompletionState.REST
        if (!isScheduled) return DayCompletionState.NOT_DUE
        return if (date.isBefore(today)) DayCompletionState.MISSED else DayCompletionState.NOT_STARTED
    }
}
