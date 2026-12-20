package com.momentum.app.data.local

import com.momentum.app.domain.model.AlarmEndRule
import com.momentum.app.domain.model.AlarmRecurrence
import com.momentum.app.domain.model.RepeatUnit
import com.momentum.app.domain.model.WeekOrdinal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month

/**
 * Stores an alarm's recurrence and end rule as small `key=value;key=value` strings, so the
 * sealed types round-trip through a single TEXT column without a JSON dependency.
 */
object AlarmRuleCodec {
    fun encode(recurrence: AlarmRecurrence): String = when (recurrence) {
        is AlarmRecurrence.Once -> fields("type" to "ONCE", "date" to recurrence.date.toString())
        AlarmRecurrence.Daily -> fields("type" to "DAILY")
        is AlarmRecurrence.Weekly -> fields("type" to "WEEKLY", "days" to days(recurrence.daysOfWeek))
        is AlarmRecurrence.Monthly -> fields("type" to "MONTHLY", *monthly(recurrence))
        is AlarmRecurrence.Yearly -> fields(
            "type" to "YEARLY",
            "month" to recurrence.month.name,
            "day" to recurrence.day.toString(),
        )
        is AlarmRecurrence.Custom -> fields(
            "type" to "CUSTOM",
            "interval" to recurrence.interval.toString(),
            "unit" to recurrence.unit.name,
            "days" to days(recurrence.daysOfWeek),
            *(recurrence.monthly?.let(::monthly) ?: emptyArray()),
        )
    }

    fun decodeRecurrence(value: String): AlarmRecurrence {
        val map = parse(value)
        return when (val type = map.getValue("type")) {
            "ONCE" -> AlarmRecurrence.Once(LocalDate.parse(map.getValue("date")))
            "DAILY" -> AlarmRecurrence.Daily
            "WEEKLY" -> AlarmRecurrence.Weekly(parseDays(map["days"]))
            "MONTHLY" -> parseMonthly(map) ?: error("Monthly alarm without a day")
            "YEARLY" -> AlarmRecurrence.Yearly(Month.valueOf(map.getValue("month")), map.getValue("day").toInt())
            "CUSTOM" -> AlarmRecurrence.Custom(
                interval = map.getValue("interval").toInt(),
                unit = RepeatUnit.valueOf(map.getValue("unit")),
                daysOfWeek = parseDays(map["days"]),
                monthly = parseMonthly(map),
            )
            else -> error("Unknown alarm recurrence $type")
        }
    }

    fun encode(endRule: AlarmEndRule): String = when (endRule) {
        AlarmEndRule.Never -> fields("type" to "NEVER")
        is AlarmEndRule.OnDate -> fields("type" to "ON_DATE", "date" to endRule.date.toString())
        is AlarmEndRule.AfterCount -> fields("type" to "AFTER_COUNT", "count" to endRule.count.toString())
    }

    fun decodeEndRule(value: String): AlarmEndRule {
        val map = parse(value)
        return when (val type = map.getValue("type")) {
            "NEVER" -> AlarmEndRule.Never
            "ON_DATE" -> AlarmEndRule.OnDate(LocalDate.parse(map.getValue("date")))
            "AFTER_COUNT" -> AlarmEndRule.AfterCount(map.getValue("count").toInt())
            else -> error("Unknown alarm end rule $type")
        }
    }

    private fun monthly(monthly: AlarmRecurrence.Monthly): Array<Pair<String, String>> = when (monthly) {
        is AlarmRecurrence.Monthly.OnDay -> arrayOf("monthDay" to monthly.day.toString())
        is AlarmRecurrence.Monthly.OnWeekday -> arrayOf(
            "ordinal" to monthly.ordinal.name,
            "weekday" to monthly.dayOfWeek.name,
        )
    }

    private fun parseMonthly(map: Map<String, String>): AlarmRecurrence.Monthly? = when {
        map.containsKey("monthDay") -> AlarmRecurrence.Monthly.OnDay(map.getValue("monthDay").toInt())
        map.containsKey("ordinal") -> AlarmRecurrence.Monthly.OnWeekday(
            WeekOrdinal.valueOf(map.getValue("ordinal")),
            DayOfWeek.valueOf(map.getValue("weekday")),
        )
        else -> null
    }

    private fun days(days: Set<DayOfWeek>): String = days.sorted().joinToString(",") { it.name }

    private fun parseDays(value: String?): Set<DayOfWeek> =
        value.orEmpty().split(',').filter { it.isNotBlank() }.map(DayOfWeek::valueOf).toSet()

    private fun fields(vararg pairs: Pair<String, String>): String =
        pairs.joinToString(";") { (key, value) -> "$key=$value" }

    private fun parse(value: String): Map<String, String> =
        value.split(';').filter { it.isNotBlank() }.associate { part ->
            val index = part.indexOf('=')
            require(index > 0) { "Malformed alarm rule '$value'" }
            part.substring(0, index) to part.substring(index + 1)
        }
}
