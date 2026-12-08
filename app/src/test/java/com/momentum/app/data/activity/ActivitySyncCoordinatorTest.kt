package com.momentum.app.data.activity

import com.momentum.app.domain.model.ActivityDataSource
import com.momentum.app.domain.model.ActivitySettings
import com.momentum.app.domain.model.DailyActivity
import com.momentum.app.domain.model.HealthConnectAvailability
import com.momentum.app.domain.model.HourlyActivity
import com.momentum.app.domain.model.PreferredActivitySource
import com.momentum.app.domain.model.SensorStepReading
import com.momentum.app.domain.model.StepCountAggregate
import com.momentum.app.domain.repository.ActivityPermissionChecker
import com.momentum.app.domain.repository.ActivityRepository
import com.momentum.app.domain.repository.HealthConnectStepsSource
import com.momentum.app.domain.repository.StepCounterSource
import com.momentum.app.domain.usecase.ReadActivityCapabilities
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivitySyncCoordinatorTest {
    @Test
    fun `Health Connect is selected and phone sensor is not combined`() = runBlocking {
        val today = LocalDate.now()
        val healthConnect = FakeHealthConnect(
            aggregates = listOf(StepCountAggregate(today, 3_000L, emptyList())),
        )
        val sensor = FakeStepCounter(isAvailable = true)
        val repository = FakeActivityRepository()
        val coordinator = coordinator(repository, healthConnect, sensor, sensorPermission = true)

        val result = coordinator.synchronize()

        assertEquals(ActivityDataSource.HEALTH_CONNECT, result.source)
        assertEquals(1, healthConnect.readCount)
        assertEquals(0, sensor.observeCount)
        assertEquals(3_000L, repository.activities.getValue(today).totalSteps)
    }

    @Test
    fun `revoked Health Connect access falls back to the permitted phone sensor`() = runBlocking {
        val healthConnect = FakeHealthConnect(hasReadPermission = false)
        val sensor = FakeStepCounter(isAvailable = true)
        val repository = FakeActivityRepository()
        val coordinator = coordinator(repository, healthConnect, sensor, sensorPermission = true)

        val result = coordinator.synchronize()

        assertEquals(ActivityDataSource.PHONE_SENSOR, result.source)
        assertEquals(0, healthConnect.readCount)
        assertTrue(repository.activities.isEmpty())
    }

    @Test
    fun `background sync requires explicit Health Connect background permission`() = runBlocking {
        val healthConnect = FakeHealthConnect(hasBackgroundPermission = false)
        val sensor = FakeStepCounter(isAvailable = true)
        val repository = FakeActivityRepository(
            settings = ActivitySettings(
                automaticSyncEnabled = true,
                preferredDataSource = PreferredActivitySource.AUTOMATIC,
            ),
        )
        val coordinator = coordinator(repository, healthConnect, sensor, sensorPermission = true)

        val result = coordinator.synchronize(background = true)

        assertEquals(null, result.source)
        assertEquals(0, healthConnect.readCount)
        assertTrue(repository.activities.isEmpty())
    }

    private fun coordinator(
        repository: FakeActivityRepository,
        healthConnect: FakeHealthConnect,
        sensor: FakeStepCounter,
        sensorPermission: Boolean,
    ) = ActivitySyncCoordinator(
        activityRepository = repository,
        healthConnect = healthConnect,
        stepCounter = sensor,
        readCapabilities = ReadActivityCapabilities(
            healthConnect,
            sensor,
            FakePermissionChecker(sensorPermission),
        ),
    )

    private class FakeActivityRepository(
        private var settings: ActivitySettings = ActivitySettings(),
    ) : ActivityRepository {
        val activities = mutableMapOf<LocalDate, DailyActivity>()

        override fun observeActivity(date: LocalDate): Flow<DailyActivity?> = emptyFlow()
        override fun observeActivityRange(from: LocalDate, through: LocalDate): Flow<List<DailyActivity>> =
            emptyFlow()
        override fun observeHourlyActivity(date: LocalDate): Flow<List<HourlyActivity>> = emptyFlow()
        override fun observeSettings(): Flow<ActivitySettings> = emptyFlow()
        override suspend fun getSettings(): ActivitySettings = settings
        override suspend fun updateSettings(settings: ActivitySettings) {
            this.settings = settings
        }

        override suspend fun saveHealthConnectDay(
            date: LocalDate,
            totalSteps: Long,
            hourlySteps: List<HourlyActivity>,
            syncedAtEpochMillis: Long,
        ) {
            activities[date] = DailyActivity(
                date = date,
                totalSteps = totalSteps,
                distanceMeters = 0.0,
                estimatedCalories = 0.0,
                activeMinutes = 0,
                stepGoal = settings.dailyStepGoal,
                dataSource = ActivityDataSource.HEALTH_CONNECT,
                lastSyncedAt = java.time.Instant.ofEpochMilli(syncedAtEpochMillis),
            )
        }

        override suspend fun recordSensorReading(reading: SensorStepReading) = Unit
    }

    private class FakeHealthConnect(
        private val availabilityValue: HealthConnectAvailability = HealthConnectAvailability.AVAILABLE,
        private val hasReadPermission: Boolean = true,
        private val hasBackgroundPermission: Boolean = true,
        private val backgroundReadSupported: Boolean = true,
        private val aggregates: List<StepCountAggregate> = emptyList(),
    ) : HealthConnectStepsSource {
        var readCount = 0
            private set

        override suspend fun availability() = availabilityValue
        override suspend fun hasReadPermission() = hasReadPermission
        override suspend fun hasBackgroundReadPermission() = hasBackgroundPermission
        override suspend fun supportsBackgroundRead() = backgroundReadSupported

        override suspend fun readAggregates(from: LocalDate, through: LocalDate): List<StepCountAggregate> {
            readCount++
            return aggregates
        }
    }

    private class FakeStepCounter(
        override val isAvailable: Boolean,
    ) : StepCounterSource {
        var observeCount = 0
            private set

        override fun observeReadings(): Flow<SensorStepReading> {
            observeCount++
            return emptyFlow()
        }
    }

    private class FakePermissionChecker(
        private val hasPermission: Boolean,
    ) : ActivityPermissionChecker {
        override fun hasActivityRecognitionPermission() = hasPermission
    }
}
