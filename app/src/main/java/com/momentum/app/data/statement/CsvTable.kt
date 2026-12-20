package com.momentum.app.data.statement

/**
 * A statement file read as rows of cells. The CSV, Excel and HTML readers all produce this, and
 * [StatementParser] works on the table alone.
 */
data class StatementTable(
    val rows: List<List<String>>,
    val lines: List<String>,
    /** The worksheet's name, for Excel files. */
    val sheetName: String? = null,
)

/** Reads CSV text: quoted cells, doubled quotes, commas or line breaks inside quotes, CRLF, a BOM. */
object CsvTable {
    fun read(text: String): StatementTable {
        val clean = text.removePrefix("\uFEFF")
        val delimiter = detectDelimiter(clean)
        val rows = mutableListOf<List<String>>()
        val lines = mutableListOf<String>()
        val cell = StringBuilder()
        val raw = StringBuilder()
        var row = mutableListOf<String>()
        var quoted = false
        var i = 0
        fun endRow() {
            row.add(cell.toString().trim())
            cell.clear()
            rows.add(row)
            lines.add(raw.toString().trimEnd('\r'))
            raw.clear()
            row = mutableListOf()
        }
        while (i < clean.length) {
            val c = clean[i]
            when {
                quoted && c == '"' && clean.getOrNull(i + 1) == '"' -> {
                    cell.append('"'); raw.append("\"\""); i++
                }
                c == '"' -> { quoted = !quoted; raw.append(c) }
                !quoted && c == delimiter -> { row.add(cell.toString().trim()); cell.clear(); raw.append(c) }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && clean.getOrNull(i + 1) == '\n') i++
                    endRow()
                }
                else -> { cell.append(c); raw.append(c) }
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty() || raw.isNotEmpty()) endRow()
        return StatementTable(rows, lines)
    }

    /** Comma unless the file's lines split more evenly on semicolons or tabs. */
    private fun detectDelimiter(text: String): Char {
        val sample = text.lineSequence().take(60).toList()
        return listOf(',', ';', '\t').maxByOrNull { d -> sample.sumOf { line -> line.count { it == d } } } ?: ','
    }
}
