package com.momentum.app.data.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException
import retrofit2.HttpException

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val coordinator: SyncCoordinator,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result = try {
        coordinator.synchronize()
        Result.success()
    } catch (exception: IOException) {
        Log.w(TAG, "Momentum sync is waiting for a connection.", exception)
        Result.retry()
    } catch (exception: HttpException) {
        if (exception.code() in 500..599) {
            Log.w(TAG, "Momentum backend is unavailable; sync will retry.", exception)
            Result.retry()
        } else {
            Log.w(TAG, "Momentum sync returned HTTP ${exception.code()}.", exception)
            Result.success()
        }
    } catch (exception: Exception) {
        Log.e(TAG, "Momentum sync failed; local data remains available.", exception)
        Result.success()
    }

    private companion object {
        const val TAG = "MomentumSync"
    }
}
