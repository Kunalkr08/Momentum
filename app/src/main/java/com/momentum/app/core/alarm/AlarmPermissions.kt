package com.momentum.app.core.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** What the device currently lets Momentum do for alarms, and where to send the user to fix it. */
data class AlarmPermissionState(
    val notificationsAllowed: Boolean,
    val exactAlarmsAllowed: Boolean,
    val fullScreenAllowed: Boolean,
) {
    val allGranted: Boolean get() = notificationsAllowed && exactAlarmsAllowed && fullScreenAllowed
}

object AlarmPermissions {
    fun state(context: Context) = AlarmPermissionState(
        notificationsAllowed = notificationsAllowed(context),
        exactAlarmsAllowed = canScheduleExactAlarms(context),
        fullScreenAllowed = canUseFullScreenIntent(context),
    )

    /** Android 13+ asks for POST_NOTIFICATIONS at runtime; earlier versions only have the app switch. */
    fun needsNotificationRuntimePermission(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    fun notificationsAllowed(context: Context): Boolean =
        !needsNotificationRuntimePermission(context) && NotificationManagerCompat.from(context).areNotificationsEnabled()

    /**
     * Android 12 and 12L grant SCHEDULE_EXACT_ALARM by default but let the user revoke it. Android 13+
     * grants USE_EXACT_ALARM at install, which this alarm feature declares; the check still runs in case a
     * device or policy withholds it.
     */
    fun canScheduleExactAlarms(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Android 14+ can withhold USE_FULL_SCREEN_INTENT; without it the alarm shows as a heads-up notification. */
    fun canUseFullScreenIntent(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
            context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    fun exactAlarmSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, packageUri(context))
        } else {
            appDetailsIntent(context)
        }

    fun fullScreenSettingsIntent(context: Context): Intent =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, packageUri(context))
        } else {
            appDetailsIntent(context)
        }

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    private fun appDetailsIntent(context: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageUri(context))

    private fun packageUri(context: Context): Uri = Uri.fromParts("package", context.packageName, null)
}
