package com.momentum.app.domain.repository

import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitLog
import kotlinx.coroutines.flow.Flow

interface HabitRepository {
    fun observeHabits(includeArchived: Boolean = false): Flow<List<Habit>>
    fun observeHabit(id: String): Flow<Habit?>
    suspend fun getHabit(id: String): Habit?
    suspend fun saveHabit(habit: Habit)
    suspend fun archiveHabit(id: String)
    suspend fun deleteHabit(id: String)
}

interface HabitLogRepository {
    fun observeLogsForDate(dateKey: String): Flow<List<HabitLog>>
    fun observeAllLogs(fromDateKey: String, toDateKey: String): Flow<List<HabitLog>>
    fun observeLogs(habitId: String, fromDateKey: String, toDateKey: String): Flow<List<HabitLog>>
    suspend fun getLog(habitId: String, dateKey: String): HabitLog?
    suspend fun saveLog(log: HabitLog)
    suspend fun deleteLog(habitId: String, dateKey: String)
    suspend fun recordProgress(
        habitId: String,
        dateKey: String,
        value: Double,
        startTimeMinutes: Int? = null,
        endTimeMinutes: Int? = null,
        note: String? = null,
    ): HabitLog
    suspend fun skipDay(habitId: String, dateKey: String, note: String? = null): HabitLog
}
