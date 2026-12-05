package com.momentum.app.domain.model

import java.time.Instant
import java.time.LocalDate

enum class ActivityDataSource {
    HEALTH_CONNECT,
    PHONE_SENSOR,
}

enum class PreferredActivitySource {
    AUTOMATIC,
    HEALTH_CONNECT,
    PHONE_SENSOR,
}

enum class HealthConnectAvailability {
    AVAILABLE,
    NOT_INSTALLED,
    UPDATE_REQUIRED,
}

object ActivityHealthPermissions {
    const val READ_STEPS = "android.permission.health.READ_STEPS"
    const val READ_IN_BACKGROUND = "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"
}

data class ActivitySettings(
    val dailyStepGoal: Int = 8_000,
    val preferredDataSource: PreferredActivitySource = PreferredActivitySource.AUTOMATIC,
    val automaticSyncEnabled: Boolean = false,
)

data class DailyActivity(
    val date: LocalDate,
    val totalSteps: Long,
    val distanceMeters: Double,
    val estimatedCalories: Double,
    val activeMinutes: Int,
    val stepGoal: Int,
    val dataSource: ActivityDataSource,
    val lastSyncedAt: Instant,
)

data class HourlyActivity(
    val date: LocalDate,
    val hourStart: Instant,
    val steps: Long,
)

data class StepCountAggregate(
    val date: LocalDate,
    val totalSteps: Long,
    val hourlySteps: List<HourlyActivity>,
)

data class SensorStepReading(
    val cumulativeSteps: Long,
    val observedAt: Instant,
    val date: LocalDate,
    val bootDate: LocalDate,
    val bootCount: Int?,
    val hourStart: Instant,
)

data class ActivityCapabilities(
    val healthConnectAvailability: HealthConnectAvailability,
    val canReadHealthConnectSteps: Boolean,
    val canReadHealthConnectInBackground: Boolean,
    val healthConnectBackgroundReadAvailable: Boolean,
    val hasStepCounterSensor: Boolean,
    val hasActivityRecognitionPermission: Boolean,
)
