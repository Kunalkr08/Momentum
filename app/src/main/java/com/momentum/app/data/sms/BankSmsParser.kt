package com.momentum.app.data.sms

import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionSource
import com.momentum.app.domain.model.FinanceTransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

/** What a bank transaction SMS says, before it becomes a [FinanceTransaction]. */
data class ParsedBankSms(
    val bank: BankSender,
    val type: FinanceTransactionType,
    val amountMinor: Long,
    val accountLast4: String?,
    /** The payee's or payer's name as the bank wrote it, or their VPA when no name is given. */
    val payee: String?,
    /** The UPI ID (VPA) on the other side, when the SMS has one. */
    val vpa: String?,
    val referenceNumber: String?,
    val mode: String,
    /** The date written in the message, when there is one. */
    val transactionDate: LocalDate?,
    val epochMillis: Long,
    val dedupeKey: String,
    val sender: String,
    val body: String,
) {
    /**
     * The id comes from the dedupe key, so every phone that reads this SMS gives the payment the
     * same id and sync treats them as one record instead of two.
     */
    fun toTransaction(id: String = idForDedupeKey(dedupeKey)): FinanceTransaction =
        FinanceTransaction(
            id = id,
            amountMinor = amountMinor,
            type = type,
            categoryId = null,
            merchant = payee ?: if (type == FinanceTransactionType.EXPENSE) "Paid via $mode" else "Received via $mode",
            dateTimeEpochMillis = epochMillis,
            paymentMethod = mode,
            isRecurring = false,
            note = "",
            source = FinanceTransactionSource.SMS,
            bankName = bank.bankName,
            accountLast4 = accountLast4,
            counterparty = vpa,
            referenceNumber = referenceNumber,
            rawSms = body,
            smsSender = sender,
            dedupeKey = dedupeKey,
        )

    companion object {
        fun idForDedupeKey(dedupeKey: String): String =
            UUID.nameUUIDFromBytes("momentum:sms:$dedupeKey".toByteArray(Charsets.UTF_8)).toString()
    }
}

/**
 * Reads Indian bank transaction SMS.
 *
 * The message must come from a known bank sender ([BankSenders]); then generic rules pull out
 * the amount, debit or credit, account, payee, reference and date. A few bank-specific shapes
 * (Axis `UPI/P2A/<ref>/<name>`, ICICI `; NAME credited`, SBI `trf to NAME`,
 * Bank of India `credited to NAME via UPI`) are handled first.
 * OTPs, payment requests, failed or declined payments, reminders of future debits and
 * balance-only alerts are skipped.
 */
object BankSmsParser {
    private val skipPatterns = listOf(
        Regex("""\botp\b"""),
        Regex("""one[ -]time password"""),
        Regex("""verification code"""),
        Regex("""\b(has |have )?request(ed|ing)\b"""),
        Regex("""\bcollect request\b"""),
        Regex("""\b(declined|failed|unsuccessful|rejected|not processed|could not be processed)\b"""),
        Regex("""\binsufficient\b"""),
        Regex("""\bwill be (auto[- ]?)?debited\b"""),
        Regex("""\bis due\b|\bdue (on|by|date)\b|\bpayment due\b"""),
    )

    private val debitWords = Regex(
        """\b(debited|spent|sent|paid|withdrawn|purchased?|transferred|debit of|debit for|txn of)\b""",
    )
    private val creditWords = Regex("""\b(credited|received|deposited|refunded|refund of|credit of)\b""")

