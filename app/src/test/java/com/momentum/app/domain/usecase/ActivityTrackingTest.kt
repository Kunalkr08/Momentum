package com.momentum.app.domain.usecase

import com.momentum.app.domain.model.ActivityDataSource
import com.momentum.app.domain.model.ActivitySettings
import com.momentum.app.domain.model.HealthConnectAvailability
import com.momentum.app.domain.model.PreferredActivitySource
import com.momentum.app.domain.model.SensorStepReading
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivityTrackingTest {
    private val deltaCalculator = CalculateSensorStepDelta()
    private val date = LocalDate.parse("2026-12-05")

    @Test
    fun `sensor cumulative count adds only the new steps`() {
        val update = deltaCalculator(
            reading(cumulativeSteps = 1_420L),
            SensorStepCheckpoint(1_400L, date.toString(), 12),
        )

        assertEquals(20L, update.steps)
    }

    @Test
    fun `reboot and counter reset establish a new baseline without negative steps`() {
        val rebooted = deltaCalculator(
            reading(cumulativeSteps = 15L, bootCount = 13),
            SensorStepCheckpoint(20_000L, date.toString(), 12),
        )

        assertEquals(15L, rebooted.steps)

        val reset = deltaCalculator(
            reading(cumulativeSteps = 10L),
            SensorStepCheckpoint(20_000L, date.toString(), 12),
        )
        assertEquals(10L, reset.steps)
    }

    @Test
    fun `sensor day change establishes a baseline without attributing overnight steps`() {
        val update = deltaCalculator(
            reading(cumulativeSteps = 15_000L, bootDate = date.minusDays(1)),
            SensorStepCheckpoint(14_000L, date.minusDays(1).toString(), 12),
        )

        assertEquals(0L, update.steps)
        assertEquals(15_000L, update.checkpoint.cumulativeSteps)
    }

    @Test
    fun `first sensor reading after reboot before today establishes zero baseline`() {
        val update = deltaCalculator(
            reading(cumulativeSteps = 1_420L, bootDate = date.minusDays(1)),
            previous = null,
        )

        assertEquals(0L, update.steps)
    }

    @Test
    fun `automatic source selection prefers Health Connect and never combines sources`() {
        assertEquals(
            ActivityDataSource.HEALTH_CONNECT,
            ActivitySourceSelector.select(
                ActivitySettings(),
                healthConnectReady = true,
                sensorReady = true,
            ),
        )
        assertEquals(
            ActivityDataSource.PHONE_SENSOR,
            ActivitySourceSelector.select(
                ActivitySettings(),
                healthConnectReady = false,
                sensorReady = true,
            ),
        )
        assertEquals(
            ActivityDataSource.HEALTH_CONNECT,
            ActivitySourceSelector.select(
                ActivitySettings(preferredDataSource = PreferredActivitySource.PHONE_SENSOR),
                healthConnectReady = true,
                sensorReady = false,
            ),
        )
    }

    @Test
    fun `step-derived metrics are marked as estimated by their value model`() {
        val metrics = EstimateActivityMetrics.fromSteps(10_000L)

        assertEquals(7_500.0, metrics.distanceMeters, 0.0)
        assertEquals(400.0, metrics.calories, 0.0)
        assertEquals(100, metrics.activeMinutes)
    }

    private fun reading(
        cumulativeSteps: Long,
        bootDate: LocalDate = date,
        bootCount: Int? = 12,
    ) = SensorStepReading(
        cumulativeSteps = cumulativeSteps,
        observedAt = Instant.parse("2026-12-05T05:30:00Z"),
        date = date,
        bootDate = bootDate,
        bootCount = bootCount,
        hourStart = Instant.parse("2026-12-05T05:00:00Z"),
    )
}
