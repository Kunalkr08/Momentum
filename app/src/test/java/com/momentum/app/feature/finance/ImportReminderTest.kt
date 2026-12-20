package com.momentum.app.feature.finance

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImportReminderTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val december = YearMonth.of(2026, 12)

    @Test
    fun noStatementYetAsksForOne() {
        assertEquals(ImportReminder.NoStatement, importReminder(december, null, today))
    }

    @Test
    fun statementBehindTodayNamesTheGap() {
        val end = LocalDate.of(2026, 12, 18)
        assertEquals(ImportReminder.Behind(end, LocalDate.of(2026, 12, 19)), importReminder(december, end, today))
    }

    @Test
    fun statementEndingYesterdayFillsFromToday() {
        val end = LocalDate.of(2026, 12, 19)
        assertEquals(today, (importReminder(december, end, today) as ImportReminder.Behind).fillFrom)
    }

    @Test
    fun hiddenWhenTheStatementCoversToday() {
        assertNull(importReminder(december, today, today))
    }

    @Test
    fun hiddenForAPastMonthTheStatementCovers() {
        assertNull(importReminder(YearMonth.of(2026, 11), LocalDate.of(2026, 12, 18), today))
        assertNull(importReminder(YearMonth.of(2026, 11), LocalDate.of(2026, 11, 30), today))
    }

    @Test
    fun shownForAPastMonthTheStatementStopsInside() {
        val end = LocalDate.of(2026, 11, 10)
        assertEquals(ImportReminder.Behind(end, LocalDate.of(2026, 11, 11)), importReminder(YearMonth.of(2026, 11), end, today))
    }

    @Test
    fun hiddenForFutureMonths() {
        assertNull(importReminder(YearMonth.of(2027, 1), LocalDate.of(2026, 12, 18), today))
    }
}
