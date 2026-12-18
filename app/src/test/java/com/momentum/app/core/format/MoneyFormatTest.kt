package com.momentum.app.feature.finance

import org.junit.Assert.assertEquals
import org.junit.Test

class FinanceFormattingTest {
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
}
