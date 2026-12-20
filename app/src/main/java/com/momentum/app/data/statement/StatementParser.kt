package com.momentum.app.data.statement

import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.model.FinanceTransactionSource
import com.momentum.app.domain.model.FinanceTransactionType
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale
import java.util.UUID

/** Which column holds what. -1 means the statement has no such column. */
data class ColumnMapping(
    val date: Int,
    val narration: Int,
    val debit: Int = -1,
    val credit: Int = -1,
    /** One signed or Dr/Cr-marked amount column, for statements without separate debit and credit. */
    val amount: Int = -1,
    val drCr: Int = -1,
    val balance: Int = -1,
    val reference: Int = -1,
) {
    val isUsable: Boolean
        get() = date >= 0 && narration >= 0 && (debit >= 0 || credit >= 0 || amount >= 0)
}

data class StatementRow(
    /** 1-based line number in the file. */
    val rowNumber: Int,
    val date: LocalDate,
    val narration: String,
    val type: FinanceTransactionType,
    val amountMinor: Long,
    val balanceMinor: Long?,
    val details: NarrationDetails,
    val dedupeKey: String,
    val line: String,
) {
    val id: String get() = idForDedupeKey(dedupeKey)

    fun toTransaction(
        statement: ParsedStatement,
        title: String = details.title,
        zone: ZoneId = ZoneId.systemDefault(),
    ): FinanceTransaction = FinanceTransaction(
        id = id,
        amountMinor = amountMinor,
        type = type,
        categoryId = null,
        merchant = details.title,
        // Statements carry dates only: noon keeps the day right in any zone, the row keeps file order.
        dateTimeEpochMillis = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli() + rowNumber * 1000L,
        paymentMethod = details.mode,
        isRecurring = false,
        note = "",
        source = FinanceTransactionSource.CSV_IMPORT,
        customTitle = title.trim().takeIf { it.isNotEmpty() && it != details.title },
        bankName = statement.bankName,
        accountLast4 = statement.accountLast4,
        vpa = details.vpa,
        referenceNumber = details.reference,
        narration = narration,
        balanceAfterMinor = balanceMinor,
        statementFile = statement.source,
        statementRowNumber = rowNumber,
        statementLine = line,
        dedupeKey = dedupeKey,
    )

    companion object {
        /** Every phone gives the same statement line the same id, so sync sees one payment. */
        fun idForDedupeKey(dedupeKey: String): String =
            UUID.nameUUIDFromBytes("momentum:statement:$dedupeKey".toByteArray(Charsets.UTF_8)).toString()
    }
}

data class SkippedRow(val rowNumber: Int, val reason: String)

data class ParsedStatement(
    val fileName: String,
    val bankName: String?,
    val accountLast4: String?,
    val headers: List<String>,
    val mapping: ColumnMapping,
    /** The column layout was recognised as this bank's, e.g. "Bank of India". */
    val profileName: String?,
    val rows: List<StatementRow>,
    val skipped: List<SkippedRow>,
    val fileType: StatementFileType = StatementFileType.CSV,
    /** The worksheet the payments were read from, for Excel files. */
    val sheetName: String? = null,
    /** Other worksheets that also looked like statements; only the first one is read. */
    val otherStatementSheets: List<String> = emptyList(),
) {
    /** What "Imported from" shows: the file, and the sheet when the workbook has several. */
    val source: String get() = if (sheetName != null && otherStatementSheets.isNotEmpty()) "$fileName · $sheetName" else fileName

    val firstDate: LocalDate? get() = rows.minOfOrNull { it.date }
    val lastDate: LocalDate? get() = rows.maxOfOrNull { it.date }
}

class StatementFormatException(message: String) : Exception(message)

/**
 * Turns a bank statement table into payments.
 *
 * Bank CSVs start with a preamble (bank name, account, period), so the header row is found by
 * looking for a date column and an amount column. Columns are matched by header name, which covers
 * Bank of India (Txn Date, Narration/Description, Withdrawal (Dr), Deposit (Cr), Balance) and most
 * other Indian banks; [mapping] overrides that when the user picked the columns themselves.
 */
