package com.momentum.app.domain.model

enum class HabitLogStatus {
    IN_PROGRESS,
    COMPLETED,
    SKIPPED,
}

data class HabitLog(
    val habitId: String,
    val dateKey: String,
    val value: Double,
    val targetValueSnapshot: Double,
    val unitSnapshot: String,
    val status: HabitLogStatus,
    val startTimeMinutes: Int? = null,
    val endTimeMinutes: Int? = null,
    val note: String? = null,
    val recordedAtEpochMillis: Long,
)

enum class DayCompletionState {
    REST,
    NOT_DUE,
    NOT_STARTED,
    IN_PROGRESS,
    COMPLETED,
    SKIPPED,
    MISSED,
}
