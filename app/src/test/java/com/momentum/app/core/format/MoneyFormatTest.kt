package com.momentum.app.core.format

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyFormatTest {
    @Test
    fun formatsRupeesAndPaiseUsingIndianDigitGrouping() {
        assertEquals("₹28,450", formatRupees(2_845_000))
        assertEquals("₹1,23,456.78", formatRupees(12_345_678))
    }

    @Test
    fun negativeAmountsKeepTheSignBeforeTheCurrencySymbol() {
        assertEquals("−₹1,234.50", formatRupees(-123_450))
    }

    @Test
    fun parsesOnlyPositiveAmountsWithAtMostTwoFractionalDigits() {
        assertEquals(12_345L, parseRupeesToMinor("123.45"))
        assertEquals(1_200L, parseRupeesToMinor("12"))
        assertEquals(null, parseRupeesToMinor("1.234"))
        assertEquals(null, parseRupeesToMinor("0"))
        assertEquals(null, parseRupeesToMinor("invalid"))
    }

    @Test
    fun compactAmountsFitInACalendarCell() {
        assertEquals("742", formatCompactRupees(74_200))
        assertEquals("1.8k", formatCompactRupees(186_000))
        assertEquals("2k", formatCompactRupees(200_000))
        assertEquals("12k", formatCompactRupees(1_250_000))
        assertEquals("1.2L", formatCompactRupees(12_500_000))
    }

    @Test
    fun allCapsPayeesReadNaturally() {
        assertEquals("Rahul Verma", prettifyPayee("RAHUL VERMA"))
        assertEquals("Swiggy", prettifyPayee("Swiggy"))
        assertEquals("shop@ybl", prettifyPayee("shop@ybl"))
        assertEquals("HP", prettifyPayee("HP"))
    }
}
