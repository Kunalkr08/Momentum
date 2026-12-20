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
import org.junit.Test

class AlarmFormatterTest {
    private val start = LocalDate.of(2026, 12, 14)

    @Test
    fun `ordinals`() {
        assertEquals(
            listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "22nd", "23rd", "31st"),
            listOf(1, 2, 3, 4, 11, 12, 13, 21, 22, 23, 31).map(AlarmFormatter::ordinal),
        )
    }

    @Test
    fun `twelve hour clock`() {
        assertEquals("9:00 AM", AlarmFormatter.clock(LocalTime.of(9, 0)))
        assertEquals("12:05 AM", AlarmFormatter.clock(LocalTime.of(0, 5)))
        assertEquals("12:00 PM", AlarmFormatter.clock(LocalTime.of(12, 0)))
        assertEquals("8:30 PM", AlarmFormatter.clock(LocalTime.of(20, 30)))
    }

    @Test
    fun `repeat summaries match the list design`() {
        assertEquals("Monthly on the 1st", AlarmFormatter.repeatSummary(AlarmRecurrence.Monthly.OnDay(1), start))
        assertEquals(
            "Monthly on the last day",
            AlarmFormatter.repeatSummary(AlarmRecurrence.Monthly.OnDay(AlarmRecurrence.Monthly.LAST_DAY), start),
        )
        assertEquals(
            "Monthly on the first Monday",
            AlarmFormatter.repeatSummary(AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.FIRST, DayOfWeek.MONDAY), start),
        )
        assertEquals(
            "Mon – Fri",
            AlarmFormatter.repeatSummary(
                AlarmRecurrence.Weekly(
                    setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                ),
                start,
            ),
        )
        assertEquals("Every Sunday", AlarmFormatter.repeatSummary(AlarmRecurrence.Weekly(setOf(DayOfWeek.SUNDAY)), start))
        assertEquals(
            "Mon, Wed",
            AlarmFormatter.repeatSummary(AlarmRecurrence.Weekly(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.MONDAY)), start),
        )
        assertEquals("Yearly on 15 Mar", AlarmFormatter.repeatSummary(AlarmRecurrence.Yearly(Month.MARCH, 15), start))
        assertEquals("Once on Fri, 1 Jan", AlarmFormatter.repeatSummary(AlarmRecurrence.Once(LocalDate.of(2027, 1, 1)), start))
        assertEquals(
            "Every 3 months on the first Monday",
            AlarmFormatter.repeatSummary(
                AlarmRecurrence.Custom(3, RepeatUnit.MONTHS, monthly = AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.FIRST, DayOfWeek.MONDAY)),
                start,
            ),
        )
        assertEquals("Every 3 days", AlarmFormatter.repeatSummary(AlarmRecurrence.Custom(3, RepeatUnit.DAYS), start))
    }

    @Test
    fun `rule summary adds the end rule`() {
        val rule = AlarmRule(LocalTime.of(9, 0), AlarmRecurrence.Monthly.OnDay(1), start, AlarmEndRule.AfterCount(12))
        assertEquals("Monthly on the 1st, 12 times", AlarmFormatter.ruleSummary(rule))
        assertEquals(
            "Monthly on the 1st, until 1 Jun 2027",
            AlarmFormatter.ruleSummary(rule.copy(endRule = AlarmEndRule.OnDate(LocalDate.of(2027, 6, 1)))),
        )
    }

    @Test
    fun `rule sentences read naturally`() {
        val nine = LocalTime.of(9, 0)
        assertEquals(
            "Rings every month on the 1st at 9:00 AM.",
            AlarmFormatter.ruleSentence(AlarmRule(nine, AlarmRecurrence.Monthly.OnDay(1), start)),
        )
        assertEquals(
            "Rings every weekday at 9:00 AM.",
            AlarmFormatter.ruleSentence(
                AlarmRule(
                    nine,
                    AlarmRecurrence.Weekly(
                        setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY),
                    ),
                    start,
                ),
            ),
        )
        assertEquals(
            "Rings every Monday, Wednesday and Friday at 9:00 AM.",
            AlarmFormatter.ruleSentence(
                AlarmRule(nine, AlarmRecurrence.Weekly(setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)), start),
            ),
        )
        assertEquals(
            "Rings once on Fri, 1 Jan 2027 at 9:00 AM.",
            AlarmFormatter.ruleSentence(AlarmRule(nine, AlarmRecurrence.Once(LocalDate.of(2027, 1, 1)), start)),
        )
        assertEquals(
            "Rings every 3 months on the first Monday at 9:00 AM, 12 times in total.",
            AlarmFormatter.ruleSentence(
                AlarmRule(
                    nine,
                    AlarmRecurrence.Custom(3, RepeatUnit.MONTHS, monthly = AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.FIRST, DayOfWeek.MONDAY)),
                    start,
                    AlarmEndRule.AfterCount(12),
                ),
            ),
        )
    }

    @Test
    fun `time until`() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 12, 14, 8, 0, 0, 0, zone)
        assertEquals("in 18 days", AlarmFormatter.timeUntil(now, ZonedDateTime.of(2027, 1, 1, 9, 0, 0, 0, zone)))
        assertEquals("tomorrow", AlarmFormatter.timeUntil(now, now.plusDays(1).plusHours(1)))
        assertEquals("in 1 h", AlarmFormatter.timeUntil(now, now.plusHours(1)))
        assertEquals("in 3 h 20 min", AlarmFormatter.timeUntil(now, now.plusHours(3).plusMinutes(20)))
        assertEquals("in 1 min", AlarmFormatter.timeUntil(now, now.plusSeconds(30)))
    }
}
