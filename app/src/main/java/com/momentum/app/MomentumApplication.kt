package com.momentum.app

import android.app.Application
import android.util.Log
import com.momentum.app.core.notification.ReminderAlarmScheduler
import com.momentum.app.core.notification.ReminderNotifications
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class MomentumApplication : Application() {
    @Inject lateinit var reminderScheduler: ReminderAlarmScheduler

    override fun onCreate() {
        super.onCreate()
        ReminderNotifications.createChannel(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                reminderScheduler.rescheduleEnabledReminders()
            } catch (exception: Exception) {
                Log.e("MomentumReminder", "Could not restore reminders at startup.", exception)
            }
        }
    }
}
