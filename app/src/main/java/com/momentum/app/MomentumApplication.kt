package com.momentum.app

import android.app.Application
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.momentum.app.core.alarm.AlarmNotifications
import com.momentum.app.core.notification.ReminderAlarmScheduler
import com.momentum.app.domain.repository.AlarmScheduler
import com.momentum.app.core.notification.ReminderNotifications
import com.momentum.app.data.activity.ActivitySyncScheduler
import com.momentum.app.data.sync.SyncScheduler
import com.momentum.app.data.vault.sync.VaultSyncScheduler
import com.momentum.app.domain.repository.AccountRepository
import com.momentum.app.domain.repository.ActivityRepository
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class MomentumApplication : Application(), Configuration.Provider {
    @Inject lateinit var reminderScheduler: ReminderAlarmScheduler
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var activitySyncScheduler: ActivitySyncScheduler
    @Inject lateinit var activityRepository: ActivityRepository
    @Inject lateinit var accountRepository: AccountRepository
    @Inject lateinit var syncScheduler: SyncScheduler
    @Inject lateinit var vaultSyncScheduler: VaultSyncScheduler
    @Inject lateinit var alarmScheduler: AlarmScheduler

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        ReminderNotifications.createChannel(this)
        AlarmNotifications.createChannels(this)
        syncScheduler.ensurePeriodicSync()
        vaultSyncScheduler.ensurePeriodic()
        vaultSyncScheduler.enqueueNow()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                accountRepository.restoreSession()
                syncScheduler.enqueueNow()
            } catch (exception: Exception) {
                Log.w("MomentumSync", "Could not restore the remote session at startup.", exception)
            }
            try {
                reminderScheduler.rescheduleEnabledReminders()
            } catch (exception: Exception) {
                Log.e("MomentumReminder", "Could not restore reminders at startup.", exception)
            }
            try {
                alarmScheduler.rescheduleAll()
            } catch (exception: Exception) {
                Log.e("MomentumAlarm", "Could not restore scheduled alarms at startup.", exception)
            }
            try {
                activitySyncScheduler.setEnabled(activityRepository.getSettings().automaticSyncEnabled)
            } catch (exception: SQLiteException) {
                Log.e("MomentumActivity", "Could not restore activity sync schedule.", exception)
            } catch (exception: IllegalStateException) {
                Log.e("MomentumActivity", "Could not restore activity sync schedule.", exception)
            }
        }
    }
}
