package com.momentum.app.data.repository

import androidx.room.withTransaction
import javax.inject.Inject
import com.momentum.app.data.local.MomentumDatabase
import com.momentum.app.data.local.toDomain
import com.momentum.app.data.local.toEntity
import com.momentum.app.data.local.toHabitLinks
import com.momentum.app.data.local.dao.CategoryDao
import com.momentum.app.data.local.dao.DailyJournalDao
import com.momentum.app.data.local.dao.GoalDao
import com.momentum.app.data.local.dao.HabitDao
import com.momentum.app.data.local.dao.HabitLogDao
import com.momentum.app.data.local.dao.ReminderDao
import com.momentum.app.data.local.entity.GoalMilestoneEntity
import com.momentum.app.data.sync.SyncScheduler
import com.momentum.app.domain.model.Category
import com.momentum.app.domain.model.DailyJournal
import com.momentum.app.domain.model.Goal
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitLog
import com.momentum.app.domain.model.HabitLogStatus
import com.momentum.app.domain.model.Reminder
import com.momentum.app.domain.repository.CategoryRepository
import com.momentum.app.domain.repository.DailyJournalRepository
import com.momentum.app.domain.repository.GoalRepository
import com.momentum.app.domain.repository.HabitLogRepository
import com.momentum.app.domain.repository.HabitRepository
import com.momentum.app.domain.repository.ReminderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class HabitRepositoryImpl @Inject constructor(
    private val dao: HabitDao,
    private val syncScheduler: SyncScheduler,
) : HabitRepository {
    override fun observeHabits(includeArchived: Boolean): Flow<List<Habit>> =
        (if (includeArchived) dao.observeAll() else dao.observeActiveAndPaused()).map { rows ->
            rows.map { it.toDomain() }
        }

    override fun observeHabit(id: String): Flow<Habit?> = dao.observeById(id).map { it?.toDomain() }

    override suspend fun getHabit(id: String): Habit? = dao.getById(id)?.toDomain()

    override suspend fun saveHabit(habit: Habit) {
        require(habit.name.isNotBlank()) { "Habit name cannot be blank." }
        require(habit.targetValue.isFinite() && habit.targetValue >= 0.0) {
            "Habit target must be a finite, non-negative value."
        }
        require(habit.scheduleDaysMask in 0..127 && habit.restDaysMask in 0..127) {
            "Weekday masks must use only the seven ISO weekday bits."
        }
        require(habit.targetCountPerWeek > 0) { "Weekly target must be greater than zero." }
        java.time.ZoneId.of(habit.timeZoneId)
        dao.upsert(habit.toEntity())
        syncScheduler.enqueueNow()
    }

    override suspend fun archiveHabit(id: String) {
        dao.archive(id, System.currentTimeMillis())
        syncScheduler.enqueueNow()
    }

    override suspend fun deleteHabit(id: String) {
        dao.delete(id)
        syncScheduler.enqueueNow()
    }
}

