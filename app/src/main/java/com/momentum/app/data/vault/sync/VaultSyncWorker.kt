package com.momentum.app.data.vault.sync

import android.content.Context
import android.util.Log
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.momentum.app.data.vault.VaultDao
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException
import retrofit2.HttpException

/** What the worker should tell WorkManager after a sync attempt. */
enum class VaultSyncOutcome { DONE, RETRY }

/** Network trouble and server errors are retried; anything else would fail again, so it stops. */
fun vaultSyncOutcomeFor(error: Throwable?): VaultSyncOutcome = when (error) {
    null -> VaultSyncOutcome.DONE
    is IOException -> VaultSyncOutcome.RETRY
    is HttpException -> if (error.code() >= 500 || error.code() == 408 || error.code() == 429) {
        VaultSyncOutcome.RETRY
    } else {
        VaultSyncOutcome.DONE
    }
    else -> VaultSyncOutcome.DONE
}

/** A short, safe message for the sync status line. */
fun vaultSyncErrorMessage(error: Throwable): String = when (error) {
    is IOException -> "Couldn't reach Momentum. Will retry."
    is HttpException -> when (error.code()) {
        401, 403 -> "Sign in again to sync passwords."
        in 500..599 -> "Momentum is unavailable. Will retry."
        else -> "Sync failed (${error.code()})."
    }
    else -> "Sync failed."
}

@HiltWorker
class VaultSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val engine: VaultSyncEngine,
    private val dao: VaultDao,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val error = try {
            val result = engine.sync()
            Log.i(TAG, "Vault sync finished: $result")
            null
        } catch (exception: Exception) {
            Log.w(TAG, "Vault sync failed (attempt ${runAttemptCount + 1}).", exception)
            exception
        }
        if (error != null) {
            val state = dao.syncState()
            dao.saveSyncState(
                (state ?: com.momentum.app.data.vault.VaultSyncStateEntity()).copy(lastError = vaultSyncErrorMessage(error)),
            )
        }
        return when (vaultSyncOutcomeFor(error)) {
            VaultSyncOutcome.DONE -> Result.success()
            VaultSyncOutcome.RETRY -> Result.retry()
        }
    }

    private companion object {
        const val TAG = "MomentumVaultSync"
    }
}
