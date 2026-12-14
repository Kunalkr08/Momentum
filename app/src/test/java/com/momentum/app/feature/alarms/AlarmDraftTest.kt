package com.momentum.app.feature.alarms

import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.model.AlarmEndRule
import com.momentum.app.domain.model.AlarmRecurrence
import com.momentum.app.domain.model.RepeatUnit
import com.momentum.app.domain.model.WeekOrdinal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmDraftTest {
    private val zone = ZoneId.of("UTC")
    private val now = ZonedDateTime.of(2026, 12, 14, 8, 0, 0, 0, zone)
    private val today = now.toLocalDate()

    private fun monthlyOnFirst() = AlarmDraft.new(today).copy(
        repeatKind = RepeatKind.MONTHLY,
        monthly = MonthlyChoice(day = 1),
        label = "Pay rent & bills",
        description = "Pay rent, then electricity and Wi-Fi bills.",
    )

    @Test
    fun `monthly on the 1st draft builds the recurrence, summary and next three rings`() {
        val draft = monthlyOnFirst()

        assertEquals(AlarmRecurrence.Monthly.OnDay(1), draft.recurrence)
        assertEquals("Rings every month on the 1st at 9:00 AM.", draft.summary(today))
        assertEquals(
            listOf(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 2, 1), LocalDate.of(2027, 3, 1)),
            draft.upcoming(now).map { it.toLocalDate() },
        )
        assertEquals("First rings Fri, 1 Jan 2027 · in 18 days", draft.firstRingText(now))
        assertTrue(draft.validate(now).isEmpty())
    }

    @Test
    fun `monthly on a weekday`() {
        val draft = monthlyOnFirst().copy(
            monthly = MonthlyChoice(MonthlyMode.ON_WEEKDAY, ordinal = WeekOrdinal.LAST, weekday = DayOfWeek.FRIDAY),
        )

        assertEquals(AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.LAST, DayOfWeek.FRIDAY), draft.recurrence)
        assertEquals("Rings every month on the last Friday at 9:00 AM.", draft.summary(today))
    }

    @Test
    fun `weekly with no days cannot be saved`() {
        val draft = AlarmDraft.new(today).copy(repeatKind = RepeatKind.WEEKLY, weeklyDays = emptySet())

        assertEquals(listOf("Pick at least one day of the week."), draft.validate(now))
    }

    @Test
    fun `a one-off alarm in the past cannot be saved`() {
        val draft = AlarmDraft.new(today).copy(repeatKind = RepeatKind.ONCE, onceDate = today, hour = 7)

        assertEquals(listOf("That time has passed. Pick a time in the future."), draft.validate(now))
        assertNull(draft.firstRingText(now))
    }

    @Test
    fun `an end date before the first ring cannot be saved`() {
        val draft = AlarmDraft.new(today).copy(
            repeatKind = RepeatKind.CUSTOM,
            custom = CustomRepeat(1, RepeatUnit.MONTHS, monthly = MonthlyChoice(day = 1)),
            endRule = AlarmEndRule.OnDate(LocalDate.of(2026, 12, 31)),
        )

        assertEquals(listOf("The end date is before the first ring."), draft.validate(now))
    }

    @Test
    fun `too long a description cannot be saved`() {
        val draft = monthlyOnFirst().copy(description = "x".repeat(Alarm.MAX_DESCRIPTION_LENGTH + 1))

        assertEquals(listOf("Keep the description to 300 characters."), draft.validate(now))
    }

    @Test
    fun `custom every 3 months on the first Monday, 4 times`() {
        val draft = AlarmDraft.new(today).copy(
            repeatKind = RepeatKind.CUSTOM,
            custom = CustomRepeat(
                interval = 3,
                unit = RepeatUnit.MONTHS,
                monthly = MonthlyChoice(MonthlyMode.ON_WEEKDAY, ordinal = WeekOrdinal.FIRST, weekday = DayOfWeek.MONDAY),
            ),
            endRule = AlarmEndRule.AfterCount(4),
        )

        assertEquals("Rings every 3 months on the first Monday at 9:00 AM, 4 times in total.", draft.summary(today))
        assertEquals(
            listOf(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 4, 5), LocalDate.of(2027, 7, 5)),
            draft.upcoming(now).map { it.toLocalDate() },
        )
    }

    @Test
    fun `a one-off alarm ignores a leftover end rule`() {
        val draft = AlarmDraft.new(today).copy(
            repeatKind = RepeatKind.ONCE,
            onceDate = today.plusDays(1),
            endRule = AlarmEndRule.AfterCount(0),
        )

        assertTrue(draft.validate(now).isEmpty())
        assertEquals(AlarmEndRule.Never, draft.toAlarm("new", now).endRule)
    }

    @Test
    fun `saving trims text and keeps the original start date while the schedule is unchanged`() {
        val saved = monthlyOnFirst().copy(label = "  Rent  ").toAlarm("alarm-1", now)
        assertEquals("Rent", saved.label)
        assertEquals(today, saved.startDate)

        val later = today.plusMonths(2)
        val reopened = AlarmDraft.from(saved, later)
        assertEquals(today, reopened.copy(label = "Rent and bills").toAlarm("ignored", now.plusMonths(2)).startDate)
        // Changing the repeat starts the schedule afresh from today.
        assertEquals(
            later,
            reopened.copy(monthly = MonthlyChoice(day = 15)).toAlarm("ignored", now.plusMonths(2)).startDate,
        )
    }

    @Test
    fun `editing an alarm restores every field`() {
        val alarm = Alarm(
            id = "a",
            hour = 20,
            minute = 30,
            label = "Budget",
            description = "Review spending",
            enabled = true,
            recurrence = AlarmRecurrence.Custom(2, RepeatUnit.WEEKS, daysOfWeek = setOf(DayOfWeek.SUNDAY)),
            endRule = AlarmEndRule.AfterCount(6),
            snoozeMinutes = 15,
            remindDayBefore = true,
            startDate = today,
        )

        val draft = AlarmDraft.from(alarm, today)

        assertEquals(RepeatKind.CUSTOM, draft.repeatKind)
        assertEquals(alarm.recurrence, draft.recurrence)
        assertEquals(alarm.copy(createdAtEpochMillis = 0L), draft.toAlarm("ignored", now))
    }
}
