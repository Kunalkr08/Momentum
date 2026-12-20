package com.momentum.app.domain.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month

/** A user-scheduled alarm that rings at [hour]:[minute] local time on each occurrence of [recurrence]. */
data class Alarm(
    val id: String,
    val hour: Int,
    val minute: Int,
    val label: String,
    val description: String,
    val enabled: Boolean,
    val recurrence: AlarmRecurrence,
    val endRule: AlarmEndRule = AlarmEndRule.Never,
    /** Ringtone URI, or blank for the device's default alarm sound. */
    val sound: String = "",
    val snoozeMinutes: Int = DEFAULT_SNOOZE_MINUTES,
    val remindDayBefore: Boolean = false,
    /** First day the alarm may ring; anchors interval-based ("every N …") repeats and "after N times". */
    val startDate: LocalDate,
    val createdAtEpochMillis: Long = 0L,
    /** When a snoozed ring is due, or null if the alarm is not snoozed. */
    val snoozedUntilEpochMillis: Long? = null,
    /** Snoozes used in the current ring, up to [MAX_SNOOZES]. */
    val snoozeCount: Int = 0,
) {
    val snoozesLeft: Int get() = (MAX_SNOOZES - snoozeCount).coerceAtLeast(0)

    val time: LocalTime get() = LocalTime.of(hour, minute)

    val rule: AlarmRule get() = AlarmRule(time, recurrence, startDate, endRule)

    companion object {
        const val DEFAULT_SNOOZE_MINUTES = 10
        const val MAX_DESCRIPTION_LENGTH = 300
        const val MAX_LABEL_LENGTH = 60
        /** Snoozes allowed per ring; after that only Dismiss is offered. */
        const val MAX_SNOOZES = 3
    }
}

/** Everything needed to compute when an alarm rings. */
data class AlarmRule(
    val time: LocalTime,
    val recurrence: AlarmRecurrence,
    val startDate: LocalDate,
    val endRule: AlarmEndRule = AlarmEndRule.Never,
)

sealed interface AlarmRecurrence {
    data class Once(val date: LocalDate) : AlarmRecurrence

    data object Daily : AlarmRecurrence

    data class Weekly(val daysOfWeek: Set<DayOfWeek>) : AlarmRecurrence

    /** Repeats every month. Also used as the "on" part of a custom every-N-months repeat. */
    sealed interface Monthly : AlarmRecurrence {
        /** [day] is 1–31, or [LAST_DAY]. Days past the end of a shorter month ring on its last day. */
        data class OnDay(val day: Int) : Monthly

        data class OnWeekday(val ordinal: WeekOrdinal, val dayOfWeek: DayOfWeek) : Monthly

        companion object {
            const val LAST_DAY = -1
        }
    }

    /** Rings once a year. Feb 29 rings on Feb 28 in common years. */
    data class Yearly(val month: Month, val day: Int) : AlarmRecurrence

    /**
     * Every [interval] [unit]s counted from the alarm's start date.
     * [daysOfWeek] applies to [RepeatUnit.WEEKS] (empty = the start date's weekday);
     * [monthly] applies to [RepeatUnit.MONTHS] (null = the start date's day of month).
     */
    data class Custom(
        val interval: Int,
        val unit: RepeatUnit,
        val daysOfWeek: Set<DayOfWeek> = emptySet(),
        val monthly: Monthly? = null,
    ) : AlarmRecurrence
}

enum class RepeatUnit { DAYS, WEEKS, MONTHS, YEARS }

enum class WeekOrdinal(val weekNumber: Int) {
    FIRST(1),
    SECOND(2),
    THIRD(3),
    FOURTH(4),
    LAST(-1),
}

sealed interface AlarmEndRule {
    data object Never : AlarmEndRule

    /** The last day the alarm may ring, inclusive. */
    data class OnDate(val date: LocalDate) : AlarmEndRule

    /** Rings this many times in total, counted from the start date. */
    data class AfterCount(val count: Int) : AlarmEndRule
}
