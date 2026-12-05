package com.momentum.app.domain.repository

import com.momentum.app.domain.model.Category
import com.momentum.app.domain.model.DailyJournal
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.Goal
import com.momentum.app.domain.model.Reminder
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface CategoryRepository {
    fun observeCategories(): Flow<List<Category>>
    suspend fun saveCategory(category: Category)
    suspend fun deleteCategory(id: String)
}

interface GoalRepository {
    fun observeGoals(): Flow<List<Goal>>
    fun observeGoal(id: String): Flow<Goal?>
    suspend fun saveGoal(goal: Goal)
    suspend fun deleteGoal(id: String)
}

interface ReminderRepository {
    fun observeReminders(habitId: String): Flow<List<Reminder>>
    fun observeEnabledReminders(): Flow<List<Reminder>>
    suspend fun saveReminder(reminder: Reminder)
    suspend fun deleteReminder(id: String)
}

interface ReminderScheduler {
    fun schedule(reminder: Reminder, habit: Habit, now: Instant = Instant.now())
    fun cancel(reminderId: String)
}

interface DailyJournalRepository {
    fun observeJournal(fromDateKey: String, toDateKey: String): Flow<List<DailyJournal>>
    fun observeEntry(dateKey: String): Flow<DailyJournal?>
    suspend fun saveEntry(entry: DailyJournal)
    suspend fun deleteEntry(dateKey: String)
}
