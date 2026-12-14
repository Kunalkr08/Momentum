package com.momentum.app.core.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import com.momentum.app.MainActivity
import com.momentum.app.domain.alarm.RecurrenceCalculator
import com.momentum.app.domain.alarm.SnoozePolicy
import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.repository.AlarmRepository
import com.momentum.app.domain.repository.AlarmScheduler
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules each alarm's next ring with [AlarmManager.setAlarmClock], which wakes the device exactly,
 * survives Doze and shows the alarm icon in the status bar. Only the next ring is ever registered;
 * [AlarmReceiver] schedules the one after when it fires.
 */
@Singleton
class AndroidAlarmScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: AlarmRepository,
) : AlarmScheduler {
    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override fun schedule(alarm: Alarm) {
        cancel(alarm.id)
        if (!alarm.enabled) return
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val nextRing = RecurrenceCalculator.nextOccurrence(alarm.rule, now)
        val snoozedUntil = SnoozePolicy.triggerAt(alarm.snoozedUntilEpochMillis, now.toInstant().toEpochMilli())
        val triggerAt = snoozedUntil ?: nextRing?.toInstant()?.toEpochMilli() ?: return

        val fire = broadcast(alarm.id, AlarmReceiver.ACTION_FIRE)
        if (AlarmPermissions.canScheduleExactAlarms(context)) {
            try {
                alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(triggerAt, showAlarmsIntent()), fire)
            } catch (exception: SecurityException) {
                Log.w(TAG, "Exact alarm permission was revoked; falling back to an inexact alarm.", exception)
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, fire)
            }
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, fire)
        }

        if (alarm.remindDayBefore && nextRing != null) {
            val remindAt = nextRing.minusDays(1).toInstant()
            if (remindAt.isAfter(Instant.now())) {
                val remind = broadcast(alarm.id, AlarmReceiver.ACTION_REMIND)
                val millis = remindAt.toEpochMilli()
                if (AlarmPermissions.canScheduleExactAlarms(context)) {
                    try {
                        alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, remind)
                    } catch (exception: SecurityException) {
                        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, remind)
                    }
                } else {
                    alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, remind)
                }
            }
        }
    }

    override fun cancel(alarmId: String) {
        alarmManager.cancel(broadcast(alarmId, AlarmReceiver.ACTION_FIRE))
        alarmManager.cancel(broadcast(alarmId, AlarmReceiver.ACTION_REMIND))
    }

    /** Re-registers every enabled alarm, e.g. after a reboot, a clock or time-zone change, or an app update. */
    override suspend fun rescheduleAll() {
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        repository.getEnabledAlarms().forEach { alarm ->
            val snoozePending =
                SnoozePolicy.triggerAt(alarm.snoozedUntilEpochMillis, now.toInstant().toEpochMilli()) != null
            if (!snoozePending && RecurrenceCalculator.nextOccurrence(alarm.rule, now) == null) {
                // A one-off alarm whose time passed while the device was off, or a repeat that has ended.
                repository.setEnabled(alarm.id, false)
                cancel(alarm.id)
            } else {
                schedule(alarm)
            }
        }
    }

    private fun broadcast(alarmId: String, action: String): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(action)
            .setData("momentum://alarms/$alarmId/${action.substringAfterLast('.')}".toUri())
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun showAlarmsIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        REQUEST_SHOW_ALARMS,
        Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_SHOW_ALARMS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        private const val TAG = "MomentumAlarm"
        private const val REQUEST_SHOW_ALARMS = 4_100
    }
}
