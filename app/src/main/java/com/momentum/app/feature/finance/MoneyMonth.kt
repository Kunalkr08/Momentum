package com.momentum.app.feature.finance

import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionType
import com.momentum.app.domain.model.receivedMinor
import com.momentum.app.domain.model.spentMinor
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** How heavy a day's spending was; drives the calendar cell tint. */
enum class SpendLevel { NONE, LOW, MEDIUM, HIGH }

data class MoneyDay(
    val date: LocalDate,
    val spentMinor: Long,
    val receivedMinor: Long,
    val level: SpendLevel,
    val isToday: Boolean,
    val isFuture: Boolean,
) {
    val hasIncome: Boolean get() = receivedMinor > 0
}

data class MoneySummary(
    val inMinor: Long,
    val outMinor: Long,
) {
    val leftMinor: Long get() = inMinor - outMinor

    /** Share of income spent, 0–100+, or null when nothing came in. */
    val spentPercent: Int? get() = if (inMinor > 0) ((outMinor * 100) / inMinor).toInt() else null
}

/** Builds the month view from its transactions. Hidden payments are listed but not counted. */
object MoneyMonth {
    /** ₹1,000 and ₹3,000 split light, medium and heavy days, as in the design. */
    private const val MEDIUM_FROM_MINOR = 100_000L
    private const val HIGH_FROM_MINOR = 300_000L

    /** Empty cells before day 1 in a Monday-first week. */
    fun leadingBlanks(month: YearMonth): Int = month.atDay(1).dayOfWeek.value - 1

    fun level(spentMinor: Long): SpendLevel = when {
        spentMinor >= HIGH_FROM_MINOR -> SpendLevel.HIGH
        spentMinor >= MEDIUM_FROM_MINOR -> SpendLevel.MEDIUM
        spentMinor > 0 -> SpendLevel.LOW
        else -> SpendLevel.NONE
    }

    fun summary(transactions: List<FinanceTransaction>) =
        MoneySummary(inMinor = transactions.receivedMinor(), outMinor = transactions.spentMinor())

    fun days(
        month: YearMonth,
        transactions: List<FinanceTransaction>,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<MoneyDay> {
        val byDate = transactions.groupBy { it.localDate(zone) }
        return (1..month.lengthOfMonth()).map { day ->
            val date = month.atDay(day)
            val rows = byDate[date].orEmpty()
            val spent = rows.spentMinor()
            MoneyDay(
                date = date,
                spentMinor = spent,
                receivedMinor = rows.receivedMinor(),
                level = level(spent),
                isToday = date == today,
                isFuture = date.isAfter(today),
            )
        }
    }

    /** One day's payments, newest first. */
    fun paymentsOn(date: LocalDate, transactions: List<FinanceTransaction>, zone: ZoneId = ZoneId.systemDefault()) =
        transactions.filter { it.localDate(zone) == date }.sortedByDescending { it.dateTimeEpochMillis }

    /** The day to select when a month opens: today inside the current month, else the 1st. */
    fun defaultSelection(month: YearMonth, today: LocalDate): LocalDate =
        if (YearMonth.from(today) == month) today else month.atDay(1)

    private fun FinanceTransaction.localDate(zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(dateTimeEpochMillis).atZone(zone).toLocalDate()
}

/** The small grey line under a payment: "13:42 · UPI · Renamed · Note". */
/** "UPI · Renamed · Has note"; hand-entered payments start with their time. */
fun FinanceTransaction.metaLine(time: String? = null): String = buildList {
    time?.let(::add)
    add(paymentMethod)
    if (isRenamed) add("Renamed")
    if (note.isNotBlank()) add("Has note")
    if (hiddenFromTotals) add("Hidden")
}.joinToString(" · ")

val FinanceTransaction.isIncome: Boolean get() = type == FinanceTransactionType.INCOME

/** Why the Money screen asks for a statement, if it does. */
sealed interface ImportReminder {
    /** Nothing imported yet. */
    data object NoStatement : ImportReminder

    /** The newest statement ends on [end]; days from [fillFrom] have no bank data. */
    data class Behind(val end: LocalDate, val fillFrom: LocalDate) : ImportReminder
}

/**
 * Shown under the summary when the newest statement stops before today. Hidden when it covers
 * today, for a past month it fully covers, and for months after today.
 */
fun importReminder(month: YearMonth, statementEnd: LocalDate?, today: LocalDate): ImportReminder? = when {
    statementEnd == null -> ImportReminder.NoStatement
    !statementEnd.isBefore(today) -> null
    month.atDay(1).isAfter(today) -> null
    !month.atEndOfMonth().isAfter(statementEnd) -> null
    else -> ImportReminder.Behind(end = statementEnd, fillFrom = statementEnd.plusDays(1))
}
