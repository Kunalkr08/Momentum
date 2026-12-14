package com.momentum.app.domain.alarm

import com.momentum.app.domain.model.AlarmEndRule
import com.momentum.app.domain.model.AlarmRecurrence
import com.momentum.app.domain.model.AlarmRule
import com.momentum.app.domain.model.RepeatUnit
import com.momentum.app.domain.model.WeekOrdinal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.Year
import java.time.YearMonth
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * Pure, Android-free calculation of when an alarm rings.
 *
 * Occurrences are local dates combined with the alarm's local time in the zone of `from`, so an
 * alarm set for 9:00 keeps ringing at 9:00 across daylight-saving changes. A time that falls in a
 * DST gap moves forward by the length of the gap, as [ZonedDateTime.of] does.
 */
object RecurrenceCalculator {
    private const val MAX_PERIODS = 200_000

    /** The next [count] times the alarm rings strictly after [from], honouring its end rule. */
    fun nextOccurrences(rule: AlarmRule, from: ZonedDateTime, count: Int): List<ZonedDateTime> {
        if (count <= 0) return emptyList()
        val zone = from.zone
        val result = ArrayList<ZonedDateTime>(count)
        occurrenceDates(rule, fastForwardTo = from.toLocalDate()).forEach { date ->
            val occurrence = ZonedDateTime.of(date, rule.time, zone)
            if (occurrence.isAfter(from)) {
                result += occurrence
                if (result.size == count) return result
            }
        }
        return result
    }

    fun nextOccurrence(rule: AlarmRule, from: ZonedDateTime): ZonedDateTime? =
        nextOccurrences(rule, from, 1).firstOrNull()

    /**
     * Every date the alarm rings on, ascending, from its start date and within its end rule.
     * When the end rule does not count occurrences, periods well before [fastForwardTo] are skipped.
     */
    private fun occurrenceDates(rule: AlarmRule, fastForwardTo: LocalDate): Sequence<LocalDate> = sequence {
        val recurrence = rule.recurrence
        val endRule = rule.endRule
        if (recurrence is AlarmRecurrence.Once) {
            val withinEnd = when (endRule) {
                is AlarmEndRule.OnDate -> !recurrence.date.isAfter(endRule.date)
                is AlarmEndRule.AfterCount -> endRule.count >= 1
                AlarmEndRule.Never -> true
            }
            if (withinEnd) yield(recurrence.date)
            return@sequence
        }

        val pattern = Pattern.of(recurrence, rule.startDate)
        val start = rule.startDate
        // The first week/month/year that actually holds a ring anchors "every N": with a start of
        // 14 Dec, "every 3 months on the 1st" rings 1 Jan, 1 Apr, 1 Jul rather than waiting for March.
        val anchor = if (pattern.datesInPeriod(start, 0).any { !it.isBefore(start) }) 0L else 1L
        val firstPeriod = if (endRule is AlarmEndRule.AfterCount || !fastForwardTo.isAfter(start)) {
            0L
        } else {
            ((pattern.periodsBetween(start, fastForwardTo) - anchor) / pattern.interval - 1).coerceAtLeast(0L)
        }
        var emitted = 0
        var period = firstPeriod
        while (period < firstPeriod + MAX_PERIODS) {
            for (date in pattern.datesInPeriod(start, anchor + period * pattern.interval)) {
                if (date.isBefore(start)) continue
                when (endRule) {
                    is AlarmEndRule.OnDate -> if (date.isAfter(endRule.date)) return@sequence
                    is AlarmEndRule.AfterCount -> if (emitted >= endRule.count) return@sequence
                    AlarmEndRule.Never -> Unit
                }
                emitted++
                yield(date)
            }
            period++
        }
    }

