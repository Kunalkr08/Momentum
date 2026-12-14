package com.momentum.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey
    val id: String,
    val hour: Int,
    val minute: Int,
    val label: String,
    val description: String,
    val enabled: Boolean,
    /** [com.momentum.app.data.local.AlarmRuleCodec]-encoded recurrence. */
    val recurrence: String,
    /** [com.momentum.app.data.local.AlarmRuleCodec]-encoded end rule. */
    val endRule: String,
    val sound: String,
    val snoozeMinutes: Int,
    val remindDayBefore: Boolean,
    val startDateKey: String,
    val createdAtEpochMillis: Long,
    /** When a snoozed ring is due, so a snooze survives a reboot. */
    val snoozedUntilEpochMillis: Long?,
    /** Snoozes used in the current ring; reset by a dismiss or the next regular ring. */
    @ColumnInfo(defaultValue = "0")
    val snoozeCount: Int = 0,
)