object StatementParser {
    fun parse(text: String, fileName: String, mapping: ColumnMapping? = null): ParsedStatement =
        parse(CsvTable.read(text), fileName, mapping)

    /**
     * Reads the first sheet that has a statement header row (or, with a [mapping], the first
     * sheet with anything in it).
     */
    fun parse(contents: StatementFile.Contents, fileName: String, mapping: ColumnMapping? = null): ParsedStatement {
        val withHeader = contents.tables.filter { findHeader(it.rows) != null }
        val table = withHeader.firstOrNull()
            ?: contents.tables.takeIf { mapping != null }?.firstOrNull { t -> t.rows.any { row -> row.any { it.isNotBlank() } } }
            ?: throw StatementFormatException(
                if (contents.type == StatementFileType.CSV) {
                    "This file doesn't look like a bank statement: no date and amount columns found."
                } else {
                    "No sheet in this file looks like a bank statement: no date and amount columns found."
                },
            )
        return parse(table, fileName, mapping).copy(
            fileType = contents.type,
            sheetName = table.sheetName,
            otherStatementSheets = withHeader.drop(1).mapNotNull { it.sheetName },
        )
    }

    fun parse(table: StatementTable, fileName: String, mapping: ColumnMapping? = null): ParsedStatement {
        val headerIndex = findHeader(table.rows)
            ?: mapping?.let { table.rows.indexOfFirst { row -> row.any { it.isNotBlank() } }.takeIf { it >= 0 } }
            ?: throw StatementFormatException("This file doesn't look like a bank statement: no date and amount columns found.")
        val headers = table.rows[headerIndex]
        val columns = mapping ?: guessMapping(headers)
        if (!columns.isUsable) {
            throw StatementFormatException("Choose which columns hold the date, description and amounts.")
        }
        val preamble = table.rows.take(headerIndex).flatten().joinToString(" ") + " " + fileName
        val bankName = detectBank(preamble)
        val accountLast4 = detectAccount(preamble)

        val rows = mutableListOf<StatementRow>()
        val skipped = mutableListOf<SkippedRow>()
        val keysSeen = mutableMapOf<String, Int>()
        for (index in headerIndex + 1 until table.rows.size) {
            val cells = table.rows[index]
            val rowNumber = index + 1
            if (cells.all { it.isBlank() }) continue
            val narration = cells.getOrNull(columns.narration).orEmpty().replace(Regex("""\s+"""), " ").trim()
            val lower = narration.lowercase(Locale.ROOT)
            if (skipWords.any { it in lower } || cells.any { cell -> skipWords.any { it in cell.lowercase(Locale.ROOT) } }) {
                skipped += SkippedRow(rowNumber, "Opening or closing balance")
                continue
            }
            val date = parseDate(cells.getOrNull(columns.date).orEmpty()) ?: excelSerialDate(cells.getOrNull(columns.date).orEmpty())
            if (date == null) {
                skipped += SkippedRow(rowNumber, "No date")
                continue
            }
            val signed = amountOf(cells, columns)
            if (signed == null || signed == 0L) {
                skipped += SkippedRow(rowNumber, "No amount")
                continue
            }
            val type = if (signed < 0) FinanceTransactionType.EXPENSE else FinanceTransactionType.INCOME
            val amount = kotlin.math.abs(signed)
            val balance = cells.getOrNull(columns.balance)?.let(::parseAmountMinor)
            val details = Narration.read(narration).let { found ->
                val ref = cells.getOrNull(columns.reference)?.trim()?.takeIf { it.length >= 6 && it.any(Char::isDigit) }
                if (found.reference == null && ref != null) found.copy(reference = ref) else found
            }
            var key = details.reference?.let { "ref:${type.name}:$it" }
                ?: "csv:" + sha256("$date|$amount|${type.name}|${normalize(narration)}|${balance ?: ""}")
            // Two genuinely separate rows that look the same (same day, amount and text, no balance).
            val seen = keysSeen.merge(key, 1, Int::plus) ?: 1
            if (seen > 1) key = "$key#$seen"
            rows += StatementRow(
                rowNumber = rowNumber,
                date = date,
                narration = narration,
                type = type,
                amountMinor = amount,
                balanceMinor = balance,
                details = details,
                dedupeKey = key,
                line = table.lines.getOrElse(index) { cells.joinToString(",") },
            )
        }
        return ParsedStatement(
            fileName = fileName,
            bankName = bankName,
            accountLast4 = accountLast4,
            headers = headers,
            mapping = columns,
            profileName = if (mapping == null) bankName?.takeIf { columns.isUsable } else null,
            rows = rows,
            skipped = skipped,
        )
    }