class HabitLogRepositoryImpl @Inject constructor(
    private val database: MomentumDatabase,
    private val habitDao: HabitDao,
    private val logDao: HabitLogDao,
    private val syncScheduler: SyncScheduler,
) : HabitLogRepository {
    override fun observeAllLogs(fromDateKey: String, toDateKey: String): Flow<List<HabitLog>> {
        requireValidDateRange(fromDateKey, toDateKey)
        return logDao.observeAllInRange(fromDateKey, toDateKey).map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeLogsForDate(dateKey: String): Flow<List<HabitLog>> {
        LocalDate.parse(dateKey)
        return logDao.observeForDate(dateKey).map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeLogs(
        habitId: String,
        fromDateKey: String,
        toDateKey: String,
    ): Flow<List<HabitLog>> {
        requireValidDateRange(fromDateKey, toDateKey)
        return logDao.observeRange(habitId, fromDateKey, toDateKey).map { rows ->
            rows.map { it.toDomain() }
        }
    }

    override suspend fun getLog(habitId: String, dateKey: String): HabitLog? {
        LocalDate.parse(dateKey)
        return logDao.get(habitId, dateKey)?.toDomain()
    }

    override suspend fun saveLog(log: HabitLog) {
        validateLog(log)
        logDao.upsert(log.toEntity())
        syncScheduler.enqueueNow()
    }

    override suspend fun deleteLog(habitId: String, dateKey: String) {
        LocalDate.parse(dateKey)
        logDao.delete(habitId, dateKey)
        syncScheduler.enqueueNow()
    }

    override suspend fun recordProgress(
        habitId: String,
        dateKey: String,
        value: Double,
        startTimeMinutes: Int?,
        endTimeMinutes: Int?,
        note: String?,
    ): HabitLog {
        val result = database.withTransaction {
        LocalDate.parse(dateKey)
        require(value.isFinite() && value >= 0.0) { "Progress must be a finite, non-negative value." }
        requireTime(startTimeMinutes)
        requireTime(endTimeMinutes)

        val habit = requireNotNull(habitDao.getById(habitId)) { "Habit '$habitId' does not exist." }
        val previous = logDao.get(habitId, dateKey)
        val start = startTimeMinutes ?: previous?.startTimeMinutes
        val end = endTimeMinutes ?: previous?.endTimeMinutes
        val complete = if (habit.trackingType == com.momentum.app.domain.model.HabitTrackingType.TIME_BASED) {
            end != null
        } else {
            value >= habit.targetValue
        }
        val log = HabitLog(
            habitId = habitId,
            dateKey = dateKey,
            value = value,
            targetValueSnapshot = previous?.targetValueSnapshot ?: habit.targetValue,
            unitSnapshot = previous?.unitSnapshot ?: habit.targetUnit,
            status = if (complete) HabitLogStatus.COMPLETED else HabitLogStatus.IN_PROGRESS,
            startTimeMinutes = start,
            endTimeMinutes = end,
            note = note ?: previous?.note,
            recordedAtEpochMillis = System.currentTimeMillis(),
        )
        logDao.upsert(log.toEntity())
            log
        }
        syncScheduler.enqueueNow()
        return result
    }

    override suspend fun skipDay(habitId: String, dateKey: String, note: String?): HabitLog {
        val result = database.withTransaction {
            LocalDate.parse(dateKey)
            val habit = requireNotNull(habitDao.getById(habitId)) { "Habit '$habitId' does not exist." }
            val previous = logDao.get(habitId, dateKey)
            val log = HabitLog(
                habitId = habitId,
                dateKey = dateKey,
                value = previous?.value ?: 0.0,
                targetValueSnapshot = previous?.targetValueSnapshot ?: habit.targetValue,
                unitSnapshot = previous?.unitSnapshot ?: habit.targetUnit,
                status = HabitLogStatus.SKIPPED,
                startTimeMinutes = previous?.startTimeMinutes,
                endTimeMinutes = previous?.endTimeMinutes,
                note = note ?: previous?.note,
                recordedAtEpochMillis = System.currentTimeMillis(),
            )
            logDao.upsert(log.toEntity())
            log
        }
        syncScheduler.enqueueNow()
        return result
    }

    private fun validateLog(log: HabitLog) {
        LocalDate.parse(log.dateKey)
        require(log.value.isFinite() && log.value >= 0.0)
        require(log.targetValueSnapshot.isFinite() && log.targetValueSnapshot >= 0.0)
        requireTime(log.startTimeMinutes)
        requireTime(log.endTimeMinutes)
    }

    private fun requireValidDateRange(from: String, to: String) {
        require(!LocalDate.parse(to).isBefore(LocalDate.parse(from))) {
            "The end date must not be before the start date."
        }
    }

    private fun requireTime(minutes: Int?) {
        require(minutes == null || minutes in 0..1439) { "Time must be a minute of the day." }
    }
}

class CategoryRepositoryImpl @Inject constructor(
    private val dao: CategoryDao,
    private val syncScheduler: SyncScheduler,
) : CategoryRepository {
    override fun observeCategories(): Flow<List<Category>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveCategory(category: Category) {
        require(category.name.isNotBlank()) { "Category name cannot be blank." }
        dao.upsert(category.toEntity())
        syncScheduler.enqueueNow()
    }

    override suspend fun deleteCategory(id: String) {
        dao.delete(id)
        syncScheduler.enqueueNow()
    }
}

class GoalRepositoryImpl @Inject constructor(
    private val database: MomentumDatabase,
    private val dao: GoalDao,
    private val syncScheduler: SyncScheduler,
) : GoalRepository {
    override fun observeGoals(): Flow<List<Goal>> =
        dao.observeAll().map { goals -> goals.map { it.toDomain() } }

    override fun observeGoal(id: String): Flow<Goal?> = dao.observeById(id).map { it?.toDomain() }

    override suspend fun saveGoal(goal: Goal) {
        require(goal.title.isNotBlank()) { "Goal title cannot be blank." }
        LocalDate.parse(goal.startDateKey)
        goal.targetDateKey?.let { targetDate ->
            require(!LocalDate.parse(targetDate).isBefore(LocalDate.parse(goal.startDateKey))) {
                "Goal target date cannot precede its start date."
            }
        }
        require(goal.milestones.all { it.goalId == goal.id && it.title.isNotBlank() }) {
            "Each milestone must have this goal's ID and a non-blank title."
        }
        database.withTransaction {
            dao.upsert(goal.toEntity())
            dao.deleteMilestones(goal.id)
            if (goal.milestones.isNotEmpty()) {
                dao.upsertMilestones(goal.milestones.map {
                    GoalMilestoneEntity(
                        id = it.id,
                        goalId = it.goalId,
                        title = it.title,
                        targetValue = it.targetValue,
                        completedAtEpochMillis = it.completedAtEpochMillis,
                    )
                })
            }
            dao.deleteHabitLinks(goal.id)
            if (goal.linkedHabitIds.isNotEmpty()) dao.insertHabitLinks(goal.toHabitLinks())
        }
        syncScheduler.enqueueNow()
    }

    override suspend fun deleteGoal(id: String) {
        dao.delete(id)
        syncScheduler.enqueueNow()
    }
}

class ReminderRepositoryImpl @Inject constructor(
    private val dao: ReminderDao,
    private val syncScheduler: SyncScheduler,
) : ReminderRepository {
    override fun observeReminders(habitId: String): Flow<List<Reminder>> =
        dao.observeForHabit(habitId).map { rows -> rows.map { it.toDomain() } }

    override fun observeEnabledReminders(): Flow<List<Reminder>> =
        dao.observeEnabled().map { rows -> rows.map { it.toDomain() } }

    override suspend fun saveReminder(reminder: Reminder) {
        require(reminder.timeMinutes in 0..1439) { "Reminder time must be a minute of the day." }
        require(reminder.daysOfWeekMask in 0..127) { "Reminder weekday mask must use only seven bits." }
        dao.upsert(reminder.toEntity())
        syncScheduler.enqueueNow()
    }

    override suspend fun deleteReminder(id: String) {
        dao.delete(id)
        syncScheduler.enqueueNow()
    }
}

class DailyJournalRepositoryImpl @Inject constructor(
    private val dao: DailyJournalDao,
    private val syncScheduler: SyncScheduler,
) : DailyJournalRepository {
    override fun observeJournal(fromDateKey: String, toDateKey: String): Flow<List<DailyJournal>> {
        requireValidDateRange(fromDateKey, toDateKey)
        return dao.observeRange(fromDateKey, toDateKey).map { rows -> rows.map { it.toDomain() } }
    }

    override fun observeEntry(dateKey: String): Flow<DailyJournal?> {
        LocalDate.parse(dateKey)
        return dao.observeEntry(dateKey).map { it?.toDomain() }
    }

    override suspend fun saveEntry(entry: DailyJournal) {
        LocalDate.parse(entry.dateKey)
        require(entry.mood == null || entry.mood in 1..5) { "Mood must be between 1 and 5." }
        dao.upsert(entry.toEntity())
        syncScheduler.enqueueNow()
    }

    override suspend fun deleteEntry(dateKey: String) {
        LocalDate.parse(dateKey)
        dao.delete(dateKey)
        syncScheduler.enqueueNow()
    }

    private fun requireValidDateRange(from: String, to: String) {
        require(!LocalDate.parse(to).isBefore(LocalDate.parse(from))) {
            "The end date must not be before the start date."
        }
    }
}
