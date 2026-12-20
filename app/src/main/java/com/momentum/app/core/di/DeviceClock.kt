package com.momentum.app.core.di

import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * The system clock in whatever time zone the device is set to right now. Unlike
 * [Clock.systemDefaultZone], it follows time-zone changes made while the app is running.
 */
object DeviceClock : Clock() {
    override fun getZone(): ZoneId = ZoneId.systemDefault()

    override fun withZone(zone: ZoneId): Clock = system(zone)

    override fun instant(): Instant = Instant.now()

    override fun millis(): Long = System.currentTimeMillis()
}
