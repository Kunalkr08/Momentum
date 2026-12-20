package com.momentum.app.data.local

import com.momentum.app.domain.model.AlarmEndRule
import com.momentum.app.domain.model.AlarmRecurrence
import com.momentum.app.domain.model.RepeatUnit
import com.momentum.app.domain.model.WeekOrdinal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Test

class AlarmRuleCodecTest {
    @Test
    fun `every recurrence round-trips`() {
        val recurrences = listOf(
            AlarmRecurrence.Once(LocalDate.of(2027, 1, 1)),
            AlarmRecurrence.Daily,
            AlarmRecurrence.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)),
            AlarmRecurrence.Weekly(emptySet()),
            AlarmRecurrence.Monthly.OnDay(1),
            AlarmRecurrence.Monthly.OnDay(AlarmRecurrence.Monthly.LAST_DAY),
            AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.LAST, DayOfWeek.FRIDAY),
            AlarmRecurrence.Yearly(Month.FEBRUARY, 29),
            AlarmRecurrence.Custom(3, RepeatUnit.MONTHS, monthly = AlarmRecurrence.Monthly.OnWeekday(WeekOrdinal.FIRST, DayOfWeek.MONDAY)),
            AlarmRecurrence.Custom(2, RepeatUnit.WEEKS, daysOfWeek = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)),
            AlarmRecurrence.Custom(5, RepeatUnit.DAYS),
        )
        recurrences.forEach { recurrence ->
            assertEquals(recurrence, AlarmRuleCodec.decodeRecurrence(AlarmRuleCodec.encode(recurrence)))
        }
    }

    @Test
    fun `every end rule round-trips`() {
        listOf(AlarmEndRule.Never, AlarmEndRule.OnDate(LocalDate.of(2027, 6, 1)), AlarmEndRule.AfterCount(12)).forEach {
            assertEquals(it, AlarmRuleCodec.decodeEndRule(AlarmRuleCodec.encode(it)))
        }
    }

    @Test
    fun `encoding is stable`() {
        assertEquals("type=MONTHLY;monthDay=1", AlarmRuleCodec.encode(AlarmRecurrence.Monthly.OnDay(1)))
    }
}
