package com.momentum.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.momentum.app.data.local.MomentumDatabase
import com.momentum.app.data.sync.SyncScheduler
import com.momentum.app.domain.model.ActivityDataSource
import com.momentum.app.domain.model.SensorStepReading
import com.momentum.app.domain.usecase.CalculateSensorStepDelta
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivityRepositoryInstrumentedTest {
    private lateinit var database: MomentumDatabase
    private lateinit var repository: ActivityRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MomentumDatabase::class.java).build()
        repository = ActivityRepositoryImpl(
            database = database,
            dao = database.activityDao(),
            calculateSensorStepDelta = CalculateSensorStepDelta(),
            syncScheduler = SyncScheduler(context),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun healthConnectUpsertsByDateAndChangingSourcesNeverAddsBothTotals() = runBlocking {
        val date = LocalDate.of(2026, 12, 5)
        repository.saveHealthConnectDay(date, 9_000, emptyList(), 1_000L)
        repository.saveHealthConnectDay(date, 9_500, emptyList(), 2_000L)

        repository.recordSensorReading(
            SensorStepReading(
                cumulativeSteps = 1_200L,
                observedAt = Instant.parse("2026-12-05T05:30:00Z"),
                date = date,
                bootDate = date,
                bootCount = 7,
                hourStart = Instant.parse("2026-12-05T05:00:00Z"),
            ),
        )

        val afterSensorFallback = repository.observeActivityRange(date, date).first()
        assertEquals(1, afterSensorFallback.size)
        assertEquals(1_200L, afterSensorFallback.single().totalSteps)
        assertEquals(ActivityDataSource.PHONE_SENSOR, afterSensorFallback.single().dataSource)

        repository.saveHealthConnectDay(date, 10_000, emptyList(), 3_000L)
        val afterHealthConnectReconnect = repository.observeActivityRange(date, date).first()
        assertEquals(1, afterHealthConnectReconnect.size)
        assertEquals(10_000L, afterHealthConnectReconnect.single().totalSteps)
        assertEquals(ActivityDataSource.HEALTH_CONNECT, afterHealthConnectReconnect.single().dataSource)
        assertNotEquals(11_200L, afterHealthConnectReconnect.single().totalSteps)
    }
}