    /** The first row, within the first 60, that names a date column and an amount column. */
    fun findHeader(rows: List<List<String>>): Int? = rows.take(60).indexOfFirst { cells ->
        val mapping = guessMapping(cells)
        mapping.isUsable
    }.takeIf { it >= 0 }

    fun guessMapping(headers: List<String>): ColumnMapping {
        val names = headers.map { it.lowercase(Locale.ROOT).replace(Regex("""[^a-z ]"""), " ").replace(Regex("""\s+"""), " ").trim() }
        fun find(vararg patterns: String, exclude: Set<Int> = emptySet()): Int =
            patterns.firstNotNullOfOrNull { pattern ->
                names.indices.firstOrNull { i -> i !in exclude && Regex(pattern).containsMatchIn(names[i]) }
            } ?: -1
        val date = find("""^(txn|tran|transaction|posting|value)? ?date$""", """^date\b""", """\bdate\b""")
        val valueDate = names.indices.filter { "value" in names[it] && "date" in names[it] }.toSet()
        val dateColumn = if (date in valueDate) {
            find("""^(txn|tran|transaction|posting) ?date""", """^date$""").takeIf { it >= 0 } ?: date
        } else {
            date
        }
        val narration = find("""narration""", """description""", """particulars""", """remarks""", """details""")
        // A "Dr/Cr" column marks the sign of a single Amount column; it is neither debit nor credit.
        val markers = names.indices.filter { Regex("""^(dr ?cr|cr ?dr)$""").matches(names[it]) }.toSet()
        val debit = find("""withdrawal""", """\bdebit\b""", """^dr\b""", """\bdr amount""", """paid out""", exclude = markers)
        val credit = find("""deposit""", """\bcredit\b""", """^cr\b""", """\bcr amount""", """paid in""", exclude = markers)
        val amount = if (debit < 0 && credit < 0) find("""amount""") else -1
        val drCr = if (amount >= 0) find("""^dr cr$""", """^cr dr$""", """dr cr""", """type""", exclude = setOf(amount)) else -1
        val balance = find("""balance""")
        val reference = find("""ref""", """chq""", """cheque""", """utr""", exclude = setOf(narration))
        return ColumnMapping(dateColumn, narration, debit, credit, amount, drCr, balance, reference)
    }

    /** Money out is negative. */
    private fun amountOf(cells: List<String>, columns: ColumnMapping): Long? {
        if (columns.amount >= 0) {
            val raw = cells.getOrNull(columns.amount).orEmpty()
            val value = parseAmountMinor(raw) ?: return null
            val marker = (cells.getOrNull(columns.drCr).orEmpty() + " " + raw).lowercase(Locale.ROOT)
            return when {
                Regex("""\b(dr|debit|d)\b""").containsMatchIn(marker) -> -kotlin.math.abs(value)
                Regex("""\b(cr|credit|c)\b""").containsMatchIn(marker) -> kotlin.math.abs(value)
                else -> value
            }
        }
        val debit = cells.getOrNull(columns.debit)?.let(::parseAmountMinor)?.let { kotlin.math.abs(it) } ?: 0L
        val credit = cells.getOrNull(columns.credit)?.let(::parseAmountMinor)?.let { kotlin.math.abs(it) } ?: 0L
        return when {
            debit > 0 && credit == 0L -> -debit
            credit > 0 && debit == 0L -> credit
            else -> null
        }
    }

