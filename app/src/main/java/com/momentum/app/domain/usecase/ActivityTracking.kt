package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.ActivityDataSource
import com.momentum.app.domain.model.ActivitySettings
import com.momentum.app.domain.model.PreferredActivitySource
import com.momentum.app.domain.model.SensorStepReading
import javax.inject.Inject

data class SensorStepCheckpoint(
    val cumulativeSteps: Long,
    val dateKey: String,
    val bootCount: Int?,
)

data class SensorStepDelta(
    val steps: Long,
    val checkpoint: SensorStepCheckpoint,
)

class CalculateSensorStepDelta @Inject constructor() {
    operator fun invoke(
        reading: SensorStepReading,
        previous: SensorStepCheckpoint?,
    ): SensorStepDelta {
        require(reading.cumulativeSteps >= 0L) { "Sensor step count cannot be negative." }
        val dateKey = reading.date.toString()
        val sameDayAndBoot = previous != null &&
            previous.dateKey == dateKey &&
            reading.cumulativeSteps >= previous.cumulativeSteps &&
            (previous.bootCount == null || reading.bootCount == null || previous.bootCount == reading.bootCount)

        val steps = when {
            sameDayAndBoot ->
                reading.cumulativeSteps - requireNotNull(previous).cumulativeSteps
            reading.bootDate == reading.date -> reading.cumulativeSteps
            else -> 0L
        }
        return SensorStepDelta(
            steps = steps,
            checkpoint = SensorStepCheckpoint(
                cumulativeSteps = reading.cumulativeSteps,
                dateKey = dateKey,
                bootCount = reading.bootCount,
            ),
        )
    }
}

object ActivitySourceSelector {
    fun select(
        settings: ActivitySettings,
        healthConnectReady: Boolean,
        sensorReady: Boolean,
    ): ActivityDataSource? = when (settings.preferredDataSource) {
        PreferredActivitySource.AUTOMATIC -> when {
            healthConnectReady -> ActivityDataSource.HEALTH_CONNECT
            sensorReady -> ActivityDataSource.PHONE_SENSOR
            else -> null
        }
        PreferredActivitySource.HEALTH_CONNECT -> when {
            healthConnectReady -> ActivityDataSource.HEALTH_CONNECT
            sensorReady -> ActivityDataSource.PHONE_SENSOR
            else -> null
        }
        PreferredActivitySource.PHONE_SENSOR -> when {
            sensorReady -> ActivityDataSource.PHONE_SENSOR
            healthConnectReady -> ActivityDataSource.HEALTH_CONNECT
            else -> null
        }
    }
}

data class EstimatedActivityMetrics(
    val distanceMeters: Double,
    val calories: Double,
    val activeMinutes: Int,
)

object EstimateActivityMetrics {
    fun fromSteps(steps: Long): EstimatedActivityMetrics {
        require(steps >= 0L) { "Step count cannot be negative." }
        return EstimatedActivityMetrics(
            distanceMeters = steps * 0.75,
            calories = steps * 0.04,
            activeMinutes = (steps / 100L).coerceAtMost(24 * 60L).toInt(),
        )
    }
}
