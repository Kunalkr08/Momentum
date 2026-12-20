package com.momentum.app.feature.finance

import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionType
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoneyMonthTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val december = YearMonth.of(2026, 12)

    private fun tx(
        id: String,
        day: Int,
        rupees: Long,
        type: FinanceTransactionType = FinanceTransactionType.EXPENSE,
        hidden: Boolean = false,
        hour: Int = 12,
    ) = FinanceTransaction(
        id = id,
        amountMinor = rupees * 100,
        type = type,
        categoryId = null,
        merchant = id,
        dateTimeEpochMillis = december.atDay(day).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(),
        paymentMethod = "UPI",
        isRecurring = false,
        note = "",
        hiddenFromTotals = hidden,
    )

    private val transactions = listOf(
        tx("salary", 1, 82_000, FinanceTransactionType.INCOME),
        tx("rent", 1, 18_000),
        tx("lunch", 17, 860, hour = 13),
        tx("uber", 17, 238, hour = 18),
        tx("transfer to self", 17, 5_000, hidden = true),
        tx("groceries", 5, 2_860),
    )

    @Test
    fun decemberTwentySixStartsOnTuesdayInAMondayFirstGrid() {
        assertEquals(1, MoneyMonth.leadingBlanks(december))
        assertEquals(0, MoneyMonth.leadingBlanks(YearMonth.of(2026, 6)))
    }

    @Test
    fun summaryLeavesOutHiddenPayments() {
        val summary = MoneyMonth.summary(transactions)
        assertEquals(8_200_000L, summary.inMinor)
        assertEquals((18_000L + 860 + 238 + 2_860) * 100, summary.outMinor)
        assertEquals(26, summary.spentPercent)
        assertEquals(8_200_000L - summary.outMinor, summary.leftMinor)
    }

    @Test
    fun daysCarrySpendLevelIncomeAndToday() {
        val days = MoneyMonth.days(december, transactions, today = LocalDate.of(2026, 12, 17), zone = zone)
        assertEquals(31, days.size)
        val first = days[0]
        assertTrue(first.hasIncome)
        assertEquals(SpendLevel.HIGH, first.level)
        val seventeenth = days[16]
        assertTrue(seventeenth.isToday)
        assertEquals(109_800L, seventeenth.spentMinor)
        assertEquals(SpendLevel.MEDIUM, seventeenth.level)
        assertEquals(SpendLevel.MEDIUM, days[4].level)
        assertEquals(SpendLevel.NONE, days[1].level)
        assertTrue(days[17].isFuture)
        assertFalse(days[16].isFuture)
    }

    @Test
    fun spendLevelsFollowTheDesignThresholds() {
        assertEquals(SpendLevel.NONE, MoneyMonth.level(0))
        assertEquals(SpendLevel.LOW, MoneyMonth.level(99_900))
        assertEquals(SpendLevel.MEDIUM, MoneyMonth.level(100_000))
        assertEquals(SpendLevel.HIGH, MoneyMonth.level(300_000))
    }

    @Test
    fun aDaysPaymentsAreNewestFirstAndIncludeHiddenOnes() {
        val payments = MoneyMonth.paymentsOn(LocalDate.of(2026, 12, 17), transactions, zone)
        assertEquals(listOf("uber", "transfer to self", "lunch").sorted(), payments.map { it.id }.sorted())
        assertEquals("uber", payments.first().id)
    }

    @Test
    fun openingAnotherMonthSelectsItsFirstDay() {
        val today = LocalDate.of(2026, 12, 17)
        assertEquals(today, MoneyMonth.defaultSelection(december, today))
        assertEquals(LocalDate.of(2026, 11, 1), MoneyMonth.defaultSelection(YearMonth.of(2026, 11), today))
    }

    @Test
    fun metaLineMarksRenamesNotesAndHiddenPayments() {
        val payment = tx("lunch", 17, 860).copy(customTitle = "Lunch with team", note = "My share")
        assertEquals("13:42 · UPI · Renamed · Has note", payment.metaLine("13:42"))
        assertEquals("13:42 · UPI · Hidden", tx("x", 1, 1, hidden = true).metaLine("13:42"))
    }
}
