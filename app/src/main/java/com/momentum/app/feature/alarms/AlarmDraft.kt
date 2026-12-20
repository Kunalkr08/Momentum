package com.momentum.app.feature.alarms

import com.momentum.app.domain.alarm.AlarmFormatter
import com.momentum.app.domain.alarm.RecurrenceCalculator
import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.model.AlarmEndRule
import com.momentum.app.domain.model.AlarmRecurrence
import com.momentum.app.domain.model.AlarmRule
import com.momentum.app.domain.model.RepeatUnit
import com.momentum.app.domain.model.WeekOrdinal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZonedDateTime

enum class RepeatKind(val label: String) {
    ONCE("Once"),
    DAILY("Daily"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    CUSTOM("Custom…"),
}

enum class MonthlyMode { ON_DATE, ON_WEEKDAY }

/** Which day of the month a monthly (or every-N-months) alarm rings on. */
data class MonthlyChoice(
    val mode: MonthlyMode = MonthlyMode.ON_DATE,
    /** 1–31 or [AlarmRecurrence.Monthly.LAST_DAY]. */
    val day: Int = 1,
    val ordinal: WeekOrdinal = WeekOrdinal.FIRST,
    val weekday: DayOfWeek = DayOfWeek.MONDAY,
) {
    fun toMonthly(): AlarmRecurrence.Monthly = when (mode) {
        MonthlyMode.ON_DATE -> AlarmRecurrence.Monthly.OnDay(day)
        MonthlyMode.ON_WEEKDAY -> AlarmRecurrence.Monthly.OnWeekday(ordinal, weekday)
    }

    companion object {
        fun from(monthly: AlarmRecurrence.Monthly?, fallbackDay: Int): MonthlyChoice = when (monthly) {
            is AlarmRecurrence.Monthly.OnDay -> MonthlyChoice(day = monthly.day)
            is AlarmRecurrence.Monthly.OnWeekday ->
                MonthlyChoice(MonthlyMode.ON_WEEKDAY, fallbackDay, monthly.ordinal, monthly.dayOfWeek)
            null -> MonthlyChoice(day = fallbackDay)
        }
    }
}

/** The "every N units" part of a custom repeat. */
data class CustomRepeat(
    val interval: Int = 1,
    val unit: RepeatUnit = RepeatUnit.MONTHS,
    val daysOfWeek: Set<DayOfWeek> = emptySet(),
    val monthly: MonthlyChoice = MonthlyChoice(),
) {
    fun toRecurrence(): AlarmRecurrence.Custom = AlarmRecurrence.Custom(
        interval = interval,
        unit = unit,
        daysOfWeek = if (unit == RepeatUnit.WEEKS) daysOfWeek else emptySet(),
        monthly = if (unit == RepeatUnit.MONTHS) monthly.toMonthly() else null,
    )

    companion object {
        const val MAX_INTERVAL = 99
    }
}

/**
 * Everything the alarm editor shows, as plain data. All the rules — which recurrence the choices
 * mean, the summary text, the next rings and what blocks saving — live here so they can be unit tested.
 */
data class AlarmDraft(
    val id: String? = null,
    val hour: Int = 9,
    val minute: Int = 0,
    val label: String = "",
    val description: String = "",
    val repeatKind: RepeatKind = RepeatKind.ONCE,
    val onceDate: LocalDate,
    val weeklyDays: Set<DayOfWeek>,
    val monthly: MonthlyChoice,
    val yearlyMonth: Month,
    val yearlyDay: Int,
    val custom: CustomRepeat = CustomRepeat(),
    val endRule: AlarmEndRule = AlarmEndRule.Never,
    val sound: String = "",
    val snoozeMinutes: Int = Alarm.DEFAULT_SNOOZE_MINUTES,
    val remindDayBefore: Boolean = false,
    val enabled: Boolean = true,
    /** The saved alarm's start date and rule, kept while its schedule is unchanged. */
    val originalStartDate: LocalDate? = null,
    val originalRule: AlarmRule? = null,
    val createdAtEpochMillis: Long = 0L,
) {
    val time: LocalTime get() = LocalTime.of(hour, minute)

    val recurrence: AlarmRecurrence
        get() = when (repeatKind) {
            RepeatKind.ONCE -> AlarmRecurrence.Once(onceDate)
            RepeatKind.DAILY -> AlarmRecurrence.Daily
            RepeatKind.WEEKLY -> AlarmRecurrence.Weekly(weeklyDays)
            RepeatKind.MONTHLY -> monthly.toMonthly()
            RepeatKind.YEARLY -> AlarmRecurrence.Yearly(yearlyMonth, yearlyDay)
            RepeatKind.CUSTOM -> custom.toRecurrence()
        }

    /** A one-off alarm has no end rule; any other alarm keeps the one chosen in the custom sheet. */
    private val effectiveEndRule: AlarmEndRule
        get() = if (repeatKind == RepeatKind.ONCE) AlarmEndRule.Never else endRule

    fun rule(today: LocalDate): AlarmRule {
        val unchanged = originalRule?.let {
            it.recurrence == recurrence && it.endRule == effectiveEndRule
        } == true
        val start = if (unchanged) originalStartDate ?: today else today
        return AlarmRule(time, recurrence, start, effectiveEndRule)
    }

    fun summary(today: LocalDate): String = AlarmFormatter.ruleSentence(rule(today))

    fun upcoming(now: ZonedDateTime, count: Int = 3): List<ZonedDateTime> =
        RecurrenceCalculator.nextOccurrences(rule(now.toLocalDate()), now, count)

    /** "First rings Fri, 1 Jan 2027 · in 18 days", or null when it never will. */
    fun firstRingText(now: ZonedDateTime): String? = upcoming(now, 1).firstOrNull()?.let { next ->
        "${if (id == null) "First rings" else "Next rings"} ${AlarmFormatter.dayAndDate(next.toLocalDate(), now.toLocalDate())} · " +
            AlarmFormatter.timeUntil(now, next)
    }

    /** Problems that block saving, in the order the editor shows them. Empty means the draft can be saved. */
    fun validate(now: ZonedDateTime): List<String> = buildList {
        if (label.trim().length > Alarm.MAX_LABEL_LENGTH) add("Keep the name to ${Alarm.MAX_LABEL_LENGTH} characters.")
        if (description.length > Alarm.MAX_DESCRIPTION_LENGTH) {
            add("Keep the description to ${Alarm.MAX_DESCRIPTION_LENGTH} characters.")
        }
        if (repeatKind == RepeatKind.WEEKLY && weeklyDays.isEmpty()) add("Pick at least one day of the week.")
        if (repeatKind == RepeatKind.CUSTOM && custom.interval !in 1..CustomRepeat.MAX_INTERVAL) {
            add("Repeat every 1 to ${CustomRepeat.MAX_INTERVAL} ${custom.unit.name.lowercase()}.")
        }
        val end = effectiveEndRule
        if (end is AlarmEndRule.AfterCount && end.count < 1) add("Ring at least once.")
        if (isEmpty() && upcoming(now, 1).isEmpty()) {
            add(
                when {
                    repeatKind == RepeatKind.ONCE -> "That time has passed. Pick a time in the future."
                    end is AlarmEndRule.OnDate -> "The end date is before the first ring."
                    else -> "This alarm would never ring."
                },
            )
        }
    }

    fun toAlarm(newId: String, now: ZonedDateTime): Alarm {
        val rule = rule(now.toLocalDate())
        return Alarm(
            id = id ?: newId,
            hour = hour,
            minute = minute,
            label = label.trim(),
            description = description.trim(),
            enabled = true,
            recurrence = rule.recurrence,
            endRule = rule.endRule,
            sound = sound,
            snoozeMinutes = snoozeMinutes,
            remindDayBefore = remindDayBefore,
            startDate = rule.startDate,
            createdAtEpochMillis = if (id == null) now.toInstant().toEpochMilli() else createdAtEpochMillis,
        )
    }

    companion object {
        /** A new alarm: today's date pre-filled everywhere a date is needed. */
        fun new(today: LocalDate) = AlarmDraft(
            onceDate = today.plusDays(1),
            weeklyDays = setOf(today.dayOfWeek),
            monthly = MonthlyChoice(day = today.dayOfMonth),
            yearlyMonth = today.month,
            yearlyDay = today.dayOfMonth,
            custom = CustomRepeat(monthly = MonthlyChoice(day = today.dayOfMonth)),
        )

        fun from(alarm: Alarm, today: LocalDate): AlarmDraft {
            val base = new(today)
            val draft = base.copy(
                id = alarm.id,
                hour = alarm.hour,
                minute = alarm.minute,
                label = alarm.label,
                description = alarm.description,
                endRule = alarm.endRule,
                sound = alarm.sound,
                snoozeMinutes = alarm.snoozeMinutes,
                remindDayBefore = alarm.remindDayBefore,
                enabled = alarm.enabled,
                originalStartDate = alarm.startDate,
                originalRule = alarm.rule,
                createdAtEpochMillis = alarm.createdAtEpochMillis,
            )
            return when (val recurrence = alarm.recurrence) {
                is AlarmRecurrence.Once -> draft.copy(repeatKind = RepeatKind.ONCE, onceDate = recurrence.date)
                AlarmRecurrence.Daily -> draft.copy(repeatKind = RepeatKind.DAILY)
                is AlarmRecurrence.Weekly -> draft.copy(repeatKind = RepeatKind.WEEKLY, weeklyDays = recurrence.daysOfWeek)
                is AlarmRecurrence.Monthly ->
                    draft.copy(repeatKind = RepeatKind.MONTHLY, monthly = MonthlyChoice.from(recurrence, today.dayOfMonth))
                is AlarmRecurrence.Yearly ->
                    draft.copy(repeatKind = RepeatKind.YEARLY, yearlyMonth = recurrence.month, yearlyDay = recurrence.day)
                is AlarmRecurrence.Custom -> draft.copy(
                    repeatKind = RepeatKind.CUSTOM,
                    custom = CustomRepeat(
                        interval = recurrence.interval,
                        unit = recurrence.unit,
                        daysOfWeek = recurrence.daysOfWeek,
                        monthly = MonthlyChoice.from(recurrence.monthly, alarm.startDate.dayOfMonth),
                    ),
                )
            }
        }
    }
}
