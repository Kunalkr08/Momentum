package com.momentum.app.domain.model

data class Reminder(
    val id: String,
    val habitId: String,
    val timeMinutes: Int,
    val daysOfWeekMask: Int = 0,
    val enabled: Boolean = true,
)
