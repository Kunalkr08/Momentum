package com.momentum.app.data.statement

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler

/**
 * Reads an .xlsx workbook: a zip of XML parts. Only what a statement needs is read: shared
 * strings, which cell styles are dates, and each worksheet's cell values (a formula's cached
 * result, never the formula). No library: the platform's zip and SAX parser are enough.
 */
object XlsxReader {
    private const val MAX_PART_BYTES = 64L * 1024 * 1024

    fun read(bytes: ByteArray): List<StatementTable> {
        val parts = unzip(bytes)
        val workbook = parts["xl/workbook.xml"] ?: throw StatementFormatException("This Excel file has no workbook in it.")
        val sheets = WorkbookHandler().also { parse(workbook, it) }
        val targets = RelsHandler().also { handler -> parts["xl/_rels/workbook.xml.rels"]?.let { parse(it, handler) } }.targets
        val strings = SharedStringsHandler().also { handler -> parts["xl/sharedStrings.xml"]?.let { parse(it, handler) } }.strings
        val styles = StylesHandler().also { handler -> parts["xl/styles.xml"]?.let { parse(it, handler) } }

        val ordered = sheets.sheets.mapNotNull { (name, relId) ->
            val target = targets[relId] ?: return@mapNotNull null
            val path = if (target.startsWith("/")) target.drop(1) else "xl/" + target.removePrefix("./")
            parts[path]?.let { name to it }
        }.ifEmpty {
            // Files written by some tools have no relationships part: take the sheets in name order.
            parts.keys.filter { it.startsWith("xl/worksheets/") && it.endsWith(".xml") }.sorted()
                .map { it.substringAfterLast('/').removeSuffix(".xml") to parts.getValue(it) }
        }
        if (ordered.isEmpty()) throw StatementFormatException("This Excel file has no sheets in it.")
        return ordered.map { (name, xml) ->
            val handler = SheetHandler(strings, styles.dateStyles, sheets.date1904)
            parse(xml, handler)
            val rows = handler.rows()
            StatementTable(rows = rows, lines = rows.map { it.joinToString(", ") }, sheetName = name)
        }
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val parts = mutableMapOf<String, ByteArray>()
        var total = 0L
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.trimStart('/')
                val wanted = name == "xl/workbook.xml" || name == "xl/_rels/workbook.xml.rels" ||
                    name == "xl/sharedStrings.xml" || name == "xl/styles.xml" ||
                    (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))
                if (!wanted || entry.isDirectory) continue
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = zip.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_PART_BYTES * 2 || out.size() + read > MAX_PART_BYTES) {
                        throw StatementFormatException("This Excel file is too large for a bank statement.")
                    }
                    out.write(buffer, 0, read)
                }
                parts[name] = out.toByteArray()
            }
        }
        return parts
    }

    private fun parse(xml: ByteArray, handler: DefaultHandler) {
        val factory = SAXParserFactory.newInstance().apply { isNamespaceAware = true }
        // Workbook XML never needs outside entities or a DTD; refuse them.
        runCatching { factory.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        try {
            factory.newSAXParser().parse(InputSource(ByteArrayInputStream(xml)), handler)
        } catch (exception: org.xml.sax.SAXException) {
            throw StatementFormatException("This Excel file couldn't be read.")
        }
    }

    private class WorkbookHandler : DefaultHandler() {
        val sheets = mutableListOf<Pair<String, String>>()
        var date1904 = false

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            when (localName) {
                "sheet" -> {
                    val relId = (0 until attributes.length).firstOrNull { attributes.getLocalName(it) == "id" }
                        ?.let { attributes.getValue(it) }
                    sheets += (attributes.getValue("name") ?: "Sheet${sheets.size + 1}") to relId.orEmpty()
                }
                "workbookPr" -> date1904 = attributes.getValue("date1904").let { it == "1" || it == "true" }
            }
        }
    }

    private class RelsHandler : DefaultHandler() {
        val targets = mutableMapOf<String, String>()

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            if (localName == "Relationship") {
                val id = attributes.getValue("Id") ?: return
                targets[id] = attributes.getValue("Target") ?: return
            }
        }
    }

    private class SharedStringsHandler : DefaultHandler() {
        val strings = mutableListOf<String>()
        private val current = StringBuilder()
        private var inText = false
        private var inPhonetic = false

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            when (localName) {
                "si" -> current.clear()
                "rPh" -> inPhonetic = true
                "t" -> inText = !inPhonetic
            }
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            when (localName) {
                "si" -> strings += current.toString()
                "rPh" -> inPhonetic = false
                "t" -> inText = false
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inText) current.append(ch, start, length)
        }
    }

    private class StylesHandler : DefaultHandler() {
        private val customFormats = mutableMapOf<Int, String>()
        private var inCellXfs = false
        private val xfFormats = mutableListOf<Int>()

        val dateStyles: Set<Int>
            get() = xfFormats.indices.filter { ExcelValues.isDateFormat(xfFormats[it], customFormats[xfFormats[it]]) }.toSet()

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            when (localName) {
                "numFmt" -> {
                    val id = attributes.getValue("numFmtId")?.toIntOrNull() ?: return
                    customFormats[id] = attributes.getValue("formatCode").orEmpty()
                }
                "cellXfs" -> inCellXfs = true
                "xf" -> if (inCellXfs) xfFormats += attributes.getValue("numFmtId")?.toIntOrNull() ?: 0
            }
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            if (localName == "cellXfs") inCellXfs = false
        }
    }

    private class SheetHandler(
        private val strings: List<String>,
        private val dateStyles: Set<Int>,
        private val date1904: Boolean,
    ) : DefaultHandler() {
        private val cells = sortedMapOf<Int, MutableMap<Int, String>>()
        private var nextRow = 0
        private var row = 0
        private var nextColumn = 0
        private var column = 0
        private var type: String? = null
        private var style = 0
        private val value = StringBuilder()
        private var inValue = false
        private var inInline = false

        fun rows(): List<List<String>> {
            val last = cells.keys.maxOrNull() ?: return emptyList()
            return (0..last).map { index ->
                val row = cells[index] ?: return@map emptyList()
                val width = (row.keys.maxOrNull() ?: -1) + 1
                List(width) { row[it].orEmpty() }
            }
        }

        override fun startElement(uri: String, localName: String, qName: String, attributes: Attributes) {
            when (localName) {
                "row" -> {
                    row = attributes.getValue("r")?.toIntOrNull()?.minus(1) ?: nextRow
                    nextRow = row + 1
                    nextColumn = 0
                }
                "c" -> {
                    column = attributes.getValue("r")?.let(::columnIndex) ?: nextColumn
                    nextColumn = column + 1
                    type = attributes.getValue("t")
                    style = attributes.getValue("s")?.toIntOrNull() ?: 0
                    value.clear()
                }
                "v" -> inValue = true
                "is" -> inInline = true
                "t" -> if (inInline) inValue = true
            }
        }

        override fun endElement(uri: String, localName: String, qName: String) {
            when (localName) {
                "v" -> inValue = false
                "t" -> if (inInline) inValue = false
                "is" -> inInline = false
                "c" -> {
                    val text = cellText()
                    if (text.isNotEmpty() && row in 0..MAX_ROWS && column in 0..MAX_COLUMNS) {
                        cells.getOrPut(row) { mutableMapOf() }[column] = text
                    }
                }
            }
        }

        override fun characters(ch: CharArray, start: Int, length: Int) {
            if (inValue) value.append(ch, start, length)
        }

        private fun cellText(): String {
            val raw = value.toString()
            return when (type) {
                "s" -> raw.trim().toIntOrNull()?.let { strings.getOrNull(it) }.orEmpty()
                "inlineStr", "str" -> raw
                "b" -> if (raw.trim() == "1") "TRUE" else "FALSE"
                "e" -> ""
                else -> {
                    val number = raw.trim().toDoubleOrNull() ?: return raw.trim()
                    if (style in dateStyles) ExcelValues.date(number, date1904) ?: ExcelValues.number(number)
                    else ExcelValues.number(number)
                }
            }.trim()
        }

        /** "AB12" → 27. */
        private fun columnIndex(reference: String): Int? {
            var index = 0
            var letters = 0
            for (char in reference) {
                if (char in 'A'..'Z') { index = index * 26 + (char - 'A' + 1); letters++ } else break
            }
            return if (letters == 0) null else index - 1
        }
    }

    private const val MAX_ROWS = 200_000
    private const val MAX_COLUMNS = 200
}
