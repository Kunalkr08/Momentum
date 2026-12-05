package com.momentum.app.domain.model

data class DailyJournal(
    val dateKey: String,
    val mood: Int? = null,
    val body: String = "",
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
)
