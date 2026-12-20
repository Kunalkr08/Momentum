package com.momentum.app.data.local

import androidx.room.TypeConverter
import com.momentum.app.domain.model.GoalStatus
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitLogStatus
import com.momentum.app.domain.model.HabitStatus
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.domain.model.FinanceTransactionSource
import com.momentum.app.domain.model.FinanceTransactionType
import com.momentum.app.domain.model.ActivityDataSource
import com.momentum.app.domain.model.PreferredActivitySource

class Converters {
    @TypeConverter
    fun trackingTypeFromString(value: String): HabitTrackingType = HabitTrackingType.valueOf(value)

    @TypeConverter
    fun trackingTypeToString(value: HabitTrackingType): String = value.name

    @TypeConverter
    fun frequencyFromString(value: String): HabitFrequency = HabitFrequency.valueOf(value)

    @TypeConverter
    fun frequencyToString(value: HabitFrequency): String = value.name

    @TypeConverter
    fun habitStatusFromString(value: String): HabitStatus = HabitStatus.valueOf(value)

    @TypeConverter
    fun habitStatusToString(value: HabitStatus): String = value.name

    @TypeConverter
    fun logStatusFromString(value: String): HabitLogStatus = HabitLogStatus.valueOf(value)

    @TypeConverter
    fun logStatusToString(value: HabitLogStatus): String = value.name

    @TypeConverter
    fun goalStatusFromString(value: String): GoalStatus = GoalStatus.valueOf(value)

    @TypeConverter
    fun goalStatusToString(value: GoalStatus): String = value.name

    @TypeConverter
    fun financeTransactionTypeFromString(value: String): FinanceTransactionType =
        FinanceTransactionType.valueOf(value)

    @TypeConverter
    fun financeTransactionTypeToString(value: FinanceTransactionType): String = value.name

    @TypeConverter
    fun financeTransactionSourceFromString(value: String): FinanceTransactionSource =
        FinanceTransactionSource.entries.firstOrNull { it.name == value } ?: FinanceTransactionSource.MANUAL

    @TypeConverter
    fun financeTransactionSourceToString(value: FinanceTransactionSource): String = value.name

    @TypeConverter
    fun activityDataSourceFromString(value: String): ActivityDataSource = ActivityDataSource.valueOf(value)

    @TypeConverter
    fun activityDataSourceToString(value: ActivityDataSource): String = value.name

    @TypeConverter
    fun preferredActivitySourceFromString(value: String): PreferredActivitySource =
        PreferredActivitySource.valueOf(value)

    @TypeConverter
    fun preferredActivitySourceToString(value: PreferredActivitySource): String = value.name
}
