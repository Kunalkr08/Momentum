package com.momentum.app.domain.repository

import com.momentum.app.domain.model.Alarm
import kotlinx.coroutines.flow.Flow

interface AlarmRepository {
    fun observeAlarms(): Flow<List<Alarm>>
    fun observeAlarm(id: String): Flow<Alarm?>
    suspend fun getAlarm(id: String): Alarm?
    suspend fun getEnabledAlarms(): List<Alarm>

    /** Inserts or replaces the alarm and clears any pending snooze. */
    suspend fun saveAlarm(alarm: Alarm)
    suspend fun setEnabled(id: String, enabled: Boolean)
    /** Sets when a snoozed ring is due (null: not snoozed) and how many snoozes this ring has used. */
    suspend fun setSnooze(id: String, epochMillis: Long?, snoozeCount: Int)
    suspend fun deleteAlarm(id: String)
}

/** Registers alarms with the system so they ring even when the app is closed. */
interface AlarmScheduler {
    /** Schedules the alarm's next ring (or its snooze), its day-before reminder, or cancels both if it is off. */
    fun schedule(alarm: Alarm)
    fun cancel(alarmId: String)
    suspend fun rescheduleAll()
}
