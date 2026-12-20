package com.momentum.app.domain.alarm

import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.model.AlarmRecurrence
import com.momentum.app.domain.repository.AlarmRepository
import com.momentum.app.domain.repository.AlarmScheduler
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Snooze, dismiss and re-ring behaviour, driven through [AlarmActions] with a fake clock and scheduler. */
class SnoozeScenariosTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock = MutableClock(at(2027, 1, 1, 9, 0), zone)
    private val repository = FakeAlarmRepository()
    private val scheduler = FakeScheduler(clock, repository)
    private val actions = AlarmActions(repository, scheduler, clock)

    private val monthlyOnFirst = Alarm(
        id = "rent",
        hour = 9,
        minute = 0,
        label = "Pay rent",
        description = "Transfer to landlord",
        enabled = true,
        recurrence = AlarmRecurrence.Monthly.OnDay(1),
        startDate = LocalDate.of(2026, 12, 14),
    )
    private val oneOff = monthlyOnFirst.copy(id = "once", recurrence = AlarmRecurrence.Once(LocalDate.of(2027, 1, 1)))
    private val daily = monthlyOnFirst.copy(id = "daily", recurrence = AlarmRecurrence.Daily)

    // 1. Snooze once: rings again after the alarm's own snooze length.
    @Test
    fun `snooze rings again after the alarm's snooze minutes`() = runBlocking {
        repository.put(monthlyOnFirst.copy(snoozeMinutes = 7))
        actions.onFired("rent")

        val until = actions.snooze("rent")

        assertEquals(at(2027, 1, 1, 9, 7), until)
        assertEquals(AlarmTrigger(at(2027, 1, 1, 9, 7), isSnooze = true), scheduler.trigger("rent"))
        assertEquals(until, repository.get("rent").snoozedUntilEpochMillis)
    }

    // 2. Repeated snoozes: up to three per ring, each counted from the moment of snoozing.
    @Test
    fun `a ring can be snoozed three times, then only dismissed`() = runBlocking {
        repository.put(monthlyOnFirst)
        assertEquals(3, actions.onFired("rent")!!.snoozesLeft)
        repeat(Alarm.MAX_SNOOZES) { round ->
            val until = actions.snooze("rent")
            assertEquals(clock.millis() + 10 * 60_000L, until)
            assertTrue(scheduler.trigger("rent")!!.isSnooze)
            clock.advance(Duration.ofMinutes(10)) // the snooze fires
            val ringing = actions.onFired("rent")!!
            assertEquals("round $round", Alarm.MAX_SNOOZES - round - 1, ringing.snoozesLeft)
        }

        assertNull(actions.snooze("rent")) // no snoozes left
        assertNull(repository.get("rent").snoozedUntilEpochMillis)
        assertEquals(AlarmTrigger(at(2027, 2, 1, 9, 0), isSnooze = false), scheduler.trigger("rent"))
    }

    @Test
    fun `snooze count is saved with the snooze and resets on dismiss`() = runBlocking {
        repository.put(monthlyOnFirst)
        actions.onFired("rent")
        actions.snooze("rent")
        assertEquals(1, repository.get("rent").snoozeCount) // stored with snoozedUntil, so a reboot keeps it

        clock.advance(Duration.ofMinutes(10))
        assertEquals(2, actions.onFired("rent")!!.snoozesLeft)
        actions.dismiss("rent")
        assertEquals(0, repository.get("rent").snoozeCount)
    }

    @Test
    fun `the next regular ring starts with a full set of snoozes`() = runBlocking {
        repository.put(daily)
        actions.onFired("daily")
        repeat(Alarm.MAX_SNOOZES) {
            actions.snooze("daily")
            clock.advance(Duration.ofMinutes(10))
            actions.onFired("daily")
        }
        assertEquals(0, repository.get("daily").snoozesLeft)

        clock.advance(Duration.ofDays(1)) // next day's regular ring
        assertEquals(Alarm.MAX_SNOOZES, actions.onFired("daily")!!.snoozesLeft)
    }

    // 3. Dismiss a snoozed alarm before it rings again (from the "Snoozed" notification).
    @Test
    fun `dismissing while snoozed drops the snooze and keeps the next regular ring`() = runBlocking {
        repository.put(monthlyOnFirst)
        actions.onFired("rent")
        actions.snooze("rent")
        clock.advance(Duration.ofMinutes(3))

        actions.dismiss("rent")

        assertNull(repository.get("rent").snoozedUntilEpochMillis)
        assertTrue(repository.get("rent").enabled)
        assertEquals(AlarmTrigger(at(2027, 2, 1, 9, 0), isSnooze = false), scheduler.trigger("rent"))
    }

    @Test
    fun `dismissing a snoozed one-off alarm turns it off`() = runBlocking {
        repository.put(oneOff)
        actions.onFired("once")
        actions.snooze("once")

        actions.dismiss("once")

        assertFalse(repository.get("once").enabled)
        assertNull(scheduler.trigger("once"))
    }

    // 4. Snoozing a repeating alarm does not shift or skip its next regular ring.
    @Test
    fun `monthly alarm snoozed on the 1st still rings next on 1 Feb`() = runBlocking {
        repository.put(monthlyOnFirst)
        actions.onFired("rent")
        assertEquals(AlarmTrigger(at(2027, 2, 1, 9, 0), isSnooze = false), scheduler.trigger("rent"))

        actions.snooze("rent")
        assertEquals(AlarmTrigger(at(2027, 1, 1, 9, 10), isSnooze = true), scheduler.trigger("rent"))

        clock.advance(Duration.ofMinutes(10))
        assertNotNull(actions.onFired("rent")) // the snooze rings
        assertNull(repository.get("rent").snoozedUntilEpochMillis)
        assertEquals(AlarmTrigger(at(2027, 2, 1, 9, 0), isSnooze = false), scheduler.trigger("rent"))

        actions.dismiss("rent")
        assertEquals(AlarmTrigger(at(2027, 2, 1, 9, 0), isSnooze = false), scheduler.trigger("rent"))
    }

    @Test
    fun `one-off alarm can be snoozed after its only ring and turns off on dismiss`() = runBlocking {
        repository.put(oneOff)
        assertNotNull(actions.onFired("once"))
        assertTrue(repository.get("once").enabled) // still on, so it can be snoozed
        assertNull(scheduler.trigger("once"))

        actions.snooze("once")
        assertEquals(AlarmTrigger(at(2027, 1, 1, 9, 10), isSnooze = true), scheduler.trigger("once"))

        clock.advance(Duration.ofMinutes(10))
        assertNotNull(actions.onFired("once"))
        actions.dismiss("once")
        assertFalse(repository.get("once").enabled)
        assertNull(scheduler.trigger("once"))
    }

    // 5. A snooze that would run past the next regular ring: the regular ring wins, nothing doubles or is lost.
    @Test
    fun `regular ring comes first when a snooze would run past it`() {
        val now = ZonedDateTime.of(LocalDateTime.of(2027, 1, 2, 8, 30), zone)
        val snoozedPastNextRing = daily.copy(snoozedUntilEpochMillis = at(2027, 1, 2, 9, 30))

        val trigger = SnoozePolicy.nextTrigger(snoozedPastNextRing, now)

        assertEquals(AlarmTrigger(at(2027, 1, 2, 9, 0), isSnooze = false), trigger)
    }

    @Test
    fun `regular ring firing over a pending snooze replaces it`() = runBlocking {
        repository.put(daily.copy(snoozedUntilEpochMillis = at(2027, 1, 1, 9, 30)))
        // 9:00, the regular ring fires while a snooze for 9:30 is still pending.
        assertNotNull(actions.onFired("daily"))

        assertNull(repository.get("daily").snoozedUntilEpochMillis)
        assertEquals(AlarmTrigger(at(2027, 1, 2, 9, 0), isSnooze = false), scheduler.trigger("daily"))
    }

    @Test
    fun `two alarms snoozed together each keep their own ring`() = runBlocking {
        repository.put(monthlyOnFirst)
        repository.put(daily.copy(snoozeMinutes = 5))
        actions.onFired("rent")
        actions.onFired("daily")

        actions.snooze("rent") // the ringing service snoozes the first when the second starts
        actions.snooze("daily")

        assertEquals(AlarmTrigger(at(2027, 1, 1, 9, 10), isSnooze = true), scheduler.trigger("rent"))
        assertEquals(AlarmTrigger(at(2027, 1, 1, 9, 5), isSnooze = true), scheduler.trigger("daily"))
    }

    // 6. Reboot, app restart or clock change while snoozed: the saved snooze is scheduled again.
    @Test
    fun `saved snooze is restored after a reboot`() {
        val snoozed = monthlyOnFirst.copy(snoozedUntilEpochMillis = at(2027, 1, 1, 9, 10))
        val afterReboot = ZonedDateTime.of(LocalDateTime.of(2027, 1, 1, 9, 4), zone)

        assertEquals(AlarmTrigger(at(2027, 1, 1, 9, 10), isSnooze = true), SnoozePolicy.nextTrigger(snoozed, afterReboot))
    }

    @Test
    fun `snooze missed while the phone was off rings late within 15 minutes, else falls back to the schedule`() {
        val snoozed = monthlyOnFirst.copy(snoozedUntilEpochMillis = at(2027, 1, 1, 9, 10))
        val shortlyAfter = ZonedDateTime.of(LocalDateTime.of(2027, 1, 1, 9, 20), zone)
        val muchLater = ZonedDateTime.of(LocalDateTime.of(2027, 1, 1, 11, 0), zone)

        assertEquals(
            AlarmTrigger(shortlyAfter.toInstant().toEpochMilli() + SnoozePolicy.LATE_RING_DELAY_MILLIS, isSnooze = true),
            SnoozePolicy.nextTrigger(snoozed, shortlyAfter),
        )
        assertEquals(AlarmTrigger(at(2027, 2, 1, 9, 0), isSnooze = false), SnoozePolicy.nextTrigger(snoozed, muchLater))
    }

    @Test
    fun `snooze keeps its moment in time across a time-zone change`() {
        val snoozed = monthlyOnFirst.copy(snoozedUntilEpochMillis = at(2027, 1, 1, 9, 10))
        val sameMomentInLondon = Instant.ofEpochMilli(at(2027, 1, 1, 9, 4)).atZone(ZoneId.of("Europe/London"))

        assertEquals(at(2027, 1, 1, 9, 10), SnoozePolicy.nextTrigger(snoozed, sameMomentInLondon)!!.atEpochMillis)
    }

    // 7. Turning off or deleting an alarm while snoozed: nothing rings.
    @Test
    fun `a snooze for an alarm turned off or deleted does not ring`() = runBlocking {
        repository.put(monthlyOnFirst)
        actions.onFired("rent")
        actions.snooze("rent")

        repository.setEnabled("rent", false)
        assertNull(SnoozePolicy.nextTrigger(repository.get("rent"), clock.now()))
        clock.advance(Duration.ofMinutes(10))
        assertNull(actions.onFired("rent"))

        repository.setEnabled("rent", true)
        repository.deleteAlarm("rent")
        assertNull(actions.onFired("rent"))
        assertNull(actions.snooze("rent"))
    }

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(LocalDateTime.of(year, month, day, hour, minute), zone).toInstant().toEpochMilli()
}

