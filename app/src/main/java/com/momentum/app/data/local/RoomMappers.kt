package com.momentum.app.data.local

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
import com.momentum.app.domain.model.Category
import com.momentum.app.domain.model.DailyJournal
import com.momentum.app.domain.model.Goal
import com.momentum.app.domain.model.GoalMilestone
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitLog
import com.momentum.app.domain.model.Reminder
import com.momentum.app.domain.model.FinanceBudget
import com.momentum.app.domain.model.FinanceCategory
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.ActivitySettings
import com.momentum.app.domain.model.DailyActivity
import com.momentum.app.domain.model.HourlyActivity
import java.time.Instant
import java.time.LocalDate

fun HabitEntity.toDomain() = Habit(
    id = id,
    name = name,
    description = description,
    categoryId = categoryId,
    iconName = iconName,
    colorHex = colorHex,
    trackingType = trackingType,
    targetValue = targetValue,
    targetUnit = targetUnit,
    frequency = frequency,
    scheduleDaysMask = scheduleDaysMask,
    targetCountPerWeek = targetCountPerWeek,
    restDaysMask = restDaysMask,
    status = status,
    timeZoneId = timeZoneId,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
)

fun Habit.toEntity() = HabitEntity(
    id = id,
    name = name,
    description = description,
    categoryId = categoryId,
    iconName = iconName,
    colorHex = colorHex,
    trackingType = trackingType,
    targetValue = targetValue,
    targetUnit = targetUnit,
    frequency = frequency,
    scheduleDaysMask = scheduleDaysMask,
    targetCountPerWeek = targetCountPerWeek,
    restDaysMask = restDaysMask,
    status = status,
    timeZoneId = timeZoneId,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
)

fun HabitLogEntity.toDomain() = HabitLog(
    habitId = habitId,
    dateKey = dateKey,
    value = value,
    targetValueSnapshot = targetValueSnapshot,
    unitSnapshot = unitSnapshot,
    status = status,
    startTimeMinutes = startTimeMinutes,
    endTimeMinutes = endTimeMinutes,
    note = note,
    recordedAtEpochMillis = recordedAtEpochMillis,
)

fun HabitLog.toEntity() = HabitLogEntity(
    habitId = habitId,
    dateKey = dateKey,
    value = value,
    targetValueSnapshot = targetValueSnapshot,
    unitSnapshot = unitSnapshot,
    status = status,
    startTimeMinutes = startTimeMinutes,
    endTimeMinutes = endTimeMinutes,
    note = note,
    recordedAtEpochMillis = recordedAtEpochMillis,
)

fun CategoryEntity.toDomain() = Category(id, name, iconName, colorHex, sortOrder)
fun Category.toEntity() = CategoryEntity(id, name, iconName, colorHex, sortOrder)

fun GoalWithRelations.toDomain() = Goal(
    id = goal.id,
    title = goal.title,
    description = goal.description,
    startDateKey = goal.startDateKey,
    targetDateKey = goal.targetDateKey,
    status = goal.status,
    linkedHabitIds = habits.mapTo(mutableSetOf()) { it.id },
    milestones = milestones.map(GoalMilestoneEntity::toDomain),
)

fun Goal.toEntity() = GoalEntity(
    id = id,
    title = title,
    description = description,
    startDateKey = startDateKey,
    targetDateKey = targetDateKey,
    status = status,
)

fun GoalMilestone.toEntity() = GoalMilestoneEntity(
    id = id,
    goalId = goalId,
    title = title,
    targetValue = targetValue,
    completedAtEpochMillis = completedAtEpochMillis,
)

fun GoalMilestoneEntity.toDomain() = GoalMilestone(
    id = id,
    goalId = goalId,
    title = title,
    targetValue = targetValue,
    completedAtEpochMillis = completedAtEpochMillis,
)

fun Goal.toHabitLinks() = linkedHabitIds.map { GoalHabitCrossRef(goalId = id, habitId = it) }

fun ReminderEntity.toDomain() = Reminder(id, habitId, timeMinutes, daysOfWeekMask, enabled)
fun Reminder.toEntity() = ReminderEntity(id, habitId, timeMinutes, daysOfWeekMask, enabled)

fun DailyJournalEntity.toDomain() = DailyJournal(dateKey, mood, body, createdAtEpochMillis, updatedAtEpochMillis)
fun DailyJournal.toEntity() = DailyJournalEntity(dateKey, mood, body, createdAtEpochMillis, updatedAtEpochMillis)

