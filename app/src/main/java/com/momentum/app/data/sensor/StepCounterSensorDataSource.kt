package com.momentum.app.data.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import android.provider.Settings
import com.momentum.app.domain.model.SensorStepReading
import com.momentum.app.domain.repository.StepCounterSource
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

@Singleton
class StepCounterSensorDataSource @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : StepCounterSource {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val stepCounter = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)

    override val isAvailable: Boolean
        get() = stepCounter != null

    override fun observeReadings(): Flow<SensorStepReading> = callbackFlow {
        val sensor = stepCounter
        if (sensor == null) {
            close(IllegalStateException("This device does not have a step counter sensor."))
            return@callbackFlow
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type != Sensor.TYPE_STEP_COUNTER) return
                val value = event.values.firstOrNull() ?: return
                if (!value.isFinite() || value < 0f) return

                val observedAt = Instant.now()
                val zone = ZoneId.systemDefault()
                val localTime = observedAt.atZone(zone)
                val bootInstant = Instant.ofEpochMilli(
                    System.currentTimeMillis() - SystemClock.elapsedRealtime(),
                )
                val bootCount = try {
                    Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT)
                } catch (_: Settings.SettingNotFoundException) {
                    null
                }
                trySend(
                    SensorStepReading(
                        cumulativeSteps = value.toLong(),
                        observedAt = observedAt,
                        date = localTime.toLocalDate(),
                        bootDate = bootInstant.atZone(zone).toLocalDate(),
                        bootCount = bootCount,
                        hourStart = localTime.truncatedTo(ChronoUnit.HOURS).toInstant(),
                    ),
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        if (!sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) {
            close(IllegalStateException("The step counter sensor could not be registered."))
            return@callbackFlow
        }
        awaitClose { sensorManager.unregisterListener(listener) }
    }.buffer(Channel.CONFLATED)
}
