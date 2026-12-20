package com.momentum.app.data.statement

import java.util.Locale

/** Reads the tables of an HTML page, which several banks save with an ".xls" name. */
object HtmlTable {
    fun looksLikeHtml(text: String): Boolean {
        val start = text.trimStart().take(2048).lowercase(Locale.ROOT)
        return (start.startsWith("<") || "<html" in start) && "<table" in text.lowercase(Locale.ROOT)
    }

    private val tableRegex = Regex("(?is)<table\\b.*?</table\\s*>")
    private val rowRegex = Regex("(?is)<tr\\b[^>]*>(.*?)(?=<tr\\b|</table|$)")
    private val cellRegex = Regex("(?is)<t[dh]\\b[^>]*>(.*?)(?=<t[dh]\\b|</tr|$)")

    fun read(text: String): List<StatementTable> {
        val tables = tableRegex.findAll(text).map { it.value }.toList().ifEmpty { listOf(text) }
        return tables.mapIndexed { index, table ->
            val rows = rowRegex.findAll(table).map { row ->
                cellRegex.findAll(row.groupValues[1]).map { cleanCell(it.groupValues[1]) }.toList()
            }.toList()
            StatementTable(
                rows = rows,
                lines = rows.map { it.joinToString(", ") },
                sheetName = if (tables.size > 1) "Table ${index + 1}" else null,
            )
        }
    }

    private fun cleanCell(html: String): String = decodeEntities(
        html.replace(Regex("(?is)</t[dh]\\s*>.*"), "")
            .replace(Regex("(?i)<br\\s*/?>"), " ")
            .replace(Regex("(?s)<[^>]*>"), ""),
    ).replace(' ', ' ').replace(Regex("\\s+"), " ").trim()

    private fun decodeEntities(text: String): String =
        Regex("&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);").replace(text) { match ->
            val entity = match.groupValues[1]
            when {
                entity.startsWith("#x") || entity.startsWith("#X") ->
                    entity.drop(2).toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: match.value
                entity.startsWith("#") -> entity.drop(1).toIntOrNull()?.let { String(Character.toChars(it)) } ?: match.value
                else -> when (entity.lowercase(Locale.ROOT)) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    "nbsp" -> " "
                    else -> match.value
                }
            }
        }
}
