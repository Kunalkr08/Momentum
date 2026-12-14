package com.momentum.app.domain.alarm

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
}
