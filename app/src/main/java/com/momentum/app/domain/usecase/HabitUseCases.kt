package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.repository.HabitLogRepository
import com.momentum.app.domain.repository.HabitRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId

class ObserveHabitsUseCase @Inject constructor(private val repository: HabitRepository) {
    operator fun invoke(includeArchived: Boolean = false): Flow<List<Habit>> =
        repository.observeHabits(includeArchived)
}

class SaveHabitUseCase @Inject constructor(private val repository: HabitRepository) {
    suspend operator fun invoke(habit: Habit) = repository.saveHabit(habit)
}

class RecordHabitProgressUseCase @Inject constructor(private val repository: HabitLogRepository) {
    suspend operator fun invoke(
        habitId: String,
        at: Instant,
        zoneId: ZoneId,
        value: Double,
        startTimeMinutes: Int? = null,
        endTimeMinutes: Int? = null,
        note: String? = null,
    ) = repository.recordProgress(
        habitId = habitId,
        dateKey = at.atZone(zoneId).toLocalDate().toString(),
        value = value,
        startTimeMinutes = startTimeMinutes,
        endTimeMinutes = endTimeMinutes,
        note = note,
    )
}
