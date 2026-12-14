package com.momentum.app.domain.alarm

import com.momentum.app.domain.model.Alarm
import java.time.ZonedDateTime

/** The next time an alarm should go off, and whether that is a snooze or a regular ring. */
data class AlarmTrigger(val atEpochMillis: Long, val isSnooze: Boolean)

/**
 * Decides when a snoozed alarm should ring. A snooze is cleared as soon as its ring fires, so a snooze
 * time already in the past means the ring was missed (the device was asleep, off, or its clock jumped).
 * A recently missed snooze rings right away instead of being dropped silently.
 */
object SnoozePolicy {
    /** How late a missed snooze may still ring. */
    const val MISSED_GRACE_MILLIS: Long = 15 * 60 * 1000L

    /** Delay before a missed snooze rings, so the alarm is never set in the past. */
    const val LATE_RING_DELAY_MILLIS: Long = 2_000L

    /** The time to ring a snooze set for [snoozedUntil], or null if there is none to ring. */
    fun triggerAt(snoozedUntil: Long?, nowMillis: Long): Long? = when {
        snoozedUntil == null -> null
        snoozedUntil > nowMillis -> snoozedUntil
        nowMillis - snoozedUntil <= MISSED_GRACE_MILLIS -> nowMillis + LATE_RING_DELAY_MILLIS
        else -> null
    }

    /**
     * The alarm's next ring: its pending snooze or its next regular occurrence, whichever comes first.
     * Only one ring is registered per alarm, so taking the earlier one means a long snooze can never
     * hide the next regular ring; when that regular ring fires it replaces the snooze.
     */
    fun nextTrigger(alarm: Alarm, now: ZonedDateTime): AlarmTrigger? {
        if (!alarm.enabled) return null
        val snooze = triggerAt(alarm.snoozedUntilEpochMillis, now.toInstant().toEpochMilli())
        val regular = RecurrenceCalculator.nextOccurrence(alarm.rule, now)?.toInstant()?.toEpochMilli()
        return when {
            snooze != null && (regular == null || snooze <= regular) -> AlarmTrigger(snooze, isSnooze = true)
            regular != null -> AlarmTrigger(regular, isSnooze = false)
            else -> null
        }
    }
}
