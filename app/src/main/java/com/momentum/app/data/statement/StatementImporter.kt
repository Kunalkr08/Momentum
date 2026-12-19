package com.momentum.app.data.statement

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.momentum.app.domain.repository.FinanceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.nio.charset.Charset
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** A statement read and checked against what is already stored, before anything is saved. */
data class StatementPreview(
    val statement: ParsedStatement,
    /** Dedupe keys of rows Momentum already has; importing again leaves those untouched. */
    val alreadyImported: Set<String>,
) {
    val newRows: List<StatementRow> get() = statement.rows.filter { it.dedupeKey !in alreadyImported }
}

/**
 * Reads a statement the user picked with the system file picker and saves the rows they keep.
 * The file is read once on the phone and never stored or uploaded; only the payments are saved.
 */
@Singleton
class StatementImporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val finance: FinanceRepository,
    private val dataStore: DataStore<Preferences>,
) {
    suspend fun read(uri: Uri, mapping: ColumnMapping? = null): StatementPreview = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            val data = input.readBytes()
            if (data.size > MAX_FILE_BYTES) throw StatementFormatException("This file is too large for a bank statement.")
            data
        } ?: throw StatementFormatException("Momentum couldn't open this file.")
        val fileName = displayName(uri) ?: "statement.csv"
        preview(decode(bytes), fileName, mapping)
    }

    /** Parses [text]; uses the user's remembered column choice for this bank when there is one. */
    suspend fun preview(text: String, fileName: String, mapping: ColumnMapping? = null): StatementPreview {
        val first = StatementParser.parse(text, fileName, mapping)
        val statement = if (mapping == null) {
            rememberedMapping(first)?.let { saved -> runCatching { StatementParser.parse(text, fileName, saved) }.getOrNull() }
                ?: first
        } else {
            rememberMapping(first, mapping)
            first
        }
        val existing = finance.existingDedupeKeys(statement.rows.map { it.dedupeKey })
        return StatementPreview(statement, existing)
    }

    /** Saves the chosen rows, with any titles the user typed. Returns how many were new. */
    suspend fun import(
        preview: StatementPreview,
        include: Set<String>,
        titles: Map<String, String> = emptyMap(),
    ): Int {
        val rows = preview.newRows.filter { it.dedupeKey in include }
        val transactions = rows.map { row ->
            row.toTransaction(preview.statement, titles[row.dedupeKey] ?: row.details.title)
        }
        return finance.addImportedTransactions(transactions)
    }

    private suspend fun rememberedMapping(statement: ParsedStatement): ColumnMapping? {
        val saved = dataStore.data.first()[mappingKey(statement)] ?: return null
        return decodeMapping(saved)
    }

    private suspend fun rememberMapping(statement: ParsedStatement, mapping: ColumnMapping) {
        dataStore.edit { it[mappingKey(statement)] = encodeMapping(mapping) }
    }

    /** One remembered layout per bank and header row, so a different export format isn't misread. */
    private fun mappingKey(statement: ParsedStatement) = stringPreferencesKey(
        "statement_columns_" + (statement.bankName ?: "any") + "_" +
            statement.headers.joinToString("|").lowercase().hashCode(),
    )

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    companion object {
        const val MAX_FILE_BYTES = 10 * 1024 * 1024

        /** UTF-8 if the bytes are valid UTF-8, else Windows-1252 (what Excel often saves). */
        fun decode(bytes: ByteArray): String {
            val decoder = Charsets.UTF_8.newDecoder()
            return runCatching { decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString() }
                .getOrElse { String(bytes, Charset.forName("windows-1252")) }
        }

        fun encodeMapping(m: ColumnMapping): String =
            listOf(m.date, m.narration, m.debit, m.credit, m.amount, m.drCr, m.balance, m.reference).joinToString(",")

        fun decodeMapping(value: String): ColumnMapping? {
            val v = value.split(',').mapNotNull { it.toIntOrNull() }
            if (v.size != 8) return null
            return ColumnMapping(v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7]).takeIf { it.isUsable }
        }
    }
}