    /** "1,54,000.50", "₹ 860", "860.00 Dr", "(860.00)" → paise. Blank and "-" are null. */
    fun parseAmountMinor(raw: String): Long? {
        val negative = raw.trim().startsWith("-") || (raw.trim().startsWith("(") && raw.trim().endsWith(")"))
        val digits = raw.replace(Regex("""[^0-9.]"""), "")
        if (digits.isEmpty() || digits == ".") return null
        val value = digits.toBigDecimalOrNull() ?: return null
        val minor = value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
        return if (negative) -minor else minor
    }

    private val dateFormats: List<DateTimeFormatter> = listOf(
        "d/M/uuuu", "d-M-uuuu", "d.M.uuuu", "d/M/uu", "d-M-uu", "d-MMM-uuuu", "d MMM uuuu", "d-MMM-uu",
        "d MMM uu", "d/MMM/uuuu", "uuuu-M-d", "d MMMM uuuu",
    ).map { pattern ->
        DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pattern).toFormatter(Locale.ENGLISH)
    }

    /** dd/MM/yyyy, dd-MM-yyyy, dd-MMM-yyyy, dd/MM/yy and friends; a time after the date is ignored. */
    fun parseDate(raw: String): LocalDate? {
        val value = raw.trim().substringBefore(' ').let { first ->
            // "17 Dec 2026" has spaces of its own; keep up to three words when the month is a name.
            if (raw.trim().split(' ').getOrNull(1)?.any(Char::isLetter) == true) {
                raw.trim().split(' ').take(3).joinToString(" ")
            } else {
                first
            }
        }
        if (value.isEmpty()) return null
        return dateFormats.firstNotNullOfOrNull { format -> runCatching { LocalDate.parse(value, format) }.getOrNull() }
    }

    /** A date cell Excel left as its day number (e.g. 46373), when the cell had no date format. */
    fun excelSerialDate(raw: String): LocalDate? {
        val serial = raw.trim().toDoubleOrNull() ?: return null
        if (serial < 20_000 || serial > 80_000) return null
        return LocalDate.of(1899, 12, 30).plusDays(serial.toLong())
    }

    private val skipWords = listOf("opening balance", "closing balance", "balance b/f", "balance c/f", "brought forward", "carried forward")

    private val banks = listOf(
        "bank of india" to "Bank of India", "bkid" to "Bank of India",
        "hdfc" to "HDFC Bank", "icici" to "ICICI Bank", "state bank" to "SBI", "sbin" to "SBI",
        "axis" to "Axis Bank", "utib" to "Axis Bank", "kotak" to "Kotak Bank", "bank of baroda" to "Bank of Baroda",
        "punjab national" to "PNB", "canara" to "Canara Bank", "union bank" to "Union Bank", "yes bank" to "Yes Bank",
        "idfc" to "IDFC FIRST Bank", "indusind" to "IndusInd Bank", "federal" to "Federal Bank",
    )

    private fun detectBank(text: String): String? {
        val lower = text.lowercase(Locale.ROOT)
        // "Bank of India" must not match inside "State Bank of India" or "Union Bank of India".
        val withoutLonger = lower.replace("state bank of india", "state bank").replace("union bank of india", "union bank")
            .replace("central bank of india", "central bank")
        return banks.firstOrNull { (needle, _) -> needle in withoutLonger }?.second
    }

    /** The last four digits of the account number in the preamble, e.g. "Account No: 1234XXXXXX3107". */
    private fun detectAccount(text: String): String? =
        Regex("""(?i)(?:a/?c|account)(?:\s*(?:no|number|#))?\.?\s*[:\-]?\s*([0-9Xx*]{6,20})""").find(text)
            ?.groupValues?.get(1)?.takeLast(4)?.takeIf { it.all(Char::isDigit) }

    private fun normalize(text: String): String = text.lowercase(Locale.ROOT).replace(Regex("""[^a-z0-9]"""), "")

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }.take(32)
}
