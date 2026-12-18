package com.momentum.app.data.sms

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.momentum.app.domain.repository.BankSmsRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Imports the last 90 days of bank SMS in the background, so the screen never waits on it. */
@HiltWorker
class SmsImportWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: BankSmsRepository,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result = try {
        val added = repository.importInbox()
        Log.i(TAG, "Imported $added bank payments from SMS.")
        Result.success()
    } catch (exception: SecurityException) {
        Log.w(TAG, "SMS permission was withdrawn before the import ran.", exception)
        Result.success()
    } catch (exception: Exception) {
        Log.e(TAG, "Bank SMS import failed.", exception)
        Result.failure()
    }

    private companion object {
        const val TAG = "MomentumSms"
    }
}

@Singleton
class SmsImportScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun importNow() {
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SmsImportWorker>().build(),
        )
    }

    private companion object {
        const val WORK_NAME = "bank-sms-import"
    }
}
