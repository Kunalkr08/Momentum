package com.momentum.app.data.statement

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A cell for the fixtures below. */
sealed interface Cell {
    data class Text(val value: String) : Cell
    data class Num(val value: Double) : Cell
    data class Date(val value: LocalDate) : Cell
    /** A formula with Excel's cached result. */
    data class Formula(val formula: String, val cached: Double) : Cell
    data class FormulaText(val formula: String, val cached: String) : Cell
    data object Blank : Cell
}

fun serial(date: LocalDate): Double = ChronoUnit.DAYS.between(LocalDate.of(1899, 12, 30), date).toDouble()

/** Writes small .xlsx workbooks the way Excel does: shared strings, a date style, formulas with cached values. */
object XlsxFixture {
    fun build(sheets: List<Pair<String, List<List<Cell>>>>, date1904: Boolean = false): ByteArray {
        val shared = mutableListOf<String>()
        fun sharedIndex(text: String) = shared.indexOf(text).takeIf { it >= 0 } ?: shared.add(text).let { shared.size - 1 }
        val sheetXml = sheets.map { (_, rows) ->
            buildString {
                append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
                rows.forEachIndexed { r, cells ->
                    if (cells.all { it == Cell.Blank }) return@forEachIndexed // Excel leaves empty rows out.
                    append("""<row r="${r + 1}">""")
                    cells.forEachIndexed { c, cell ->
                        val ref = columnName(c) + (r + 1)
                        when (cell) {
                            is Cell.Text -> append("""<c r="$ref" t="s"><v>${sharedIndex(cell.value)}</v></c>""")
                            is Cell.Num -> append("""<c r="$ref"><v>${cell.value}</v></c>""")
                            is Cell.Date -> append("""<c r="$ref" s="1"><v>${serial(cell.value) - if (date1904) 1462 else 0}</v></c>""")
                            is Cell.Formula -> append("""<c r="$ref"><f>${cell.formula}</f><v>${cell.cached}</v></c>""")
                            is Cell.FormulaText -> append("""<c r="$ref" t="str"><f>${cell.formula}</f><v>${escape(cell.cached)}</v></c>""")
                            Cell.Blank -> Unit
                        }
                    }
                    append("</row>")
                }
                append("</sheetData></worksheet>")
            }
        }
        val parts = linkedMapOf(
            "[Content_Types].xml" to """<?xml version="1.0"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"/>""",
            "xl/workbook.xml" to buildString {
                append("""<?xml version="1.0"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" """)
                append("""xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
                if (date1904) append("""<workbookPr date1904="1"/>""")
                append("<sheets>")
                sheets.forEachIndexed { i, (name, _) -> append("""<sheet name="${escape(name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""") }
                append("</sheets></workbook>")
            },
            "xl/_rels/workbook.xml.rels" to buildString {
                append("""<?xml version="1.0"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
                sheets.indices.forEach { i ->
                    append("""<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>""")
                }
                append("</Relationships>")
            },
            "xl/styles.xml" to """<?xml version="1.0"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
                """<numFmts count="1"><numFmt numFmtId="164" formatCode="dd\-mmm\-yyyy"/></numFmts>""" +
                """<cellXfs count="2"><xf numFmtId="0"/><xf numFmtId="164" applyNumberFormat="1"/></cellXfs></styleSheet>""",
        )
        sheetXml.forEachIndexed { i, xml -> parts["xl/worksheets/sheet${i + 1}.xml"] = xml }
        parts["xl/sharedStrings.xml"] = buildString {
            append("""<?xml version="1.0"?><sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
            shared.forEach { append("<si><t xml:space=\"preserve\">${escape(it)}</t></si>") }
            append("</sst>")
        }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            parts.forEach { (name, text) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(text.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun columnName(index: Int): String {
        var n = index + 1
        val name = StringBuilder()
        while (n > 0) { name.insert(0, 'A' + (n - 1) % 26); n = (n - 1) / 26 }
        return name.toString()
    }

    private fun escape(text: String) = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}

/**
 * Writes small Excel 97–2003 (.xls) workbooks: a compound file holding a BIFF8 Workbook stream
 * with a shared string table (split across a CONTINUE record), and LABELSST, LABEL, NUMBER, RK,
 * MULRK and FORMULA (+STRING) cells.
 */
object XlsFixture {
    private const val DATE_XF = 1

    fun build(sheetName: String, rows: List<List<Cell>>, splitSstAfterBytes: Int = 40): ByteArray =
        compoundFile(workbook(sheetName, rows, splitSstAfterBytes))

    private class Writer {
        val out = ByteArrayOutputStream()
        fun record(type: Int, body: ByteArray) {
            out.write(le16(type)); out.write(le16(body.size)); out.write(body)
        }
        val size get() = out.size()
    }

    private fun workbook(sheetName: String, rows: List<List<Cell>>, split: Int): ByteArray {
        val strings = rows.flatten().filterIsInstance<Cell.Text>().map { it.value }.distinct()
        val globals = Writer()
        globals.record(0x0809, bof(0x0005))
        globals.record(0x041E, le16(164) + xlString("dd-mmm-yyyy"))
        globals.record(0x00E0, xf(0)) // 0: General
        globals.record(0x00E0, xf(164)) // 1: a date
        val boundSheetAt = globals.size
        globals.record(0x0085, ByteArray(4) + byteArrayOf(0, 0) + byteArrayOf(sheetName.length.toByte(), 0) + sheetName.toByteArray(Charsets.ISO_8859_1))
        // SST: total, unique, then the strings, as 8-bit characters. The table is split into a
        // CONTINUE record in the middle of a string, which then starts with its own flags byte.
        val sst = ByteArrayOutputStream()
        sst.write(le32(strings.size)); sst.write(le32(strings.size))
        val bodies = mutableListOf<ByteArray>()
        var splitDone = false
        strings.forEach { s ->
            val chars = s.toByteArray(Charsets.ISO_8859_1)
            val header = le16(chars.size) + byteArrayOf(0)
            if (!splitDone && sst.size() + header.size + chars.size > split && chars.size > 4) {
                sst.write(header)
                val firstPart = maxOf(1, split - sst.size()).coerceAtMost(chars.size - 1)
                sst.write(chars, 0, firstPart)
                bodies += sst.toByteArray()
                sst.reset()
                sst.write(0) // continuation flags: 8-bit characters
                sst.write(chars, firstPart, chars.size - firstPart)
                splitDone = true
            } else {
                sst.write(header); sst.write(chars)
            }
        }
        bodies += sst.toByteArray()
        globals.record(0x00FC, bodies.first())
        bodies.drop(1).forEach { globals.record(0x003C, it) }
        globals.record(0x000A, ByteArray(0))

        val sheet = Writer()
        sheet.record(0x0809, bof(0x0010))
        rows.forEachIndexed { r, cells ->
            var c = 0
            while (c < cells.size) {
                val cell = cells[c]
                // Two whole numbers side by side are stored as one MULRK, as Excel does.
                val nextCell = cells.getOrNull(c + 1)
                if (cell is Cell.Num && nextCell is Cell.Num && cell.value % 1 == 0.0 && nextCell.value % 1 == 0.0) {
                    sheet.record(0x00BD, le16(r) + le16(c) + le16(0) + le32(rkInt(cell.value)) + le16(0) + le32(rkInt(nextCell.value)) + le16(c + 1))
                    c += 2
                    continue
                }
                when (cell) {
                    is Cell.Text -> if (cell.value.startsWith("label:")) {
                        sheet.record(0x0204, le16(r) + le16(c) + le16(0) + xlString(cell.value.removePrefix("label:")))
                    } else {
                        sheet.record(0x00FD, le16(r) + le16(c) + le16(0) + le32(strings.indexOf(cell.value)))
                    }
                    is Cell.Num -> if (cell.value % 1 == 0.0 && kotlin.math.abs(cell.value) < 1e8) {
                        sheet.record(0x027E, le16(r) + le16(c) + le16(0) + le32(rkInt(cell.value)))
                    } else if ((cell.value * 100) % 1 == 0.0 && kotlin.math.abs(cell.value) < 1e6) {
                        sheet.record(0x027E, le16(r) + le16(c) + le16(0) + le32(rkInt(cell.value * 100) or 0x01))
                    } else {
                        sheet.record(0x0203, le16(r) + le16(c) + le16(0) + le64(cell.value))
                    }
                    is Cell.Date -> sheet.record(0x0203, le16(r) + le16(c) + le16(DATE_XF) + le64(serial(cell.value)))
                    is Cell.Formula -> sheet.record(0x0006, le16(r) + le16(c) + le16(0) + le64(cell.cached) + ByteArray(6) + le16(0))
                    is Cell.FormulaText -> {
                        val result = byteArrayOf(0, 0, 0, 0, 0, 0, 0xFF.toByte(), 0xFF.toByte())
                        sheet.record(0x0006, le16(r) + le16(c) + le16(0) + result + ByteArray(6) + le16(0))
                        sheet.record(0x0207, xlString(cell.cached))
                    }
                    Cell.Blank -> Unit
                }
                c++
            }
        }
        sheet.record(0x000A, ByteArray(0))

        val stream = globals.out.toByteArray() + sheet.out.toByteArray()
        // Point BOUNDSHEET at the sheet's BOF.
        ByteBuffer.wrap(stream).order(ByteOrder.LITTLE_ENDIAN).putInt(boundSheetAt + 4, globals.size)
        // Pad past the 4096-byte mini-stream cutoff, as real workbooks are.
        return if (stream.size >= 4096) stream else stream + ByteArray(4096 - stream.size)
    }

    private fun compoundFile(workbook: ByteArray): ByteArray {
        val sector = 512
        val streamSectors = (workbook.size + sector - 1) / sector
        require(streamSectors <= 126) { "Fixture too large" }
        val header = ByteBuffer.allocate(sector).order(ByteOrder.LITTLE_ENDIAN)
        header.put(byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(), 0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()))
        header.position(0x18); header.putShort(0x3E); header.putShort(3); header.putShort(0xFFFE.toShort())
        header.putShort(9); header.putShort(6)
        header.position(0x2C); header.putInt(1) // FAT sectors
        header.putInt(1) // first directory sector
        header.putInt(0)
        header.putInt(4096) // mini stream cutoff
        header.putInt(-2); header.putInt(0) // no mini FAT
        header.putInt(-2); header.putInt(0) // no DIFAT sectors
        header.putInt(0) // DIFAT[0]: the FAT is sector 0
        repeat(108) { header.putInt(-1) }

        val fat = ByteBuffer.allocate(sector).order(ByteOrder.LITTLE_ENDIAN)
        fat.putInt(-3) // sector 0: FAT
        fat.putInt(-2) // sector 1: directory
        for (i in 0 until streamSectors) fat.putInt(if (i == streamSectors - 1) -2 else 2 + i + 1)
        while (fat.hasRemaining()) fat.putInt(-1)

        val dir = ByteBuffer.allocate(sector).order(ByteOrder.LITTLE_ENDIAN)
        fun entry(index: Int, name: String, type: Int, child: Int, start: Int, size: Int) {
            val base = index * 128
            val nameBytes = (name + "\u0000").toByteArray(Charsets.UTF_16LE)
            dir.position(base); dir.put(nameBytes)
            dir.putShort(base + 0x40, nameBytes.size.toShort())
            dir.put(base + 0x42, type.toByte())
            dir.put(base + 0x43, 1)
            dir.putInt(base + 0x44, -1); dir.putInt(base + 0x48, -1); dir.putInt(base + 0x4C, child)
            dir.putInt(base + 0x74, start); dir.putInt(base + 0x78, size)
        }
        entry(0, "Root Entry", 5, 1, -2, 0)
        entry(1, "Workbook", 2, -1, 2, workbook.size)
        entry(2, "", 0, -1, -1, 0)
        entry(3, "", 0, -1, -1, 0)

        val padded = workbook + ByteArray(streamSectors * sector - workbook.size)
        return header.array() + fat.array() + dir.array() + padded
    }

    private fun bof(kind: Int) = le16(0x0600) + le16(kind) + ByteArray(12)
    private fun xf(format: Int) = le16(0) + le16(format) + ByteArray(16)
    private fun xlString(text: String) = le16(text.length) + byteArrayOf(0) + text.toByteArray(Charsets.ISO_8859_1)
    private fun rkInt(value: Double) = (Math.round(value).toInt() shl 2) or 0x02
    private fun le16(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte())
    private fun le32(v: Int) = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
    private fun le64(v: Double) = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putDouble(v).array()
}
