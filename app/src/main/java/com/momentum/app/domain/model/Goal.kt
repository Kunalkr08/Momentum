package com.momentum.app.domain.model

enum class GoalStatus {
    ACTIVE,
    COMPLETED,
    PAUSED,
    ARCHIVED,
}

data class Goal(
    val id: String,
    val title: String,
    val description: String = "",
    val startDateKey: String,
    val targetDateKey: String? = null,
    val status: GoalStatus = GoalStatus.ACTIVE,
    val linkedHabitIds: Set<String> = emptySet(),
    val milestones: List<GoalMilestone> = emptyList(),
)

data class GoalMilestone(
    val id: String,
    val goalId: String,
    val title: String,
    val targetValue: Double? = null,
    val completedAtEpochMillis: Long? = null,
)