    /** A repeat reduced to "every [interval] [unit]s, on these dates within each period". */
    private class Pattern(
        val interval: Long,
        val unit: RepeatUnit,
        val daysOfWeek: List<DayOfWeek>,
        val monthly: AlarmRecurrence.Monthly,
        val yearMonth: Month,
        val yearDay: Int,
    ) {
        fun periodsBetween(start: LocalDate, target: LocalDate): Long = when (unit) {
            RepeatUnit.DAYS -> ChronoUnit.DAYS.between(start, target)
            RepeatUnit.WEEKS -> ChronoUnit.WEEKS.between(weekStart(start), weekStart(target))
            RepeatUnit.MONTHS -> ChronoUnit.MONTHS.between(YearMonth.from(start), YearMonth.from(target))
            RepeatUnit.YEARS -> (target.year - start.year).toLong()
        }

        /** Dates, ascending, in the period that starts [offset] units after the start date's period. */
        fun datesInPeriod(start: LocalDate, offset: Long): List<LocalDate> = when (unit) {
            RepeatUnit.DAYS -> listOf(start.plusDays(offset))
            RepeatUnit.WEEKS -> {
                val monday = weekStart(start).plusWeeks(offset)
                daysOfWeek.map { monday.plusDays((it.value - 1).toLong()) }
            }
            RepeatUnit.MONTHS -> listOf(dateInMonth(YearMonth.from(start).plusMonths(offset), monthly))
            RepeatUnit.YEARS -> {
                val year = Year.of(Math.addExact(start.year.toLong(), offset).toInt())
                val month = year.atMonth(yearMonth)
                listOf(month.atDay(yearDay.coerceAtMost(month.lengthOfMonth())))
            }
        }

        companion object {
            fun of(recurrence: AlarmRecurrence, start: LocalDate): Pattern {
                val defaultMonthly = AlarmRecurrence.Monthly.OnDay(start.dayOfMonth)
                fun pattern(
                    interval: Int,
                    unit: RepeatUnit,
                    days: Set<DayOfWeek> = emptySet(),
                    monthly: AlarmRecurrence.Monthly = defaultMonthly,
                    month: Month = start.month,
                    day: Int = start.dayOfMonth,
                ) = Pattern(
                    interval = interval.coerceAtLeast(1).toLong(),
                    unit = unit,
                    daysOfWeek = days.ifEmpty { setOf(start.dayOfWeek) }.sorted(),
                    monthly = monthly,
                    yearMonth = month,
                    yearDay = day,
                )
                return when (recurrence) {
                    AlarmRecurrence.Daily -> pattern(1, RepeatUnit.DAYS)
                    is AlarmRecurrence.Weekly -> pattern(1, RepeatUnit.WEEKS, recurrence.daysOfWeek)
                    is AlarmRecurrence.Monthly -> pattern(1, RepeatUnit.MONTHS, monthly = recurrence)
                    is AlarmRecurrence.Yearly -> pattern(1, RepeatUnit.YEARS, month = recurrence.month, day = recurrence.day)
                    is AlarmRecurrence.Custom -> pattern(
                        recurrence.interval,
                        recurrence.unit,
                        days = recurrence.daysOfWeek,
                        monthly = recurrence.monthly ?: defaultMonthly,
                    )
                    is AlarmRecurrence.Once -> error("Once is handled separately")
                }
            }
        }
    }

    private fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** The date a monthly rule picks in [month]; days past its end fall back to its last day. */
    fun dateInMonth(month: YearMonth, rule: AlarmRecurrence.Monthly): LocalDate = when (rule) {
        is AlarmRecurrence.Monthly.OnDay ->
            if (rule.day == AlarmRecurrence.Monthly.LAST_DAY) {
                month.atEndOfMonth()
            } else {
                month.atDay(rule.day.coerceIn(1, month.lengthOfMonth()))
            }
        is AlarmRecurrence.Monthly.OnWeekday -> {
            val first = month.atDay(1)
            if (rule.ordinal == WeekOrdinal.LAST) {
                first.with(TemporalAdjusters.lastInMonth(rule.dayOfWeek))
            } else {
                first.with(TemporalAdjusters.dayOfWeekInMonth(rule.ordinal.weekNumber, rule.dayOfWeek))
            }
        }
    }
}
