package com.momentum.app.core.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.momentum.app.domain.alarm.AlarmFormatter
import com.momentum.app.domain.alarm.RecurrenceCalculator
import com.momentum.app.domain.repository.AlarmRepository
import com.momentum.app.domain.repository.AlarmScheduler
import dagger.hilt.android.AndroidEntryPoint
import java.time.ZoneId
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Receives an alarm's ring (or its day-before reminder) from [AlarmManager]. */
@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var repository: AlarmRepository
    @Inject lateinit var scheduler: AlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val segments = intent.data?.pathSegments.orEmpty()
        val alarmId = segments.firstOrNull() ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_FIRE -> ring(context, alarmId)
                    ACTION_REMIND -> repository.getAlarm(alarmId)
                        ?.takeIf { it.enabled }
                        ?.let { AlarmNotifications.showDayBefore(context, it) }
                }
            } catch (exception: Exception) {
                Log.e(TAG, "Could not handle alarm $alarmId.", exception)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun ring(context: Context, alarmId: String) {
        val alarm = repository.getAlarm(alarmId)?.takeIf { it.enabled } ?: return
        val ringing = RingingAlarm(
            id = alarm.id,
            label = alarm.label,
            description = alarm.description,
            hour = alarm.hour,
            minute = alarm.minute,
            repeatSummary = AlarmFormatter.repeatSummary(alarm.recurrence, alarm.startDate),
            sound = alarm.sound,
            snoozeMinutes = alarm.snoozeMinutes,
        )
        try {
            ContextCompat.startForegroundService(context, AlarmRingingService.ringIntent(context, ringing))
        } catch (exception: IllegalStateException) {
            // Android 12+ refuses a background foreground-service start when the ring came from an inexact
            // fallback alarm (exact alarms revoked). Still show the alarm, without the looping sound.
            Log.w(TAG, "Could not start the ringing service; showing the alarm notification only.", exception)
            AlarmNotifications.showRingingFallback(context, ringing)
        }

        // Line up the following ring straight away, so it is set even if this one is never answered.
        // After the last ring the alarm stays on until it is dismissed, so it can still be snoozed.
        repository.setSnoozedUntil(alarm.id, null)
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        if (RecurrenceCalculator.nextOccurrence(alarm.rule, now) != null) {
            scheduler.schedule(alarm.copy(snoozedUntilEpochMillis = null))
        }
    }

    companion object {
        const val ACTION_FIRE = "com.momentum.app.action.ALARM_FIRE"
        const val ACTION_REMIND = "com.momentum.app.action.ALARM_REMIND_DAY_BEFORE"
        private const val TAG = "MomentumAlarm"
    }
}

/** Puts alarms back after anything that clears or shifts them in [AlarmManager]. */
@AndroidEntryPoint
class AlarmRescheduleReceiver : BroadcastReceiver() {
    @Inject lateinit var scheduler: AlarmScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in RESCHEDULE_ACTIONS) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                scheduler.rescheduleAll()
            } catch (exception: Exception) {
                Log.e("MomentumAlarm", "Could not restore alarms after ${intent.action}.", exception)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private companion object {
        val RESCHEDULE_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            // AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED (API 31+)
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
