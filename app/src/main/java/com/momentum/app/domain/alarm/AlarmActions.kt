package com.momentum.app.domain.alarm

import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.repository.AlarmRepository
import com.momentum.app.domain.repository.AlarmScheduler
import java.time.Clock
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * What happens when an alarm fires, is snoozed or is dismissed. Kept apart from the Android receiver
 * and service so every snooze and dismiss path follows the same rules and can be unit tested.
 */
@Singleton
class AlarmActions @Inject constructor(
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
    private val clock: Clock,
) {
    private fun now(): ZonedDateTime = ZonedDateTime.now(clock)

    /**
     * The alarm manager fired [alarmId], for a regular ring or a snooze. Clears the snooze, lines up
     * the following regular ring straight away (so it is set even if this ring is never answered),
     * and returns the alarm to ring, or null if it was turned off or deleted in the meantime.
     * After the last ring of a rule the alarm stays on until it is dismissed, so it can still be snoozed.
     */
    suspend fun onFired(alarmId: String): Alarm? {
        val alarm = repository.getAlarm(alarmId)?.takeIf { it.enabled } ?: return null
        repository.setSnoozedUntil(alarmId, null)
        val cleared = alarm.copy(snoozedUntilEpochMillis = null)
        if (RecurrenceCalculator.nextOccurrence(alarm.rule, now()) != null) {
            scheduler.schedule(cleared)
        } else {
            scheduler.cancel(alarmId)
        }
        return cleared
    }

    /**
     * Rings [alarmId] again after its own snooze length, counted from now. Snoozing can be repeated
     * without limit. The regular schedule is untouched: the next regular ring still comes after the snooze.
     * Returns the time it will ring again, or null if the alarm no longer exists or is off.
     */
    suspend fun snooze(alarmId: String): Long? {
        val alarm = repository.getAlarm(alarmId)?.takeIf { it.enabled } ?: return null
        val until = now().toInstant().toEpochMilli() + alarm.snoozeMinutes * MILLIS_PER_MINUTE
        repository.setSnoozedUntil(alarmId, until)
        scheduler.schedule(alarm.copy(snoozedUntilEpochMillis = until))
        return until
    }

    /**
     * Stops [alarmId] for this ring, whether it is ringing or snoozed: drops any pending snooze and lines
     * up the next regular ring. A one-off alarm, or the last ring of a repeat, is switched off.
     */
    suspend fun dismiss(alarmId: String) {
        val alarm = repository.getAlarm(alarmId) ?: return
        repository.setSnoozedUntil(alarmId, null)
        if (RecurrenceCalculator.nextOccurrence(alarm.rule, now()) == null) {
            repository.setEnabled(alarmId, false)
            scheduler.cancel(alarmId)
        } else {
            scheduler.schedule(alarm.copy(snoozedUntilEpochMillis = null))
        }
    }

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L
    }
}