    private val currencyAmount = Regex(
        """(?i)(?:\brs\.?|\binr|₹)\s*:?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
    )
    private val verbAmount = Regex(
        """(?i)\b(?:debited|credited)\s+(?:by|for|with)\s+(?:rs\.?|inr|₹)?\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)""",
    )
    private val balanceContext = Regex("""(?i)(bal|balance|limit|avl|available)[^0-9]{0,12}$""")

    private val accountPattern = Regex(
        """(?i)\b(?:a/c|acct|account|ac|card)\s*(?:no\.?|number)?\s*(?:ending(?:\s+(?:with|in))?)?\s*[:\-]?\s*[x*•.]*\s*(\d{3,})""",
    )

    private val referencePatterns = listOf(
        Regex("""(?i)\bUPI/[A-Z0-9]+/(\d{9,})"""),
        Regex("""(?i)\b(?:upi\s*ref(?:\s*no)?|imps\s*ref(?:\s*no)?|ref(?:erence)?\s*(?:no|number|#)?|refno|utr(?:\s*no)?|rrn|txn\s*id|transaction\s*id)\s*[:.\-]?\s*([A-Za-z]{0,6}\d{6,})"""),
        Regex("""(?i)\bUPI\s*[:(]?\s*(\d{9,})"""),
    )

    private val vpaPattern = Regex("""([A-Za-z0-9._\-]{2,}@[A-Za-z]{2,})(?![A-Za-z.]*\.[A-Za-z])""")

    private val expensePayeePatterns = listOf(
        Regex("""(?i)\bto\s+VPA\s+([\w.\-]+@[A-Za-z]+)"""),
        Regex("""(?i)\bUPI/[A-Z0-9]+/\d+/([^/\n]+?)(?=\s+Not you|\s*/|\s*\.|\s*$)"""),
        Regex(""";\s*([A-Za-z0-9 .&'\-]+?)\s+credited""", RegexOption.IGNORE_CASE),
        Regex("""(?i)\btrf to\s+([A-Za-z0-9 .&'\-]+?)\s+(?:Ref(?:no)?|on)\b"""),
        Regex("""(?i)\bto\s+([A-Za-z0-9 .&'@_\-]+?)\s+(?:on|via)\b"""),
        Regex("""(?i)\bat\s+([A-Za-z0-9 .&'*_\-]+?)(?:\s+(?:on|via|using|ref|txn)\b|\.\s|\.$)"""),
    )
    private val incomePayeePatterns = listOf(
        Regex("""(?i)\b(?:from|by)\s+VPA\s+([\w.\-]+@[A-Za-z]+)"""),
        Regex("""(?i)\bUPI/[A-Z0-9]+/\d+/([^/\n]+?)(?=\s+Not you|\s*/|\s*\.|\s*$)"""),
        Regex("""(?i)\bfrom\s+([A-Za-z0-9 .&'@_\-]+?)(?:\s*\(|\s+on\b|\s+via\b|\s+ref\b|\s+upi\b|\s+-|\.|$)"""),
        Regex("""(?i)\bby\s+([A-Za-z][A-Za-z .&'\-]+?)\s+(?:on|via|ref)\b"""),
    )

    private val numericDate = Regex("""\b(\d{1,2})[/-](\d{1,2})[/-](\d{2,4})\b""")
    private val isoDate = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")
    private val namedMonthDate = Regex("""(?i)\b(\d{1,2})[- ]?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[- ,]?(\d{2,4})\b""")
    private val monthNames = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** Parses one SMS, or returns null when it is not a completed bank transaction. */
    fun parse(
        sender: String,
        body: String,
        receivedAtEpochMillis: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): ParsedBankSms? {
        val bank = BankSenders.match(sender) ?: return null
        val text = body.replace(Regex("""\s+"""), " ").trim()
        val lower = text.lowercase(Locale.ROOT)
        if (skipPatterns.any { it.containsMatchIn(lower) }) return null

        val type = transactionType(lower) ?: return null
        val amountMinor = amount(text) ?: return null
        if (amountMinor <= 0) return null

        val vpa = vpaPattern.find(text)?.groupValues?.get(1)
        val payee = payee(text, type) ?: vpa
        val reference = referencePatterns.firstNotNullOfOrNull { it.find(text)?.groupValues?.get(1) }
        val receivedAt = Instant.ofEpochMilli(receivedAtEpochMillis).atZone(zone)
        val writtenDate = date(text, receivedAt.toLocalDate())
        val epochMillis = if (writtenDate != null && writtenDate != receivedAt.toLocalDate()) {
            writtenDate.atTime(receivedAt.toLocalTime()).atZone(zone).toInstant().toEpochMilli()
        } else {
            receivedAtEpochMillis
        }
        return ParsedBankSms(
            bank = bank,
            type = type,
            amountMinor = amountMinor,
            accountLast4 = accountPattern.find(text)?.groupValues?.get(1)?.takeLast(4),
            payee = payee,
            vpa = vpa,
            referenceNumber = reference,
            mode = mode(lower, reference),
            transactionDate = writtenDate,
            epochMillis = epochMillis,
            dedupeKey = dedupeKey(bank, type, reference, text),
            sender = sender.trim(),
            body = body.trim(),
        )
    }

    /** The earliest debit or credit word decides; a balance alert has neither. */
    private fun transactionType(lower: String): FinanceTransactionType? {
        // "credit card" names a card, not money coming in.
        val withoutCardNames = lower.replace("credit card", "card").replace("debit card", "card")
        val debit = debitWords.find(withoutCardNames)?.range?.first
        val credit = creditWords.find(withoutCardNames)?.range?.first
        return when {
            debit == null && credit == null -> null
            credit == null -> FinanceTransactionType.EXPENSE
            debit == null -> FinanceTransactionType.INCOME
            debit < credit -> FinanceTransactionType.EXPENSE
            else -> FinanceTransactionType.INCOME
        }
    }

    private fun amount(text: String): Long? {
        val currency = currencyAmount.findAll(text).firstOrNull { match ->
            !balanceContext.containsMatchIn(text.substring(0, match.range.first))
        }
        val raw = currency?.groupValues?.get(1) ?: verbAmount.find(text)?.groupValues?.get(1) ?: return null
        return parseAmountMinor(raw)
    }

    internal fun parseAmountMinor(raw: String): Long? =
        try {
            BigDecimal(raw.replace(",", "").trimEnd('.'))
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
                .longValueExact()
        } catch (exception: NumberFormatException) {
            null
        } catch (exception: ArithmeticException) {
            null
        }

    private fun payee(text: String, type: FinanceTransactionType): String? {
        val patterns = if (type == FinanceTransactionType.EXPENSE) expensePayeePatterns else incomePayeePatterns
        return patterns.firstNotNullOfOrNull { pattern ->
            pattern.find(text)?.groupValues?.get(1)?.let(::cleanPayee)
        }
    }

    private fun cleanPayee(raw: String): String? {
        val cleaned = raw.trim().trim('.', ',', ';', ':', '-', '*').replace(Regex("""\s+"""), " ").trim()
        val lower = cleaned.lowercase(Locale.ROOT)
        if (cleaned.length < 2 || cleaned.length > 48) return null
        if (cleaned.none(Char::isLetter)) return null
        if (Regex("""\b(a/c|acct|account|your|bank|card)\b""").containsMatchIn(lower)) return null
        // "by UPI ref", "by NEFT": the channel, not a person.
        if (lower in setOf("upi", "neft", "imps", "rtgs", "atm", "pos", "ach", "nach", "cash", "cheque", "clg")) return null
        return cleaned
    }

    /** UPI references are 12 digits; when the text names no channel, that is the best hint. */
    private fun mode(lower: String, reference: String?): String = when {
        Regex("""\bupi\b""").containsMatchIn(lower) || "@" in lower -> "UPI"
        Regex("""\bneft\b""").containsMatchIn(lower) -> "NEFT"
        Regex("""\bimps\b""").containsMatchIn(lower) -> "IMPS"
        Regex("""\brtgs\b""").containsMatchIn(lower) -> "RTGS"
        Regex("""\b(atm|withdrawn)\b""").containsMatchIn(lower) -> "ATM"
        Regex("""\b(nach|ach|auto[- ]?debit|autopay|e-?mandate|mandate|standing instruction)\b""").containsMatchIn(lower) -> "Auto-debit"
        "credit card" in lower -> "Credit card"
        "debit card" in lower -> "Debit card"
        Regex("""\bpos\b""").containsMatchIn(lower) -> "Card"
        Regex("""\bcard\b""").containsMatchIn(lower) -> "Card"
        reference?.length == 12 -> "UPI"
        else -> "Bank"
    }

    private fun date(text: String, near: LocalDate): LocalDate? {
        isoDate.find(text)?.let { m ->
            safeDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { return it.near(near) }
        }
        namedMonthDate.find(text)?.let { m ->
            val month = monthNames.indexOf(m.groupValues[2].lowercase(Locale.ROOT).take(3)) + 1
            safeDate(fullYear(m.groupValues[3]), month, m.groupValues[1].toInt())?.let { return it.near(near) }
        }
        numericDate.find(text)?.let { m ->
            safeDate(fullYear(m.groupValues[3]), m.groupValues[2].toInt(), m.groupValues[1].toInt())?.let { return it.near(near) }
        }
        return null
    }

    /** A written date far from when the SMS arrived is more likely a typo or another number. */
    private fun LocalDate.near(received: LocalDate): LocalDate? =
        takeIf { !it.isAfter(received.plusDays(1)) && !it.isBefore(received.minusDays(45)) }

    private fun fullYear(raw: String): Int = raw.toInt().let { if (raw.length == 2) 2000 + it else it }

    private fun safeDate(year: Int, month: Int, day: Int): LocalDate? =
        try {
            LocalDate.of(year, month, day)
        } catch (exception: DateTimeException) {
            null
        }

    /**
     * The bank's reference identifies a payment across repeated or forwarded messages; without
     * one, the message text itself does. The same SMS from the inbox and from the live receiver
     * always gets the same key.
     */
    private fun dedupeKey(bank: BankSender, type: FinanceTransactionType, reference: String?, text: String): String =
        if (reference != null) {
            "ref:${type.name}:$reference"
        } else {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("${bank.code}|$text".toByteArray(Charsets.UTF_8))
            "sms:" + digest.joinToString("") { "%02x".format(it) }
        }
}
