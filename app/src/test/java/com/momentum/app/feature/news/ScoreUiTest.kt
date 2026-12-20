package com.momentum.app.feature.news

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ScoreUiTest {
    private val india = ZoneId.of("Asia/Kolkata")
    private val today = LocalDate.of(2026, 12, 20)

    @Test
    fun startTimesReadInThePhonesZone() {
        // 06:30 GMT is noon in India.
        assertEquals("tomorrow, 12:00 pm", startLabel(Instant.parse("2026-12-21T06:30:00Z"), india, today).lowercase())
        assertEquals("today, 9:00 pm", startLabel(Instant.parse("2026-12-20T15:30:00Z"), india, today).lowercase())
    }

    @Test
    fun laterDaysShowTheDate() {
        val label = startLabel(Instant.parse("2027-01-08T03:30:00Z"), india, today)
        assertEquals(true, label.endsWith(", 9:00 am"))
        assertEquals(false, label.startsWith("Today") || label.startsWith("Tomorrow"))
    }
}
