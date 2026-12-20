package com.momentum.app.data.statement

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.util.Locale

/** What kind of file a statement came in, judged by its bytes rather than its name. */
enum class StatementFileType(val label: String) { CSV("CSV"), XLSX("XLSX"), XLS("XLS") }

/**
 * Reads a statement file into tables, one per sheet. CSV gives one table; Excel gives one per
 * worksheet. Banks' ".xls" downloads are often an HTML table or plain text with an Excel name, so
 * those are read too.
 */
object StatementFile {
    data class Contents(val type: StatementFileType, val tables: List<StatementTable>)

    fun read(bytes: ByteArray): Contents = when {
        bytes.startsWith(ZIP) -> Contents(StatementFileType.XLSX, XlsxReader.read(bytes))
        bytes.startsWith(OLE2) -> Contents(StatementFileType.XLS, XlsReader.read(bytes))
        else -> {
            val text = decode(bytes)
            if (HtmlTable.looksLikeHtml(text)) {
                Contents(StatementFileType.XLS, HtmlTable.read(text))
            } else {
                Contents(StatementFileType.CSV, listOf(CsvTable.read(text)))
            }
        }
    }

    /** UTF-8 (or UTF-16 with a BOM) if the bytes say so, else Windows-1252, which Excel often saves. */
    fun decode(bytes: ByteArray): String {
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return String(bytes, Charsets.UTF_16LE).removePrefix("\uFEFF")
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return String(bytes, Charsets.UTF_16BE).removePrefix("\uFEFF")
        return runCatching { Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString() }
            .getOrElse { String(bytes, Charset.forName("windows-1252")) }
    }

    private val ZIP = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    private val OLE2 = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte())

    private fun ByteArray.startsWith(prefix: ByteArray) = size >= prefix.size && prefix.indices.all { this[it] == prefix[it] }
}

/** Excel's own numbers as statement text: dates as dd/MM/yyyy, amounts without float noise. */
internal object ExcelValues {
    /** Day 0 of Excel's 1900 date system (it counts a 29 Feb 1900 that never was). */
    private val EPOCH_1900 = java.time.LocalDate.of(1899, 12, 30)
    private val EPOCH_1904 = java.time.LocalDate.of(1904, 1, 1)
    private val DATE_FORMAT = java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu")

    fun date(serial: Double, date1904: Boolean): String? {
        if (serial.isNaN() || serial < 1 || serial > 2_958_465) return null
        val day = (if (date1904) EPOCH_1904 else EPOCH_1900).plusDays(kotlin.math.floor(serial).toLong())
        return day.format(DATE_FORMAT)
    }

    fun number(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return ""
        val decimal = java.math.BigDecimal(value.toString())
        val rounded = if (decimal.scale() > 4) decimal.setScale(4, java.math.RoundingMode.HALF_UP) else decimal
        return rounded.stripTrailingZeros().toPlainString()
    }

    fun number(text: String): String = text.trim().toDoubleOrNull()?.let(::number) ?: text.trim()

    /** Built-in date formats and custom ones whose code has day, month-name or year parts. */
    fun isDateFormat(formatId: Int, code: String?): Boolean {
        if (formatId in 14..22 || formatId in 45..47) return true
        if (code == null) return false
        val bare = code.replace(Regex("\"[^\"]*\"|\\[[^]]*]|\\\\."), "").lowercase(Locale.ROOT)
        return 'y' in bare || 'd' in bare || "mmm" in bare
    }
}
