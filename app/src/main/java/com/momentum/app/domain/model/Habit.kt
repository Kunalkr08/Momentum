package com.momentum.app.domain.model

enum class HabitTrackingType {
    BOOLEAN,
    NUMERIC,
    DURATION,
    COUNT,
    TIME_BASED,
}

enum class HabitFrequency {
    DAILY,
    WEEKLY,
}

enum class HabitStatus {
    ACTIVE,
    PAUSED,
    ARCHIVED,
}

data class Habit(
    val id: String,
    val name: String,
    val description: String = "",
    val categoryId: String? = null,
    val iconName: String = "check",
    val colorHex: String = "#A8F0BC",
    val trackingType: HabitTrackingType = HabitTrackingType.BOOLEAN,
    val targetValue: Double = 1.0,
    val targetUnit: String = "",
    val frequency: HabitFrequency = HabitFrequency.DAILY,
    val scheduleDaysMask: Int = 0,
    val targetCountPerWeek: Int = 1,
    val restDaysMask: Int = 0,
    val status: HabitStatus = HabitStatus.ACTIVE,
    val timeZoneId: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)

data class Category(
    val id: String,
    val name: String,
    val iconName: String,
    val colorHex: String,
    val sortOrder: Int = 0,
)
