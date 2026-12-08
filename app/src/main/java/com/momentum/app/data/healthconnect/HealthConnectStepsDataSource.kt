package com.momentum.app.data.healthconnect

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.momentum.app.domain.model.HealthConnectAvailability
import com.momentum.app.domain.model.ActivityHealthPermissions
import com.momentum.app.domain.model.HourlyActivity
import com.momentum.app.domain.model.StepCountAggregate
import com.momentum.app.domain.repository.HealthConnectStepsSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.Period
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HealthConnectStepsDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : HealthConnectStepsSource {
    override suspend fun availability(): HealthConnectAvailability =
        when (HealthConnectClient.getSdkStatus(context, PROVIDER_PACKAGE)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED ->
                HealthConnectAvailability.UPDATE_REQUIRED
            else -> HealthConnectAvailability.NOT_INSTALLED
        }

    override suspend fun hasReadPermission(): Boolean {
        val client = availableClientOrNull() ?: return false
        return STEPS_READ_PERMISSION in client.permissionController.getGrantedPermissions()
    }

    override suspend fun hasBackgroundReadPermission(): Boolean {
        if (!supportsBackgroundRead()) return false
        val client = availableClientOrNull() ?: return false
        return ActivityHealthPermissions.READ_IN_BACKGROUND in
            client.permissionController.getGrantedPermissions()
    }

    override suspend fun supportsBackgroundRead(): Boolean {
        val client = availableClientOrNull() ?: return false
        return client.features.getFeatureStatus(
            HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND,
        ) == HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
    }

    override suspend fun readAggregates(
        from: LocalDate,
        through: LocalDate,
    ): List<StepCountAggregate> {
        require(!through.isBefore(from)) { "The activity range end must not precede its start." }
        val client = requireNotNull(availableClientOrNull()) {
            "Health Connect is not available on this device."
        }
        check(hasReadPermission()) { "Health Connect step permission has not been granted." }

        val zone = ZoneId.systemDefault()
        val range = TimeRangeFilter.between(
            from.atStartOfDay(),
            through.plusDays(1).atStartOfDay(),
        )
        val daily = client.aggregateGroupByPeriod(
            AggregateGroupByPeriodRequest(
                metrics = setOf(StepsRecord.COUNT_TOTAL),
                timeRangeFilter = range,
                timeRangeSlicer = Period.ofDays(1),
            ),
        )
        val today = LocalDate.now(zone)
        val hourlyByDate = if (today in from..through) {
            val todayStart = today.atStartOfDay(zone).toInstant()
            val tomorrowStart = today.plusDays(1).atStartOfDay(zone).toInstant()
            client.aggregateGroupByDuration(
                AggregateGroupByDurationRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(todayStart, tomorrowStart),
                    timeRangeSlicer = Duration.ofHours(1),
                ),
            ).groupBy { it.startTime.atZone(zone).toLocalDate() }
                .mapValues { (date, groups) ->
                    groups.map { group ->
                        HourlyActivity(
                            date = date,
                            hourStart = group.startTime,
                            steps = group.result[StepsRecord.COUNT_TOTAL] ?: 0L,
                        )
                    }
                }
        } else {
            emptyMap()
        }

        return daily.map { group ->
            val date = group.startTime.toLocalDate()
            StepCountAggregate(
                date = date,
                totalSteps = group.result[StepsRecord.COUNT_TOTAL] ?: 0L,
                hourlySteps = hourlyByDate[date].orEmpty(),
            )
        }
    }

    private fun availableClientOrNull(): HealthConnectClient? =
        if (HealthConnectClient.getSdkStatus(context, PROVIDER_PACKAGE) == HealthConnectClient.SDK_AVAILABLE) {
            HealthConnectClient.getOrCreate(context, PROVIDER_PACKAGE)
        } else {
            null
        }

    companion object {
        const val PROVIDER_PACKAGE = "com.google.android.apps.healthdata"
        const val STEPS_READ_PERMISSION = ActivityHealthPermissions.READ_STEPS
    }
}
