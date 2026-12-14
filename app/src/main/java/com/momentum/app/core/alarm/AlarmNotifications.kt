package com.momentum.app.core.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.momentum.app.MainActivity
import com.momentum.app.R
import com.momentum.app.domain.alarm.AlarmFormatter
import com.momentum.app.domain.model.Alarm

object AlarmNotifications {
    const val RINGING_CHANNEL_ID = "alarms_ringing"
    const val REMINDER_CHANNEL_ID = "alarms_day_before"
    const val RINGING_NOTIFICATION_ID = 7_301

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                RINGING_CHANNEL_ID,
                context.getString(R.string.alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.alarm_channel_description)
                // The ringing service plays the alarm sound and vibration itself, on the alarm audio stream.
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(
                REMINDER_CHANNEL_ID,
                context.getString(R.string.alarm_reminder_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = context.getString(R.string.alarm_reminder_channel_description) },
        )
    }

    /** The ongoing, high-priority notification that opens [AlarmRingingActivity] full screen. */
    fun ringing(context: Context, alarm: RingingAlarm): Notification {
        val fullScreen = PendingIntent.getActivity(
            context,
            alarm.id.hashCode(),
            AlarmRingingActivity.intent(context, alarm.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = alarm.label.ifBlank { context.getString(R.string.alarm_default_label) }
        val clock = AlarmFormatter.clock(alarm.time)
        val text = alarm.description.ifBlank { clock }
        return NotificationCompat.Builder(context, RINGING_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_momentum)
            .setContentTitle(title)
            .setContentText(text)
            .setSubText(clock)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .addAction(
                0,
                context.getString(R.string.alarm_snooze_minutes, alarm.snoozeMinutes),
                AlarmRingingService.pendingAction(context, AlarmRingingService.ACTION_SNOOZE, alarm.id),
            )
            .addAction(
                0,
                context.getString(R.string.alarm_dismiss),
                AlarmRingingService.pendingAction(context, AlarmRingingService.ACTION_DISMISS, alarm.id),
            )
            .build()
    }

    /** Posts the ringing notification without the service, for when the service may not start. */
    @SuppressLint("MissingPermission") // Checked through AlarmPermissions.notificationsAllowed.
    fun showRingingFallback(context: Context, alarm: RingingAlarm) {
        if (!AlarmPermissions.notificationsAllowed(context)) return
        NotificationManagerCompat.from(context).notify(RINGING_NOTIFICATION_ID, ringing(context, alarm))
    }

    /** "Tomorrow at 9:00 AM" reminder, sent a day before a ring when the alarm asks for it. */
    @SuppressLint("MissingPermission") // Checked through AlarmPermissions.notificationsAllowed.
    fun showDayBefore(context: Context, alarm: Alarm) {
        if (!AlarmPermissions.notificationsAllowed(context)) return
        val open = PendingIntent.getActivity(
            context,
            alarm.id.hashCode(),
            Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_SHOW_ALARMS)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = context.getString(
            R.string.alarm_day_before_title,
            alarm.label.ifBlank { context.getString(R.string.alarm_default_label) },
            AlarmFormatter.clock(alarm.time),
        )
        val text = alarm.description.ifBlank { context.getString(R.string.alarm_day_before_text) }
        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_momentum)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify("alarm-reminder-${alarm.id}", 0, notification)
    }
}
