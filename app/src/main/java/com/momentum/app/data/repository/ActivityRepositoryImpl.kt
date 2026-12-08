package com.momentum.app.data.repository

import androidx.room.withTransaction
import com.momentum.app.data.local.MomentumDatabase
import com.momentum.app.data.local.dao.ActivityDao
import com.momentum.app.data.local.entity.ActivitySettingsEntity
import com.momentum.app.data.local.toDomain
import com.momentum.app.data.local.toEntity
import com.momentum.app.data.sync.SyncScheduler
import com.momentum.app.domain.model.ActivityDataSource
import com.momentum.app.domain.model.ActivitySettings
import com.momentum.app.domain.model.DailyActivity
import com.momentum.app.domain.model.HourlyActivity
import com.momentum.app.domain.model.SensorStepReading
import com.momentum.app.domain.repository.ActivityRepository
import com.momentum.app.domain.usecase.CalculateSensorStepDelta
import com.momentum.app.domain.usecase.EstimateActivityMetrics
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ActivityRepositoryImpl @Inject constructor(
    private val database: MomentumDatabase,
    private val dao: ActivityDao,
    private val calculateSensorStepDelta: CalculateSensorStepDelta,
    private val syncScheduler: SyncScheduler,
) : ActivityRepository {
    override fun observeActivity(date: LocalDate): Flow<DailyActivity?> =
        dao.observeActivity(date.toString()).map { it?.toDomain() }

    override fun observeActivityRange(from: LocalDate, through: LocalDate): Flow<List<DailyActivity>> {
        require(!through.isBefore(from)) { "The activity range end must not precede its start." }
        return dao.observeRange(from.toString(), through.toString()).map { rows ->
            rows.map { it.toDomain() }
        }
    }

    override fun observeHourlyActivity(date: LocalDate): Flow<List<HourlyActivity>> =
        dao.observeHourly(date.toString()).map { rows -> rows.map { it.toDomain() } }

    override fun observeSettings(): Flow<ActivitySettings> = dao.observeSettings().map {
        it?.toDomain() ?: ActivitySettings()
    }

    override suspend fun getSettings(): ActivitySettings = database.withTransaction {
        val stored = dao.getSettings()
        if (stored != null) {
            stored.toDomain()
        } else {
            val defaults = ActivitySettings()
            dao.upsertSettings(defaults.toEntity())
            defaults
        }
    }

    override suspend fun updateSettings(settings: ActivitySettings) {
        require(settings.dailyStepGoal in MIN_STEP_GOAL..MAX_STEP_GOAL) {
            "Daily step goal must be between $MIN_STEP_GOAL and $MAX_STEP_GOAL."
        }
        database.withTransaction {
            val previous = dao.getSettings()
            dao.upsertSettings(settings.toEntity(previous))
            dao.updateStepGoal(LocalDate.now().toString(), settings.dailyStepGoal)
        }
        syncScheduler.enqueueNow()
    }

    override suspend fun saveHealthConnectDay(
        date: LocalDate,
        totalSteps: Long,
        hourlySteps: List<HourlyActivity>,
        syncedAtEpochMillis: Long,
    ) {
        require(totalSteps >= 0L) { "Step count cannot be negative." }
        require(hourlySteps.all { it.date == date && it.steps >= 0L }) {
            "Hourly steps must be non-negative and belong to the requested date."
        }

        database.withTransaction {
            val settings = settingsEntity()
            val existing = dao.getActivity(date.toString())
            val recordedAt = Instant.ofEpochMilli(syncedAtEpochMillis)
            val metrics = EstimateActivityMetrics.fromSteps(totalSteps)
            val activity = DailyActivity(
                date = date,
                totalSteps = totalSteps,
                distanceMeters = metrics.distanceMeters,
                estimatedCalories = metrics.calories,
                activeMinutes = metrics.activeMinutes,
                stepGoal = existing?.stepGoal ?: settings.dailyStepGoal,
                dataSource = ActivityDataSource.HEALTH_CONNECT,
                lastSyncedAt = recordedAt,
            )
            dao.upsertActivity(activity.toEntity(existing?.id ?: 0L))
            dao.deleteHourly(date.toString())
            if (hourlySteps.isNotEmpty()) dao.upsertHourly(hourlySteps.map { it.toEntity() })
        }
        syncScheduler.enqueueNow()
    }

    override suspend fun recordSensorReading(reading: SensorStepReading) {
        require(reading.cumulativeSteps >= 0L) { "Sensor step count cannot be negative." }
        require(reading.hourStart <= reading.observedAt) {
            "Sensor hour bucket cannot start after the observation."
        }
        database.withTransaction {
            val settings = settingsEntity()
            val previous = settings.sensorLastCumulativeSteps?.let { cumulative ->
                com.momentum.app.domain.usecase.SensorStepCheckpoint(
                    cumulativeSteps = cumulative,
                    dateKey = settings.sensorLastDateKey.orEmpty(),
                    bootCount = settings.sensorBootCount,
                )
            }
            val delta = calculateSensorStepDelta(reading, previous)
            val dateKey = reading.date.toString()
            val existing = dao.getActivity(dateKey)
            val isSameSource = existing?.dataSource == ActivityDataSource.PHONE_SENSOR
            val steps = (if (isSameSource) existing.totalSteps else 0L) + delta.steps
            val metrics = EstimateActivityMetrics.fromSteps(steps)
            val activity = DailyActivity(
                date = reading.date,
                totalSteps = steps,
                distanceMeters = metrics.distanceMeters,
                estimatedCalories = metrics.calories,
                activeMinutes = metrics.activeMinutes,
                stepGoal = settings.dailyStepGoal,
                dataSource = ActivityDataSource.PHONE_SENSOR,
                lastSyncedAt = reading.observedAt,
            )
            val entity = activity.toEntity(existing?.id ?: 0L)
            dao.upsertActivity(entity)

            val currentHour = reading.hourStart.toEpochMilli()
            val hourSteps = if (isSameSource) {
                dao.getHourly(dateKey)
                    .firstOrNull { it.hourStartEpochMillis == currentHour }
                    ?.steps
                    ?: 0L
            } else {
                0L
            }
            if (!isSameSource) dao.deleteHourly(dateKey)
            dao.upsertHourly(
                listOf(
                    HourlyActivity(
                        date = reading.date,
                        hourStart = reading.hourStart,
                        steps = hourSteps + delta.steps,
                    ).toEntity(),
                ),
            )
            dao.upsertSettings(
                settings.copy(
                    sensorLastCumulativeSteps = delta.checkpoint.cumulativeSteps,
                    sensorLastDateKey = delta.checkpoint.dateKey,
                    sensorBootCount = delta.checkpoint.bootCount,
                ),
            )
        }
        syncScheduler.enqueueNow()
    }

    private suspend fun settingsEntity(): ActivitySettingsEntity {
        val existing = dao.getSettings()
        if (existing != null) return existing
        val defaults = ActivitySettings().toEntity()
        dao.upsertSettings(defaults)
        return defaults
    }

    private companion object {
        const val MIN_STEP_GOAL = 100
        const val MAX_STEP_GOAL = 100_000
    }
}