fun DailyActivityEntity.toDomain() = DailyActivity(
    date = LocalDate.parse(dateKey),
    totalSteps = totalSteps,
    distanceMeters = distanceMeters,
    estimatedCalories = estimatedCalories,
    activeMinutes = activeMinutes,
    stepGoal = stepGoal,
    dataSource = dataSource,
    lastSyncedAt = Instant.ofEpochMilli(lastSyncedAtEpochMillis),
)

fun DailyActivity.toEntity(id: Long = 0L) = DailyActivityEntity(
    id = id,
    dateKey = date.toString(),
    totalSteps = totalSteps,
    distanceMeters = distanceMeters,
    estimatedCalories = estimatedCalories,
    activeMinutes = activeMinutes,
    stepGoal = stepGoal,
    dataSource = dataSource,
    lastSyncedAtEpochMillis = lastSyncedAt.toEpochMilli(),
)

fun ActivitySettingsEntity.toDomain() = ActivitySettings(
    dailyStepGoal = dailyStepGoal,
    preferredDataSource = preferredDataSource,
    automaticSyncEnabled = automaticSyncEnabled,
)

fun ActivitySettings.toEntity(sensorState: ActivitySettingsEntity? = null) = ActivitySettingsEntity(
    dailyStepGoal = dailyStepGoal,
    preferredDataSource = preferredDataSource,
    automaticSyncEnabled = automaticSyncEnabled,
    sensorLastCumulativeSteps = sensorState?.sensorLastCumulativeSteps,
    sensorLastDateKey = sensorState?.sensorLastDateKey,
    sensorBootCount = sensorState?.sensorBootCount,
)

fun HourlyActivityEntity.toDomain() = HourlyActivity(
    date = LocalDate.parse(dateKey),
    hourStart = Instant.ofEpochMilli(hourStartEpochMillis),
    steps = steps,
)

fun HourlyActivity.toEntity() = HourlyActivityEntity(
    dateKey = date.toString(),
    hourStartEpochMillis = hourStart.toEpochMilli(),
    steps = steps,
)

fun FinanceCategoryEntity.toDomain() = FinanceCategory(
    id = id,
    name = name,
    iconName = iconName,
    colorHex = colorHex,
    sortOrder = sortOrder,
    transactionType = transactionType,
    isCustom = isCustom,
)

fun FinanceCategory.toEntity() = FinanceCategoryEntity(
    id = id,
    name = name,
    iconName = iconName,
    colorHex = colorHex,
    sortOrder = sortOrder,
    transactionType = transactionType,
    isCustom = isCustom,
)

fun FinanceTransactionEntity.toDomain() = FinanceTransaction(
    id = id,
    amountMinor = amountMinor,
    type = type,
    categoryId = categoryId,
    merchant = merchant,
    dateTimeEpochMillis = dateTimeEpochMillis,
    paymentMethod = paymentMethod,
    isRecurring = isRecurring,
    note = note,
    source = source,
    customTitle = customTitle,
    hiddenFromTotals = hiddenFromTotals,
    bankName = bankName,
    accountLast4 = accountLast4,
    vpa = vpa,
    referenceNumber = referenceNumber,
    narration = narration,
    balanceAfterMinor = balanceAfterMinor,
    statementFile = statementFile,
    statementRowNumber = statementRowNumber,
    statementLine = statementLine,
    dedupeKey = dedupeKey,
)

fun FinanceTransaction.toEntity() = FinanceTransactionEntity(
    id = id,
    amountMinor = amountMinor,
    type = type,
    categoryId = categoryId,
    merchant = merchant,
    dateTimeEpochMillis = dateTimeEpochMillis,
    paymentMethod = paymentMethod,
    isRecurring = isRecurring,
    note = note,
    source = source,
    dedupeKey = dedupeKey,
    customTitle = customTitle,
    hiddenFromTotals = hiddenFromTotals,
    bankName = bankName,
    accountLast4 = accountLast4,
    vpa = vpa,
    referenceNumber = referenceNumber,
    narration = narration,
    balanceAfterMinor = balanceAfterMinor,
    statementFile = statementFile,
    statementRowNumber = statementRowNumber,
    statementLine = statementLine,
)

fun FinanceBudgetEntity.toDomain() = FinanceBudget(
    id = id,
    categoryId = categoryId,
    monthKey = monthKey,
    limitMinor = limitMinor,
    warningPercent = warningPercent,
)

fun FinanceBudget.toEntity() = FinanceBudgetEntity(
    id = id,
    categoryId = categoryId,
    monthKey = monthKey,
    limitMinor = limitMinor,
    warningPercent = warningPercent,
)
