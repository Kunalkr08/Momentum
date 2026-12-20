package com.momentum.app.domain.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SnoozePolicyTest {
    private val now = 1_800_000_000_000L

    @Test
    fun `no snooze means nothing to ring`() {
        assertNull(SnoozePolicy.triggerAt(null, now))
    }

    @Test
    fun `future snooze rings at its time`() {
        assertEquals(now + 60_000, SnoozePolicy.triggerAt(now + 60_000, now))
    }

    @Test
    fun `recently missed snooze rings right away`() {
        assertEquals(
            now + SnoozePolicy.LATE_RING_DELAY_MILLIS,
            SnoozePolicy.triggerAt(now - 10 * 60_000, now),
        )
    }

    @Test
    fun `long missed snooze is dropped`() {
        assertNull(SnoozePolicy.triggerAt(now - SnoozePolicy.MISSED_GRACE_MILLIS - 1, now))
    }
}
