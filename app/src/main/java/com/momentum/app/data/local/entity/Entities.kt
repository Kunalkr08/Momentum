package com.momentum.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.momentum.app.domain.model.GoalStatus
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitLogStatus
import com.momentum.app.domain.model.HabitStatus
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.domain.model.FinanceTransactionSource
import com.momentum.app.domain.model.FinanceTransactionType
import com.momentum.app.domain.model.ActivityDataSource
import com.momentum.app.domain.model.PreferredActivitySource

@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val iconName: String,
    val colorHex: String,
    val sortOrder: Int,
)

@Entity(
    tableName = "habits",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("categoryId"),
        Index("status"),
        Index("name"),
    ],
)
data class HabitEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val description: String,
    val categoryId: String?,
    val iconName: String,
    val colorHex: String,
    val trackingType: HabitTrackingType,
    val targetValue: Double,
    val targetUnit: String,
    val frequency: HabitFrequency,
    val scheduleDaysMask: Int,
    val targetCountPerWeek: Int,
    val restDaysMask: Int,
    val status: HabitStatus,
    val timeZoneId: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)

@Entity(
    tableName = "habit_logs",
    primaryKeys = ["habitId", "dateKey"],
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("dateKey"), Index(value = ["habitId", "status"])],
)
data class HabitLogEntity(
    val habitId: String,
    val dateKey: String,
    val value: Double,
    val targetValueSnapshot: Double,
    val unitSnapshot: String,
    val status: HabitLogStatus,
    val startTimeMinutes: Int?,
    val endTimeMinutes: Int?,
    val note: String?,
    val recordedAtEpochMillis: Long,
)

@Entity(
    tableName = "goals",
    indices = [Index("status"), Index("targetDateKey")],
)
data class GoalEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val description: String,
    val startDateKey: String,
    val targetDateKey: String?,
    val status: GoalStatus,
)

@Entity(
    tableName = "goal_milestones",
    foreignKeys = [
        ForeignKey(
            entity = GoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("goalId")],
)
data class GoalMilestoneEntity(
    @PrimaryKey
    val id: String,
    val goalId: String,
    val title: String,
    val targetValue: Double?,
    val completedAtEpochMillis: Long?,
)

@Entity(
    tableName = "goal_habit_cross_ref",
    primaryKeys = ["goalId", "habitId"],
    foreignKeys = [
        ForeignKey(
            entity = GoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("habitId")],
)
data class GoalHabitCrossRef(
    val goalId: String,
    val habitId: String,
)

@Entity(
    tableName = "reminders",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("habitId"), Index(value = ["enabled", "timeMinutes"])],
)
data class ReminderEntity(
    @PrimaryKey
    val id: String,
    val habitId: String,
    val timeMinutes: Int,
    val daysOfWeekMask: Int,
    val enabled: Boolean,
)

@Entity(tableName = "daily_journal")
data class DailyJournalEntity(
    @PrimaryKey
    val dateKey: String,
    val mood: Int?,
    val body: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)

@Entity(
    tableName = "daily_activity",
    indices = [Index(value = ["dateKey"], unique = true)],
)
data class DailyActivityEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val dateKey: String,
    val totalSteps: Long,
    val distanceMeters: Double,
    val estimatedCalories: Double,
    val activeMinutes: Int,
    val stepGoal: Int,
    val dataSource: ActivityDataSource,
    val lastSyncedAtEpochMillis: Long,
)

@Entity(tableName = "activity_settings")
data class ActivitySettingsEntity(
    @PrimaryKey
    val id: Int = 1,
    val dailyStepGoal: Int = 8_000,
    val preferredDataSource: PreferredActivitySource = PreferredActivitySource.AUTOMATIC,
    val automaticSyncEnabled: Boolean = false,
    val sensorLastCumulativeSteps: Long? = null,
    val sensorLastDateKey: String? = null,
    val sensorBootCount: Int? = null,
)

@Entity(
    tableName = "activity_hourly",
    primaryKeys = ["dateKey", "hourStartEpochMillis"],
    foreignKeys = [
        ForeignKey(
            entity = DailyActivityEntity::class,
            parentColumns = ["dateKey"],
            childColumns = ["dateKey"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("dateKey")],
)
data class HourlyActivityEntity(
    val dateKey: String,
    val hourStartEpochMillis: Long,
    val steps: Long,
)

@Entity(
    tableName = "finance_categories",
    indices = [
        Index(value = ["name", "transactionType"], unique = true),
        Index(value = ["transactionType", "sortOrder"]),
    ],
)
data class FinanceCategoryEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val iconName: String,
    val colorHex: String,
    val sortOrder: Int,
    val transactionType: FinanceTransactionType,
    val isCustom: Boolean,
)

@Entity(
    tableName = "finance_transactions",
    foreignKeys = [
        ForeignKey(
            entity = FinanceCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("dateTimeEpochMillis"),
        Index("categoryId"),
        Index(value = ["type", "dateTimeEpochMillis"]),
        Index(value = ["dedupeKey"], unique = true),
    ],
)
data class FinanceTransactionEntity(
    @PrimaryKey
    val id: String,
    val amountMinor: Long,
    val type: FinanceTransactionType,
    val categoryId: String?,
    val merchant: String,
    val dateTimeEpochMillis: Long,
    val paymentMethod: String,
    val isRecurring: Boolean,
    val note: String,
    @ColumnInfo(defaultValue = "MANUAL")
    val source: FinanceTransactionSource = FinanceTransactionSource.MANUAL,
    /** Bank reference or a hash of the statement line; unique so a line is only ever imported once. */
    val dedupeKey: String? = null,
    val customTitle: String? = null,
    @ColumnInfo(defaultValue = "0")
    val hiddenFromTotals: Boolean = false,
    val bankName: String? = null,
    val accountLast4: String? = null,
    val vpa: String? = null,
    val referenceNumber: String? = null,
    val narration: String? = null,
    val balanceAfterMinor: Long? = null,
    val statementFile: String? = null,
    val statementRowNumber: Int? = null,
    val statementLine: String? = null,
)

@Entity(
    tableName = "finance_budgets",
    foreignKeys = [
        ForeignKey(
            entity = FinanceCategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["categoryId", "monthKey"], unique = true),
        Index("monthKey"),
    ],
)
data class FinanceBudgetEntity(
    @PrimaryKey
    val id: String,
    val categoryId: String,
    val monthKey: String,
    val limitMinor: Long,
    val warningPercent: Int,
)
