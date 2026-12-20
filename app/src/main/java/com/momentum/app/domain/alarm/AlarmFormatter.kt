package com.momentum.app.domain.alarm

import com.momentum.app.domain.model.AlarmEndRule
import com.momentum.app.domain.model.AlarmRecurrence
import com.momentum.app.domain.model.AlarmRule
import com.momentum.app.domain.model.RepeatUnit
import com.momentum.app.domain.model.WeekOrdinal
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Plain-English text for alarms, shared by the list, the editor, notifications and the ringing screen. */
object AlarmFormatter {
    private val locale: Locale = Locale.ENGLISH
    private val shortDate = DateTimeFormatter.ofPattern("d MMM", locale)
    private val shortDateWithYear = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    private val dayAndDate = DateTimeFormatter.ofPattern("EEE, d MMM", locale)
    private val dayAndDateWithYear = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", locale)
    private val longDayAndDate = DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)

    private val weekdays = setOf(
        DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
    )
    private val weekend = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

    /** "9:00" and "AM" for a 12-hour clock. */
    fun clockParts(time: LocalTime): Pair<String, String> {
        val hour12 = (time.hour % 12).let { if (it == 0) 12 else it }
        return "$hour12:${time.minute.toString().padStart(2, '0')}" to if (time.hour < 12) "AM" else "PM"
    }

    fun clock(time: LocalTime): String = clockParts(time).let { (digits, period) -> "$digits $period" }

    fun ordinal(day: Int): String {
        val suffix = if (day % 100 in 11..13) {
            "th"
        } else {
            when (day % 10) {
                1 -> "st"
                2 -> "nd"
                3 -> "rd"
                else -> "th"
            }
        }
        return "$day$suffix"
    }

    fun dayName(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL, locale)

    fun shortDayName(day: DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, locale)

    fun monthName(month: Month): String = month.getDisplayName(TextStyle.SHORT, locale)

    fun ordinalName(ordinal: WeekOrdinal): String = ordinal.name.lowercase(locale)

    fun shortDate(date: LocalDate): String = date.format(shortDate)

    fun shortDateWithYear(date: LocalDate): String = date.format(shortDateWithYear)

    fun dayAndDate(date: LocalDate, today: LocalDate? = null): String =
        date.format(if (today == null || date.year == today.year) dayAndDate else dayAndDateWithYear)

    fun dayAndDateWithYear(date: LocalDate): String = date.format(dayAndDateWithYear)

    fun longDayAndDate(date: LocalDate): String = date.format(longDayAndDate)

    /** "Monthly on the 1st", "Mon – Fri", "Every 3 months on the first Monday"… */
    fun repeatSummary(recurrence: AlarmRecurrence, startDate: LocalDate): String = when (recurrence) {
        is AlarmRecurrence.Once -> "Once on ${dayAndDate(recurrence.date)}"
        AlarmRecurrence.Daily -> "Every day"
        is AlarmRecurrence.Weekly -> weeklySummary(recurrence.daysOfWeek)
        is AlarmRecurrence.Monthly -> "Monthly ${monthlyPhrase(recurrence)}"
        is AlarmRecurrence.Yearly -> "Yearly on ${recurrence.day} ${monthName(recurrence.month)}"
        is AlarmRecurrence.Custom -> customSummary(recurrence, startDate)
    }

    fun endSummary(endRule: AlarmEndRule): String? = when (endRule) {
        AlarmEndRule.Never -> null
        is AlarmEndRule.OnDate -> "until ${shortDateWithYear(endRule.date)}"
        is AlarmEndRule.AfterCount -> if (endRule.count == 1) "1 time" else "${endRule.count} times"
    }

    fun ruleSummary(rule: AlarmRule): String =
        listOfNotNull(repeatSummary(rule.recurrence, rule.startDate), endSummary(rule.endRule)).joinToString(", ")

    /** "Rings every month on the 1st at 9:00 AM." — the editor's plain-language summary line. */
    fun ruleSentence(rule: AlarmRule): String {
        val recurrence = rule.recurrence
        val repeat = when (recurrence) {
            is AlarmRecurrence.Once -> "once on ${dayAndDateWithYear(recurrence.date)}"
            AlarmRecurrence.Daily -> "every day"
            is AlarmRecurrence.Weekly -> when {
                recurrence.daysOfWeek.size == 7 -> "every day"
                recurrence.daysOfWeek == weekdays -> "every weekday"
                else -> "every " + recurrence.daysOfWeek.sorted().joinToString(", ") { dayName(it) }
                    .replaceLastSeparator()
            }
            is AlarmRecurrence.Monthly -> "every month ${monthlyPhrase(recurrence)}"
            is AlarmRecurrence.Yearly -> "every year on ${recurrence.day} ${monthName(recurrence.month)}"
            is AlarmRecurrence.Custom -> customSummary(recurrence, rule.startDate).replaceFirstChar { it.lowercaseChar() }
        }
        val end = when (val endRule = rule.endRule) {
            AlarmEndRule.Never -> ""
            is AlarmEndRule.OnDate -> ", until ${shortDateWithYear(endRule.date)}"
            is AlarmEndRule.AfterCount -> if (recurrence is AlarmRecurrence.Once) "" else ", ${endSummary(endRule)} in total"
        }
        return "Rings $repeat at ${clock(rule.time)}$end."
    }

    private fun String.replaceLastSeparator(): String {
        val index = lastIndexOf(", ")
        return if (index < 0) this else substring(0, index) + " and " + substring(index + 2)
    }

    /** "on the 1st", "on the last day", "on the first Monday". */
    fun monthlyPhrase(monthly: AlarmRecurrence.Monthly): String = when (monthly) {
        is AlarmRecurrence.Monthly.OnDay ->
            if (monthly.day == AlarmRecurrence.Monthly.LAST_DAY) "on the last day" else "on the ${ordinal(monthly.day)}"
        is AlarmRecurrence.Monthly.OnWeekday ->
            "on the ${ordinalName(monthly.ordinal)} ${dayName(monthly.dayOfWeek)}"
    }

    fun weeklySummary(days: Set<DayOfWeek>): String = when {
        days.isEmpty() -> "No days selected"
        days.size == 7 -> "Every day"
        days == weekdays -> "Mon – Fri"
        days == weekend -> "Weekends"
        days.size == 1 -> "Every ${dayName(days.first())}"
        else -> days.sorted().joinToString(", ") { shortDayName(it) }
    }

    private fun customSummary(custom: AlarmRecurrence.Custom, startDate: LocalDate): String {
        val n = custom.interval.coerceAtLeast(1)
        val every = when (custom.unit) {
            RepeatUnit.DAYS -> if (n == 1) "Every day" else "Every $n days"
            RepeatUnit.WEEKS -> if (n == 1) "Every week" else "Every $n weeks"
            RepeatUnit.MONTHS -> if (n == 1) "Every month" else "Every $n months"
            RepeatUnit.YEARS -> if (n == 1) "Every year" else "Every $n years"
        }
        val on = when (custom.unit) {
            RepeatUnit.DAYS -> null
            RepeatUnit.WEEKS -> "on " + custom.daysOfWeek.ifEmpty { setOf(startDate.dayOfWeek) }
                .sorted()
                .joinToString(", ") { shortDayName(it) }
            RepeatUnit.MONTHS -> monthlyPhrase(custom.monthly ?: AlarmRecurrence.Monthly.OnDay(startDate.dayOfMonth))
            RepeatUnit.YEARS -> "on ${startDate.dayOfMonth} ${monthName(startDate.month)}"
        }
        return listOfNotNull(every, on).joinToString(" ")
    }

    /** "in 18 days", "in 3 h 20 min", "in 5 min", "in less than a minute". */
    fun timeUntil(from: ZonedDateTime, target: ZonedDateTime): String {
        val days = ChronoUnit.DAYS.between(from.toLocalDate(), target.toLocalDate())
        val duration = Duration.between(from, target)
        if (duration.toHours() >= 24 && days >= 2) return "in $days days"
        if (duration.toHours() >= 24 || (days == 1L && duration.toHours() >= 12)) return "tomorrow"
        // Round up to the next whole minute, so "9:00" seen at 8:59:30 reads "in 1 min".
        val totalMinutes = (duration.seconds + 59) / 60
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            totalMinutes <= 0L -> "in less than a minute"
            hours == 0L -> "in $minutes min"
            minutes == 0L -> "in $hours h"
            else -> "in $hours h $minutes min"
        }
    }

    /** "1 Jan · 1 Feb · 1 Mar" for a preview of upcoming rings. */
    fun upcomingDates(occurrences: List<ZonedDateTime>): String =
        occurrences.joinToString(" · ") { shortDate(it.toLocalDate()) }
}
