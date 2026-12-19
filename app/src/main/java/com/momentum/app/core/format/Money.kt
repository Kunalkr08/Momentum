package com.momentum.app.core.format

import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionType
import java.math.BigDecimal
import java.math.BigInteger
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Rupees with Indian digit grouping: 12_345_678 paise → "₹1,23,456.78". Whole rupees drop the paise. */
fun formatRupees(amountMinor: Long): String {
    val absoluteMinor = BigInteger.valueOf(amountMinor).abs()
    val parts = absoluteMinor.divideAndRemainder(BigInteger.valueOf(100))
    val number = formatIndianDigits(parts[0].toString())
    val sign = if (amountMinor < 0) "−" else ""
    val paise = parts[1].toInt()
    return if (paise == 0) "${sign}₹$number" else "${sign}₹$number.${paise.toString().padStart(2, '0')}"
}

/** "−₹860" for money out, "+₹1,200" for money in. */
fun formatSignedRupees(transaction: FinanceTransaction): String =
    (if (transaction.type == FinanceTransactionType.EXPENSE) "−" else "+") + formatRupees(transaction.amountMinor)

/** A short amount for small spaces such as calendar cells: 742, 1.8k, 12k, 1.2L. */
fun formatCompactRupees(amountMinor: Long): String {
    val rupees = amountMinor / 100
    return when {
        rupees >= 100_000 -> trimDecimal(rupees / 100_000.0) + "L"
        rupees >= 10_000 -> "${rupees / 1000}k"
        rupees >= 1000 -> trimDecimal(rupees / 1000.0) + "k"
        else -> rupees.toString()
    }
}

private fun trimDecimal(value: Double): String =
    BigDecimal(value).setScale(1, RoundingMode.DOWN).stripTrailingZeros().toPlainString()

private fun formatIndianDigits(digits: String): String {
    if (digits.length <= 3) return digits
    val groups = mutableListOf(digits.takeLast(3))
    var remaining = digits.dropLast(3)
    while (remaining.length > 2) {
        groups.add(0, remaining.takeLast(2))
        remaining = remaining.dropLast(2)
    }
    groups.add(0, remaining)
    return groups.joinToString(",")
}

/** Parses a typed amount like "123.45" to paise; null unless positive with at most two decimals. */
fun parseRupeesToMinor(value: String): Long? =
    try {
        BigDecimal(value.trim())
            .setScale(2, RoundingMode.UNNECESSARY)
            .movePointRight(2)
            .longValueExact()
            .takeIf { it > 0 }
    } catch (exception: NumberFormatException) {
        null
    } catch (exception: ArithmeticException) {
        null
    }

fun formatFinanceDateTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(epochMillis)
        .atZone(zone)
        .format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy · h:mm a", Locale.getDefault()))

fun formatFinanceTime(epochMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    Instant.ofEpochMilli(epochMillis)
        .atZone(zone)
        .format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()))

/** "RAHUL VERMA" → "Rahul Verma"; leaves mixed case, VPAs and short codes alone. */
fun prettifyPayee(name: String): String {
    if (name.contains('@') || name.length <= 4) return name
    val letters = name.filter(Char::isLetter)
    if (letters.isEmpty() || letters.any(Char::isLowerCase)) return name
    return name.lowercase(Locale.getDefault()).split(' ').joinToString(" ") { word ->
        word.replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
}
