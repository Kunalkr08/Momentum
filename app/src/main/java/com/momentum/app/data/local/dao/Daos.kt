package com.momentum.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.momentum.app.data.local.entity.CategoryEntity
import com.momentum.app.data.local.entity.DailyJournalEntity
import com.momentum.app.data.local.entity.GoalEntity
import com.momentum.app.data.local.entity.GoalHabitCrossRef
import com.momentum.app.data.local.entity.GoalMilestoneEntity
import com.momentum.app.data.local.entity.GoalWithRelations
import com.momentum.app.data.local.entity.HabitEntity
import com.momentum.app.data.local.entity.HabitLogEntity
import com.momentum.app.data.local.entity.ReminderEntity
import com.momentum.app.data.local.entity.FinanceBudgetEntity
import com.momentum.app.data.local.entity.FinanceCategoryEntity
import com.momentum.app.data.local.entity.FinanceTransactionEntity
import com.momentum.app.data.local.entity.DailyActivityEntity
import com.momentum.app.data.local.entity.ActivitySettingsEntity
import com.momentum.app.data.local.entity.HourlyActivityEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder, name")
    suspend fun getAll(): List<CategoryEntity>

    @Upsert
    suspend fun upsert(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE status != 'ARCHIVED' ORDER BY createdAtEpochMillis, name")
    fun observeActiveAndPaused(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits ORDER BY createdAtEpochMillis, name")
    fun observeAll(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits ORDER BY createdAtEpochMillis, name")
    suspend fun getAll(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<HabitEntity?>

    @Query("SELECT * FROM habits WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): HabitEntity?

    @Upsert
    suspend fun upsert(habit: HabitEntity)

    @Query("UPDATE habits SET status = 'ARCHIVED', updatedAtEpochMillis = :updatedAt WHERE id = :id")
    suspend fun archive(id: String, updatedAt: Long)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface HabitLogDao {
    @Query("SELECT * FROM habit_logs WHERE dateKey BETWEEN :fromDateKey AND :toDateKey ORDER BY dateKey")
    fun observeAllInRange(fromDateKey: String, toDateKey: String): Flow<List<HabitLogEntity>>

    @Query("SELECT * FROM habit_logs ORDER BY dateKey, habitId")
    suspend fun getAll(): List<HabitLogEntity>

    @Query("SELECT * FROM habit_logs WHERE dateKey = :dateKey ORDER BY habitId")
    fun observeForDate(dateKey: String): Flow<List<HabitLogEntity>>

    @Query(
        "SELECT * FROM habit_logs WHERE habitId = :habitId " +
            "AND dateKey BETWEEN :fromDateKey AND :toDateKey ORDER BY dateKey",
    )
    fun observeRange(habitId: String, fromDateKey: String, toDateKey: String): Flow<List<HabitLogEntity>>

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId AND dateKey = :dateKey LIMIT 1")
    suspend fun get(habitId: String, dateKey: String): HabitLogEntity?

    @Upsert
    suspend fun upsert(log: HabitLogEntity)

    @Query("DELETE FROM habit_logs WHERE habitId = :habitId AND dateKey = :dateKey")
    suspend fun delete(habitId: String, dateKey: String)

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId AND dateKey BETWEEN :from AND :to")
    suspend fun getRange(habitId: String, from: String, to: String): List<HabitLogEntity>
}

@Dao
interface GoalDao {
    @Transaction
    @Query("SELECT * FROM goals ORDER BY startDateKey DESC")
    fun observeAll(): Flow<List<GoalWithRelations>>

    @Transaction
    @Query("SELECT * FROM goals ORDER BY startDateKey DESC")
    suspend fun getAll(): List<GoalWithRelations>

    @Transaction
    @Query("SELECT * FROM goals WHERE id = :id LIMIT 1")
    fun observeById(id: String): Flow<GoalWithRelations?>

    @Upsert
    suspend fun upsert(goal: GoalEntity)

    @Query("DELETE FROM goal_milestones WHERE goalId = :goalId")
    suspend fun deleteMilestones(goalId: String)

    @Upsert
    suspend fun upsertMilestones(milestones: List<GoalMilestoneEntity>)

    @Query("DELETE FROM goal_habit_cross_ref WHERE goalId = :goalId")
    suspend fun deleteHabitLinks(goalId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabitLinks(links: List<GoalHabitCrossRef>)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE habitId = :habitId ORDER BY timeMinutes")
    fun observeForHabit(habitId: String): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE enabled = 1 ORDER BY timeMinutes")
    fun observeEnabled(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE enabled = 1 ORDER BY timeMinutes")
    suspend fun getEnabled(): List<ReminderEntity>

    @Query("SELECT * FROM reminders ORDER BY habitId, timeMinutes")
    suspend fun getAll(): List<ReminderEntity>

    @Upsert
    suspend fun upsert(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface DailyJournalDao {
    @Query("SELECT * FROM daily_journal WHERE dateKey BETWEEN :fromDateKey AND :toDateKey ORDER BY dateKey DESC")
    fun observeRange(fromDateKey: String, toDateKey: String): Flow<List<DailyJournalEntity>>

    @Query("SELECT * FROM daily_journal ORDER BY dateKey")
    suspend fun getAll(): List<DailyJournalEntity>

    @Query("SELECT * FROM daily_journal WHERE dateKey = :dateKey LIMIT 1")
    fun observeEntry(dateKey: String): Flow<DailyJournalEntity?>

    @Upsert
    suspend fun upsert(entry: DailyJournalEntity)

    @Query("DELETE FROM daily_journal WHERE dateKey = :dateKey")
    suspend fun delete(dateKey: String)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM daily_activity WHERE dateKey = :dateKey LIMIT 1")
    fun observeActivity(dateKey: String): Flow<DailyActivityEntity?>

    @Query("SELECT * FROM daily_activity WHERE dateKey BETWEEN :fromDateKey AND :toDateKey ORDER BY dateKey")
    fun observeRange(fromDateKey: String, toDateKey: String): Flow<List<DailyActivityEntity>>

    @Query("SELECT * FROM daily_activity WHERE dateKey = :dateKey LIMIT 1")
    suspend fun getActivity(dateKey: String): DailyActivityEntity?

    @Query("SELECT * FROM daily_activity ORDER BY dateKey")
    suspend fun getAllActivity(): List<DailyActivityEntity>

    @Query("DELETE FROM daily_activity WHERE dateKey = :dateKey")
    suspend fun deleteActivity(dateKey: String)

    @Query("SELECT * FROM activity_hourly WHERE dateKey = :dateKey ORDER BY hourStartEpochMillis")
    fun observeHourly(dateKey: String): Flow<List<HourlyActivityEntity>>

    @Query("SELECT * FROM activity_hourly WHERE dateKey = :dateKey ORDER BY hourStartEpochMillis")
    suspend fun getHourly(dateKey: String): List<HourlyActivityEntity>

    @Query("SELECT * FROM activity_hourly ORDER BY dateKey, hourStartEpochMillis")
    suspend fun getAllHourly(): List<HourlyActivityEntity>

    @Query("SELECT * FROM activity_settings WHERE id = 1 LIMIT 1")
    fun observeSettings(): Flow<ActivitySettingsEntity?>

    @Query("SELECT * FROM activity_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettings(): ActivitySettingsEntity?

    @Upsert
    suspend fun upsertActivity(activity: DailyActivityEntity)

    @Upsert
    suspend fun upsertSettings(settings: ActivitySettingsEntity)

    @Upsert
    suspend fun upsertHourly(activities: List<HourlyActivityEntity>)

    @Query("DELETE FROM activity_hourly WHERE dateKey = :dateKey")
    suspend fun deleteHourly(dateKey: String)

    @Query(
        "UPDATE daily_activity SET stepGoal = :stepGoal " +
            "WHERE dateKey = :dateKey",
    )
    suspend fun updateStepGoal(dateKey: String, stepGoal: Int)
}

@Dao
interface FinanceDao {
    @Query("SELECT * FROM finance_categories ORDER BY transactionType, sortOrder, name")
    fun observeCategories(): Flow<List<FinanceCategoryEntity>>

    @Query("SELECT * FROM finance_categories ORDER BY transactionType, sortOrder, name")
    suspend fun getAllCategories(): List<FinanceCategoryEntity>

    @Query("SELECT * FROM finance_categories WHERE id = :id LIMIT 1")
    suspend fun getCategory(id: String): FinanceCategoryEntity?

    @Query(
        """
        SELECT * FROM finance_transactions
        WHERE dateTimeEpochMillis >= :fromEpochMillis
          AND dateTimeEpochMillis < :toEpochMillis
        ORDER BY dateTimeEpochMillis DESC
        """,
    )
    fun observeTransactions(
        fromEpochMillis: Long,
        toEpochMillis: Long,
    ): Flow<List<FinanceTransactionEntity>>

    /** The bank and account of the newest imported payment, for the Money header. */
    @Query(
        """
        SELECT bankName, accountLast4, dateTimeEpochMillis AS lastPaymentEpochMillis FROM finance_transactions
        WHERE source != 'MANUAL' AND bankName IS NOT NULL
        ORDER BY dateTimeEpochMillis DESC LIMIT 1
        """,
    )
    fun observeLatestImportedAccount(): Flow<ImportedAccountRow?>

    /** Which of [keys] are already stored, so an import can show what it would skip. */
    @Query("SELECT dedupeKey FROM finance_transactions WHERE dedupeKey IN (:keys)")
    suspend fun findExistingDedupeKeys(keys: List<String>): List<String>

    @Query("SELECT * FROM finance_transactions WHERE id = :id LIMIT 1")
    fun observeTransaction(id: String): Flow<FinanceTransactionEntity?>

    @Query("SELECT * FROM finance_transactions WHERE id = :id LIMIT 1")
    suspend fun getTransaction(id: String): FinanceTransactionEntity?

    @Query("SELECT * FROM finance_transactions ORDER BY dateTimeEpochMillis DESC")
    suspend fun getAllTransactions(): List<FinanceTransactionEntity>

    @Query("SELECT * FROM finance_transactions WHERE dedupeKey = :dedupeKey LIMIT 1")
    suspend fun getTransactionByDedupeKey(dedupeKey: String): FinanceTransactionEntity?

    /**
     * Adds an imported payment unless one with the same dedupe key is already stored.
     * Returns -1 when it was a duplicate, so re-imports never touch the user's rename, note or hide flag.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTransactionIfNew(transaction: FinanceTransactionEntity): Long

    @Query("UPDATE finance_transactions SET customTitle = :title WHERE id = :id")
    suspend fun updateCustomTitle(id: String, title: String?)

    @Query("UPDATE finance_transactions SET merchant = :merchant WHERE id = :id")
    suspend fun updateMerchant(id: String, merchant: String)

    @Query("UPDATE finance_transactions SET note = :note WHERE id = :id")
    suspend fun updateNote(id: String, note: String)

    @Query("UPDATE finance_transactions SET hiddenFromTotals = :hidden WHERE id = :id")
    suspend fun updateHiddenFromTotals(id: String, hidden: Boolean)

    @Query("SELECT * FROM finance_budgets WHERE monthKey = :monthKey ORDER BY categoryId")
    fun observeBudgets(monthKey: String): Flow<List<FinanceBudgetEntity>>

    @Query("SELECT * FROM finance_budgets ORDER BY monthKey, categoryId")
    suspend fun getAllBudgets(): List<FinanceBudgetEntity>

    @Upsert
    suspend fun upsertTransaction(transaction: FinanceTransactionEntity)

    @Query("DELETE FROM finance_transactions WHERE id = :id")
    suspend fun deleteTransaction(id: String)

    @Upsert
    suspend fun upsertCategory(category: FinanceCategoryEntity)

    @Query("DELETE FROM finance_categories WHERE id = :id")
    suspend fun deleteCategory(id: String)

    @Upsert
    suspend fun upsertBudget(budget: FinanceBudgetEntity)

    @Query("DELETE FROM finance_budgets WHERE id = :id")
    suspend fun deleteBudget(id: String)
}

data class ImportedAccountRow(
    val bankName: String?,
    val accountLast4: String?,
    val lastPaymentEpochMillis: Long,
)
