package com.momentum.app.core.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import com.momentum.app.data.local.dao.HabitDao
import com.momentum.app.data.local.dao.HabitLogDao
import com.momentum.app.data.local.dao.ReminderDao
import com.momentum.app.data.local.toDomain
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitLogStatus
import com.momentum.app.domain.model.HabitStatus
import java.time.Instant
import java.time.ZoneId
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var reminderDao: ReminderDao
    @Inject lateinit var habitDao: HabitDao
    @Inject lateinit var habitLogDao: HabitLogDao
    @Inject lateinit var scheduler: ReminderAlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.data?.lastPathSegment ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val reminder = reminderDao.getById(reminderId)?.toDomain() ?: return@launch
                val habit = habitDao.getById(reminder.habitId)?.toDomain()
                if (habit == null || habit.status != HabitStatus.ACTIVE || !reminder.enabled) {
                    scheduler.cancel(reminderId)
                    return@launch
                }

                val today = Instant.now().atZone(ZoneId.of(habit.timeZoneId)).toLocalDate()
                val log = habitLogDao.get(habit.id, today.toString())
                val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                val weeklyLogs = if (habit.frequency == HabitFrequency.WEEKLY) {
                    habitLogDao.getRange(habit.id, weekStart.toString(), today.toString())
                } else {
                    emptyList()
                }
                val weeklyTargetReached = habit.frequency == HabitFrequency.WEEKLY &&
                    weeklyLogs.count {
                        it.status == HabitLogStatus.COMPLETED || it.status == HabitLogStatus.SKIPPED
                    } >= habit.targetCountPerWeek
                if (
                    !weeklyTargetReached &&
                    log?.status != HabitLogStatus.COMPLETED &&
                    log?.status != HabitLogStatus.SKIPPED
                ) {
                    ReminderNotifications.show(context, reminder.id, habit)
                }
                val nextCheck = if (weeklyTargetReached) {
                    weekStart.plusWeeks(1).atStartOfDay(ZoneId.of(habit.timeZoneId)).toInstant().minusMillis(1)
                } else {
                    Instant.now()
                }
                scheduler.schedule(reminder, habit, nextCheck)
            } catch (exception: Exception) {
                Log.e(TAG, "Could not deliver habit reminder $reminderId.", exception)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "MomentumReminder"
    }
}

@AndroidEntryPoint
class ReminderRescheduleReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: ReminderAlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                scheduler.rescheduleEnabledReminders()
            } catch (exception: Exception) {
                Log.e(TAG, "Could not restore habit reminders.", exception)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private const val TAG = "MomentumReminder"
    }
}
