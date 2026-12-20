package com.momentum.app.feature.alarms

import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.model.AlarmRecurrence
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlarmsStateTest {
    private val zone = ZoneId.of("UTC")
    private val now = ZonedDateTime.of(2026, 12, 14, 8, 0, 0, 0, zone)
    private val today = now.toLocalDate()

    private fun alarm(id: String, hour: Int, recurrence: AlarmRecurrence, enabled: Boolean = true) = Alarm(
        id = id,
        hour = hour,
        minute = 0,
        label = id,
        description = "",
        enabled = enabled,
        recurrence = recurrence,
        startDate = today,
    )

    @Test
    fun `next alarm is the soonest enabled one and paused alarms are marked`() {
        val state = AlarmsViewModel.buildState(
            listOf(
                alarm("rent", 9, AlarmRecurrence.Monthly.OnDay(1)),
                alarm("workout", 6, AlarmRecurrence.Weekly(setOf(DayOfWeek.TUESDAY))),
                alarm("gym", 10, AlarmRecurrence.Daily, enabled = false),
            ),
            now,
        )

        assertEquals("workout", state.next?.row?.alarm?.id)
        assertEquals("tomorrow", state.next?.countdown)
        assertEquals(2, state.activeCount)
        assertEquals(1, state.pausedCount)
        assertEquals("Monthly on the 1st", state.rows.first { it.alarm.id == "rent" }.summary)
        assertEquals("Every day · Off", state.rows.first { it.alarm.id == "gym" }.summary)
    }

    @Test
    fun `a pending snooze is the next ring`() {
        val snoozedUntil = now.plusMinutes(10)
        val state = AlarmsViewModel.buildState(
            listOf(alarm("rent", 9, AlarmRecurrence.Daily).copy(snoozedUntilEpochMillis = snoozedUntil.toInstant().toEpochMilli())),
            now,
        )

        assertEquals(snoozedUntil, state.next?.at)
        assertEquals("Every day · Snoozed until 8:10 AM", state.rows.single().summary)
    }

    @Test
    fun `turning an expired one-off alarm back on moves it to its next possible time`() {
        val expired = alarm("call", 7, AlarmRecurrence.Once(LocalDate.of(2026, 12, 1)), enabled = false)

        val revived = AlarmsViewModel.reviveForNextRing(expired, now)

        assertEquals(AlarmRecurrence.Once(today.plusDays(1)), revived?.recurrence)
        assertNull(AlarmsViewModel.reviveForNextRing(alarm("x", 7, AlarmRecurrence.Daily), now))
    }
}
