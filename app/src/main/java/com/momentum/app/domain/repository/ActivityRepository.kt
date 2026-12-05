package com.momentum.app.domain.repository

import com.momentum.app.domain.model.ActivitySettings
import com.momentum.app.domain.model.DailyActivity
import com.momentum.app.domain.model.HourlyActivity
import com.momentum.app.domain.model.SensorStepReading
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

interface ActivityRepository {
    fun observeActivity(date: LocalDate): Flow<DailyActivity?>
    fun observeActivityRange(from: LocalDate, through: LocalDate): Flow<List<DailyActivity>>
    fun observeHourlyActivity(date: LocalDate): Flow<List<HourlyActivity>>
    fun observeSettings(): Flow<ActivitySettings>
    suspend fun getSettings(): ActivitySettings
    suspend fun updateSettings(settings: ActivitySettings)
    suspend fun saveHealthConnectDay(
        date: LocalDate,
        totalSteps: Long,
        hourlySteps: List<HourlyActivity>,
        syncedAtEpochMillis: Long,
    )
    suspend fun recordSensorReading(reading: SensorStepReading)
}

interface HealthConnectStepsSource {
    suspend fun availability(): com.momentum.app.domain.model.HealthConnectAvailability
    suspend fun hasReadPermission(): Boolean
    suspend fun hasBackgroundReadPermission(): Boolean
    suspend fun supportsBackgroundRead(): Boolean
    suspend fun readAggregates(
        from: LocalDate,
        through: LocalDate,
    ): List<com.momentum.app.domain.model.StepCountAggregate>
}

interface StepCounterSource {
    val isAvailable: Boolean
    fun observeReadings(): Flow<SensorStepReading>
}

interface ActivityPermissionChecker {
    fun hasActivityRecognitionPermission(): Boolean
}