private class MutableClock(startMillis: Long, private val zone: ZoneId) : Clock() {
    private var instant: Instant = Instant.ofEpochMilli(startMillis)

    fun advance(duration: Duration) {
        instant = instant.plus(duration)
    }

    fun now(): ZonedDateTime = ZonedDateTime.now(this)

    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = MutableClock(instant.toEpochMilli(), zone)

    override fun instant(): Instant = instant
}

/** Records the one ring each alarm would have registered, the way [AlarmScheduler] picks it. */
private class FakeScheduler(private val clock: MutableClock, private val repository: FakeAlarmRepository) : AlarmScheduler {
    private val triggers = mutableMapOf<String, AlarmTrigger>()

    fun trigger(alarmId: String): AlarmTrigger? = triggers[alarmId]

    override fun schedule(alarm: Alarm) {
        triggers.remove(alarm.id)
        SnoozePolicy.nextTrigger(alarm, clock.now())?.let { triggers[alarm.id] = it }
    }

    override fun cancel(alarmId: String) {
        triggers.remove(alarmId)
    }

    override suspend fun rescheduleAll() {
        repository.getEnabledAlarms().forEach(::schedule)
    }
}

/** In-memory [AlarmRepository] with the same snooze clearing rules as the Room one. */
private class FakeAlarmRepository : AlarmRepository {
    private val alarms = MutableStateFlow<Map<String, Alarm>>(emptyMap())

