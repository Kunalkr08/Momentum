package com.momentum.app.domain.alarm

import com.momentum.app.domain.model.AlarmEndRule
import com.momentum.app.domain.model.AlarmRecurrence
import com.momentum.app.domain.model.AlarmRule
import com.momentum.app.domain.model.RepeatUnit
import com.momentum.app.domain.model.WeekOrdinal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurrenceCalculatorTest {
    private val utc = ZoneId.of("UTC")
    private val nine = LocalTime.of(9, 0)

    private fun rule(
        recurrence: AlarmRecurrence,
        start: LocalDate = LocalDate.of(2026, 12, 14),
        end: AlarmEndRule = AlarmEndRule.Never,
        time: LocalTime = nine,
    ) = AlarmRule(time, recurrence, start, end)

    private fun at(date: LocalDate, hour: Int = 8, minute: Int = 0, zone: ZoneId = utc) =
        ZonedDateTime.of(date, LocalTime.of(hour, minute), zone)

    private fun dates(rule: AlarmRule, from: ZonedDateTime, count: Int) =
        RecurrenceCalculator.nextOccurrences(rule, from, count).map { it.toLocalDate() }

    private fun d(year: Int, month: Int, day: Int) = LocalDate.of(year, month, day)

    @Test
    fun `monthly on day 1 rings on the first of every month for a year`() {
        val result = dates(rule(AlarmRecurrence.Monthly.OnDay(1)), at(d(2026, 12, 14)), 12)

        assertEquals((1..12).map { d(2027, it, 1) }, result)
    }

    @Test
    fun `monthly on day 1 rings today when the time is still ahead`() {
        val start = d(2027, 1, 1)
        val result = RecurrenceCalculator.nextOccurrence(rule(AlarmRecurrence.Monthly.OnDay(1), start), at(start, 8, 59))

        assertEquals(at(start, 9, 0), result)
    }

    @Test
    fun `next occurrence is strictly after now`() {
        val start = d(2027, 1, 1)
        val result = RecurrenceCalculator.nextOccurrence(rule(AlarmRecurrence.Monthly.OnDay(1), start), at(start, 9, 0))

        assertEquals(at(d(2027, 2, 1), 9, 0), result)
    }

    @Test
    fun `monthly on day 31 rings on the last day of February and April`() {
        val result = dates(rule(AlarmRecurrence.Monthly.OnDay(31), d(2027, 1, 1)), at(d(2027, 1, 1)), 5)

        assertEquals(listOf(d(2027, 1, 31), d(2027, 2, 28), d(2027, 3, 31), d(2027, 4, 30), d(2027, 5, 31)), result)
    }

    @Test
    fun `monthly on day 30 uses February 29 in a leap year`() {
        val result = dates(rule(AlarmRecurrence.Monthly.OnDay(30), d(2028, 1, 1)), at(d(2028, 1, 1)), 3)

        assertEquals(listOf(d(2028, 1, 30), d(2028, 2, 29), d(2028, 3, 30)), result)
    }

    @Test
    fun `monthly on the last day follows each month's length`() {
        val result = dates(
            rule(AlarmRecurrence.Monthly.OnDay(AlarmRecurrence.Monthly.LAST_DAY), d(2027, 12, 1)),
            at(d(2027, 12, 1)),
            4,
        )

        assertEquals(listOf(d(2027, 12, 31), d(2028, 1, 31), d(2028, 2, 29), d(2028, 3, 31)), result)
    }

    @Test
    fun `monthly on the first Monday`() {
        val result = dates(
            rule(AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.FIRST, DayOfWeek.MONDAY), d(2026, 12, 14)),
            at(d(2026, 12, 14)),
            4,
        )

        assertEquals(listOf(d(2027, 1, 4), d(2027, 2, 1), d(2027, 3, 1), d(2027, 4, 5)), result)
    }

    @Test
    fun `monthly on the last Friday`() {
        val result = dates(
            rule(AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.LAST, DayOfWeek.FRIDAY), d(2027, 1, 1)),
            at(d(2027, 1, 1)),
            4,
        )

        assertEquals(listOf(d(2027, 1, 29), d(2027, 2, 26), d(2027, 3, 26), d(2027, 4, 30)), result)
    }

    @Test
    fun `monthly on the third Wednesday`() {
        val result = dates(
            rule(AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.THIRD, DayOfWeek.WEDNESDAY), d(2027, 1, 1)),
            at(d(2027, 1, 1)),
            2,
        )

        assertEquals(listOf(d(2027, 1, 20), d(2027, 2, 17)), result)
    }

    @Test
    fun `every 3 months on the 1st starts with the first matching month`() {
        val custom = AlarmRecurrence.Custom(3, RepeatUnit.MONTHS, monthly = AlarmRecurrence.Monthly.OnDay(1))
        val result = dates(rule(custom, d(2026, 12, 14)), at(d(2026, 12, 14)), 4)

        assertEquals(listOf(d(2027, 1, 1), d(2027, 4, 1), d(2027, 7, 1), d(2027, 10, 1)), result)
    }

    @Test
    fun `every 3 months on the first Monday matches the design example`() {
        val custom = AlarmRecurrence.Custom(
            3,
            RepeatUnit.MONTHS,
            monthly = AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.FIRST, DayOfWeek.MONDAY),
        )
        val result = dates(rule(custom, d(2026, 12, 14)), at(d(2026, 12, 14)), 3)

        assertEquals(listOf(d(2027, 1, 4), d(2027, 4, 5), d(2027, 7, 5)), result)
    }

    @Test
    fun `every 3 months keeps its cadence when asked far in the future`() {
        val custom = AlarmRecurrence.Custom(3, RepeatUnit.MONTHS, monthly = AlarmRecurrence.Monthly.OnDay(1))
        val result = dates(rule(custom, d(2026, 12, 14)), at(d(2030, 2, 10)), 2)

        assertEquals(listOf(d(2030, 4, 1), d(2030, 7, 1)), result)
    }

    @Test
    fun `weekly on several days rings in day order`() {
        val weekly = AlarmRecurrence.Weekly(setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        // 16 Dec 2026 is a Wednesday; 9:00 has passed, so the first ring is Friday.
        val result = dates(rule(weekly, d(2026, 12, 14)), at(d(2026, 12, 16), 10), 5)

        assertEquals(listOf(d(2026, 12, 18), d(2026, 12, 21), d(2026, 12, 23), d(2026, 12, 25), d(2026, 12, 28)), result)
    }

    @Test
    fun `every 2 weeks on Tuesday and Thursday`() {
        val custom = AlarmRecurrence.Custom(2, RepeatUnit.WEEKS, daysOfWeek = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY))
        // Start Monday 14 Dec 2026.
        val result = dates(rule(custom, d(2026, 12, 14)), at(d(2026, 12, 14)), 4)

        assertEquals(listOf(d(2026, 12, 15), d(2026, 12, 17), d(2026, 12, 29), d(2026, 12, 31)), result)
    }

    @Test
    fun `every 3 days counts from the start date`() {
        val custom = AlarmRecurrence.Custom(3, RepeatUnit.DAYS)
        val result = dates(rule(custom, d(2026, 12, 14)), at(d(2026, 12, 20), 10), 3)

        assertEquals(listOf(d(2026, 12, 23), d(2026, 12, 26), d(2026, 12, 29)), result)
    }

    @Test
    fun `daily rings every day`() {
        val result = dates(rule(AlarmRecurrence.Daily), at(d(2026, 12, 30), 10), 3)

        assertEquals(listOf(d(2026, 12, 31), d(2027, 1, 1), d(2027, 1, 2)), result)
    }

    @Test
    fun `yearly on Feb 29 rings on Feb 28 in common years and Feb 29 in leap years`() {
        val result = dates(rule(AlarmRecurrence.Yearly(Month.FEBRUARY, 29), d(2026, 12, 14)), at(d(2026, 12, 14)), 3)

        assertEquals(listOf(d(2027, 2, 28), d(2028, 2, 29), d(2029, 2, 28)), result)
    }

    @Test
    fun `yearly on 15 March`() {
        val result = dates(rule(AlarmRecurrence.Yearly(Month.MARCH, 15), d(2026, 12, 14)), at(d(2026, 12, 14)), 2)

        assertEquals(listOf(d(2027, 3, 15), d(2028, 3, 15)), result)
    }

    @Test
    fun `once rings only on its date`() {
        val once = rule(AlarmRecurrence.Once(d(2027, 1, 1)))

        assertEquals(listOf(d(2027, 1, 1)), dates(once, at(d(2026, 12, 14)), 3))
        assertNull(RecurrenceCalculator.nextOccurrence(once, at(d(2027, 1, 1), 9, 1)))
    }

    @Test
    fun `after N times stops after the Nth ring counted from the start`() {
        val monthly = rule(AlarmRecurrence.Monthly.OnDay(1), d(2027, 1, 1), AlarmEndRule.AfterCount(3))

        assertEquals(listOf(d(2027, 1, 1), d(2027, 2, 1), d(2027, 3, 1)), dates(monthly, at(d(2027, 1, 1)), 10))
        // Two rings have already happened, so only one is left.
        assertEquals(listOf(d(2027, 3, 1)), dates(monthly, at(d(2027, 2, 2)), 10))
        assertNull(RecurrenceCalculator.nextOccurrence(monthly, at(d(2027, 3, 1), 10)))
    }

    @Test
    fun `on date end rule includes the end date itself`() {
        val monthly = rule(AlarmRecurrence.Monthly.OnDay(1), d(2027, 1, 1), AlarmEndRule.OnDate(d(2027, 4, 1)))

        assertEquals(
            listOf(d(2027, 1, 1), d(2027, 2, 1), d(2027, 3, 1), d(2027, 4, 1)),
            dates(monthly, at(d(2027, 1, 1)), 10),
        )
    }

    @Test
    fun `on date end rule before the first ring means it never rings`() {
        val monthly = rule(AlarmRecurrence.Monthly.OnDay(1), d(2026, 12, 14), AlarmEndRule.OnDate(d(2026, 12, 31)))

        assertTrue(dates(monthly, at(d(2026, 12, 14)), 3).isEmpty())
    }

    @Test
    fun `keeps local wall-clock time across a DST change`() {
        val newYork = ZoneId.of("America/New_York")
        // US DST starts Sun 14 Mar 2027 at 2:00.
        val daily = rule(AlarmRecurrence.Daily, d(2027, 3, 12))
        val result = RecurrenceCalculator.nextOccurrences(daily, at(d(2027, 3, 12), 8, 0, newYork), 4)

        assertEquals(List(4) { LocalTime.of(9, 0) }, result.map { it.toLocalTime() })
        assertEquals(listOf(d(2027, 3, 12), d(2027, 3, 13), d(2027, 3, 14), d(2027, 3, 15)), result.map { it.toLocalDate() })
        assertEquals(-5 * 3600, result[1].offset.totalSeconds)
        assertEquals(-4 * 3600, result[2].offset.totalSeconds)
    }

    @Test
    fun `a time in the DST gap moves forward instead of being skipped`() {
        val newYork = ZoneId.of("America/New_York")
        val daily = rule(AlarmRecurrence.Daily, d(2027, 3, 13), time = LocalTime.of(2, 30))
        val result = RecurrenceCalculator.nextOccurrences(daily, at(d(2027, 3, 13), 3, 0, newYork), 2)

        assertEquals(ZonedDateTime.of(d(2027, 3, 14), LocalTime.of(3, 30), newYork), result[0])
        assertEquals(ZonedDateTime.of(d(2027, 3, 15), LocalTime.of(2, 30), newYork), result[1])
    }

    @Test
    fun `fast forward far into the future stays correct for daily alarms`() {
        val result = dates(rule(AlarmRecurrence.Daily, d(2000, 1, 1)), at(d(2026, 12, 14), 10), 2)

        assertEquals(listOf(d(2026, 12, 15), d(2026, 12, 16)), result)
    }
}
