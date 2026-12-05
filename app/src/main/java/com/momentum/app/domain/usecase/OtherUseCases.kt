package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.Category
import com.momentum.app.domain.model.DailyJournal
import com.momentum.app.domain.model.Goal
import com.momentum.app.domain.model.Reminder
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitLog
import com.momentum.app.domain.repository.CategoryRepository
import com.momentum.app.domain.repository.DailyJournalRepository
import com.momentum.app.domain.repository.GoalRepository
import com.momentum.app.domain.repository.HabitRepository
import com.momentum.app.domain.repository.ReminderRepository
import com.momentum.app.domain.repository.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

class ObserveCategoriesUseCase @Inject constructor(private val repository: CategoryRepository) {
    operator fun invoke(): Flow<List<Category>> = repository.observeCategories()
}

class SaveCategoryUseCase @Inject constructor(private val repository: CategoryRepository) {
    suspend operator fun invoke(category: Category) = repository.saveCategory(category)
}

class ObserveGoalsUseCase @Inject constructor(private val repository: GoalRepository) {
    operator fun invoke(): Flow<List<Goal>> = repository.observeGoals()
}

class SaveGoalUseCase @Inject constructor(private val repository: GoalRepository) {
    suspend operator fun invoke(goal: Goal) = repository.saveGoal(goal)
}

data class GoalProgress(
    val plannedCheckIns: Int,
    val completedCheckIns: Int,
) {
    val completionRate: Float
        get() = if (plannedCheckIns == 0) 0f else completedCheckIns.toFloat() / plannedCheckIns
}

class CalculateGoalProgressUseCase @Inject constructor(
    private val analytics: HabitAnalytics,
) {
    operator fun invoke(
        goal: Goal,
        habits: List<Habit>,
        logs: List<HabitLog>,
        asOfDate: LocalDate = LocalDate.now(),
        displayZone: ZoneId = ZoneId.systemDefault(),
    ): GoalProgress {
        val linkedHabits = habits.filter { it.id in goal.linkedHabitIds }
        val summaries = linkedHabits.mapNotNull { habit ->
            val habitToday = asOfDate.inHabitTimeZone(habit, displayZone)
            val start = LocalDate.parse(goal.startDateKey).inHabitTimeZone(habit, displayZone)
            val targetDate = goal.targetDateKey
                ?.let(LocalDate::parse)
                ?.inHabitTimeZone(habit, displayZone)
            val through = targetDate?.let { minOf(it, habitToday) } ?: habitToday
            if (through.isBefore(start)) {
                null
            } else {
                analytics.summarize(habit, logs, start, through, habitToday)
            }
        }
        return GoalProgress(
            plannedCheckIns = summaries.sumOf { it.planned },
            completedCheckIns = summaries.sumOf { it.completed },
        )
    }
}

class ObserveRemindersUseCase @Inject constructor(private val repository: ReminderRepository) {
    operator fun invoke(habitId: String): Flow<List<Reminder>> = repository.observeReminders(habitId)
}

class SaveReminderUseCase @Inject constructor(
    private val repository: ReminderRepository,
    private val habitRepository: HabitRepository,
    private val scheduler: ReminderScheduler,
) {
    suspend operator fun invoke(reminder: Reminder) {
        repository.saveReminder(reminder)
        val habit = requireNotNull(habitRepository.getHabit(reminder.habitId)) {
            "The habit for this reminder no longer exists."
        }
        scheduler.schedule(reminder, habit)
    }
}

class DeleteReminderUseCase @Inject constructor(
    private val repository: ReminderRepository,
    private val scheduler: ReminderScheduler,
) {
    suspend operator fun invoke(reminderId: String) {
        scheduler.cancel(reminderId)
        repository.deleteReminder(reminderId)
    }
}

class ObserveJournalUseCase @Inject constructor(private val repository: DailyJournalRepository) {
    operator fun invoke(fromDateKey: String, toDateKey: String): Flow<List<DailyJournal>> =
        repository.observeJournal(fromDateKey, toDateKey)
}

class SaveJournalEntryUseCase @Inject constructor(private val repository: DailyJournalRepository) {
    suspend operator fun invoke(entry: DailyJournal) = repository.saveEntry(entry)
}