    fun put(alarm: Alarm) {
        alarms.value = alarms.value + (alarm.id to alarm)
    }

    fun get(id: String): Alarm = alarms.value.getValue(id)

    override fun observeAlarms(): Flow<List<Alarm>> = alarms.map { it.values.toList() }

    override fun observeAlarm(id: String): Flow<Alarm?> = alarms.map { it[id] }

    override suspend fun getAlarm(id: String): Alarm? = alarms.value[id]

    override suspend fun getEnabledAlarms(): List<Alarm> = alarms.value.values.filter { it.enabled }

    override suspend fun saveAlarm(alarm: Alarm) = put(alarm.copy(snoozedUntilEpochMillis = null, snoozeCount = 0))

    override suspend fun setEnabled(id: String, enabled: Boolean) {
        alarms.value[id]?.let { put(it.copy(enabled = enabled, snoozedUntilEpochMillis = null, snoozeCount = 0)) }
    }

    override suspend fun setSnooze(id: String, epochMillis: Long?, snoozeCount: Int) {
        alarms.value[id]?.let { put(it.copy(snoozedUntilEpochMillis = epochMillis, snoozeCount = snoozeCount)) }
    }

    override suspend fun deleteAlarm(id: String) {
        alarms.value = alarms.value - id
    }
}
