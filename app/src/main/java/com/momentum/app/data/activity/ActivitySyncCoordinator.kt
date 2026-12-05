package com.momentum.app.data.activity

import android.util.Log
import com.momentum.app.domain.model.ActivityDataSource
import com.momentum.app.domain.repository.ActivityRepository
import com.momentum.app.domain.repository.HealthConnectStepsSource
import com.momentum.app.domain.repository.StepCounterSource
import com.momentum.app.domain.usecase.ActivitySourceSelector
import com.momentum.app.domain.usecase.ReadActivityCapabilities
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

data class ActivitySyncOutcome(
    val source: ActivityDataSource?,
    val syncedDays: Int,
)

@Singleton
class ActivitySyncCoordinator @Inject constructor(
    private val activityRepository: ActivityRepository,
    private val healthConnect: HealthConnectStepsSource,
    private val stepCounter: StepCounterSource,
    private val readCapabilities: ReadActivityCapabilities,
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Activity tracking operation failed.", throwable)
    }
    private val applicationScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private var sensorCollection: Job? = null

    suspend fun synchronize(background: Boolean = false): ActivitySyncOutcome {
        val settings = activityRepository.getSettings()
        val capabilities = readCapabilities()
        val source = ActivitySourceSelector.select(
            settings = settings,
            healthConnectReady = capabilities.canReadHealthConnectSteps,
            sensorReady = capabilities.hasStepCounterSensor &&
                capabilities.hasActivityRecognitionPermission,
        )

        if (background && (
                source != ActivityDataSource.HEALTH_CONNECT ||
                    !capabilities.canReadHealthConnectInBackground ||
                    !settings.automaticSyncEnabled
                )
        ) {
            return ActivitySyncOutcome(source = null, syncedDays = 0)
        }

        if (source != ActivityDataSource.HEALTH_CONNECT) {
            return ActivitySyncOutcome(source = source, syncedDays = 0)
        }

        val today = LocalDate.now()
        val aggregates = healthConnect.readAggregates(today.minusDays((HISTORY_DAYS - 1).toLong()), today)
        val syncedAt = System.currentTimeMillis()
        aggregates.forEach { aggregate ->
            activityRepository.saveHealthConnectDay(
                date = aggregate.date,
                totalSteps = aggregate.totalSteps,
                hourlySteps = aggregate.hourlySteps,
                syncedAtEpochMillis = syncedAt,
            )
        }
        return ActivitySyncOutcome(source = source, syncedDays = aggregates.size)
    }

    fun onForeground() {
        applicationScope.launch {
            val outcome = synchronize()
            if (outcome.source == ActivityDataSource.PHONE_SENSOR) {
                startSensorCollection()
            } else {
                stopSensorCollection()
            }
        }
    }

    fun onBackground() {
        stopSensorCollection()
    }

    private fun startSensorCollection() {
        if (sensorCollection?.isActive == true) return
        sensorCollection = applicationScope.launch {
            stepCounter.observeReadings().collect(activityRepository::recordSensorReading)
        }
    }

    private fun stopSensorCollection() {
        sensorCollection?.cancel()
        sensorCollection = null
    }

    companion object {
        private const val TAG = "MomentumActivity"
        private const val HISTORY_DAYS = 30
    }
}
