package com.momentum.app.core.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.momentum.app.data.local.dao.HabitDao
import com.momentum.app.data.local.dao.ReminderDao
import com.momentum.app.data.local.toDomain
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.Reminder
import com.momentum.app.domain.repository.ReminderScheduler
import com.momentum.app.domain.usecase.ReminderScheduleCalculator
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ReminderAlarmScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val reminderDao: ReminderDao,
    private val habitDao: HabitDao,
) : ReminderScheduler {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(reminder: Reminder, habit: Habit, now: Instant) {
        cancel(reminder.id)
        val triggerAtMillis = ReminderScheduleCalculator.nextTriggerEpochMillis(reminder, habit, now) ?: return
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            triggerAtMillis,
            pendingIntent(reminder.id),
        )
    }

    override fun cancel(reminderId: String) {
        alarmManager.cancel(pendingIntent(reminderId))
    }

    suspend fun rescheduleEnabledReminders() {
        reminderDao.getEnabled().forEach { entity ->
            val reminder = entity.toDomain()
            val habit = habitDao.getById(reminder.habitId)?.toDomain()
            if (habit == null) {
                cancel(reminder.id)
            } else {
                schedule(reminder, habit)
            }
        }
    }

    private fun pendingIntent(reminderId: String): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
            .setAction(ACTION_DELIVER_REMINDER)
            .setData(Uri.parse("momentum://reminders/$reminderId"))
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val ACTION_DELIVER_REMINDER = "com.momentum.app.action.DELIVER_REMINDER"
        const val EXTRA_REMINDER_ID = "com.momentum.app.extra.REMINDER_ID"
    }
}
