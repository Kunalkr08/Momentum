package com.momentum.app.feature.finance

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.data.statement.ColumnMapping
import com.momentum.app.data.statement.StatementFormatException
import com.momentum.app.data.statement.StatementImporter
import com.momentum.app.data.statement.StatementPreview
import com.momentum.app.data.statement.StatementRow
import com.momentum.app.domain.model.FinanceTransactionType
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ImportStep { PICK, CHECK }

data class StatementImportState(
    val step: ImportStep = ImportStep.PICK,
    val isReading: Boolean = false,
    val isImporting: Boolean = false,
    val preview: StatementPreview? = null,
    /** Dedupe keys of new rows the user unticked. */
    val excluded: Set<String> = emptySet(),
    /** Titles the user typed, by dedupe key. */
    val titles: Map<String, String> = emptyMap(),
    val error: String? = null,
    /** Set once the import is saved: the last day it covers, to show in the month view. */
    val importedUpTo: LocalDate? = null,
    val importedCount: Int = 0,
) {
    val newRows: List<StatementRow> get() = preview?.newRows.orEmpty()
    val includedRows: List<StatementRow> get() = newRows.filter { it.dedupeKey !in excluded }
    val alreadyImportedCount: Int get() = preview?.alreadyImported?.size ?: 0
    val skippedCount: Int get() = preview?.statement?.skipped?.size ?: 0
    val includedOutMinor: Long get() = includedRows.filter { it.type == FinanceTransactionType.EXPENSE }.sumOf { it.amountMinor }
    val includedInMinor: Long get() = includedRows.filter { it.type == FinanceTransactionType.INCOME }.sumOf { it.amountMinor }

    fun titleOf(row: StatementRow): String = titles[row.dedupeKey] ?: row.details.title
}

/** Pick a statement → check its rows (untick, rename) → import. Nothing is saved before the last step. */
@HiltViewModel
class StatementImportViewModel @Inject constructor(
    private val importer: StatementImporter,
) : ViewModel() {
    private val _state = MutableStateFlow(StatementImportState())
    val state: StateFlow<StatementImportState> = _state.asStateFlow()
    private var uri: Uri? = null

    fun onFilePicked(picked: Uri?) {
        if (picked == null) return
        uri = picked
        read(picked, mapping = null)
    }

    fun changeColumns(mapping: ColumnMapping) {
        uri?.let { read(it, mapping) }
    }

    private fun read(picked: Uri, mapping: ColumnMapping?) {
        _state.update { it.copy(isReading = true, error = null) }
        viewModelScope.launch {
            try {
                val preview = importer.read(picked, mapping)
                _state.update {
                    it.copy(isReading = false, preview = preview, excluded = emptySet(), titles = emptyMap(), error = null)
                }
            } catch (exception: StatementFormatException) {
                _state.update { it.copy(isReading = false, preview = null, error = exception.message) }
            } catch (exception: IOException) {
                _state.update { it.copy(isReading = false, preview = null, error = "Momentum couldn't read this file.") }
            } catch (exception: SecurityException) {
                _state.update { it.copy(isReading = false, preview = null, error = "Momentum wasn't allowed to open this file.") }
            } catch (exception: RuntimeException) {
                // A damaged or unusual spreadsheet: say so rather than crash.
                _state.update {
                    it.copy(
                        isReading = false,
                        preview = null,
                        error = "Momentum couldn't read this file. Open it in Excel or Google Sheets and save it as .xlsx or .csv.",
                    )
                }
            }
        }
    }

    fun toCheck() {
        val preview = _state.value.preview ?: return
        if (preview.statement.rows.isEmpty()) {
            _state.update { it.copy(error = "No payments were found in this file.") }
            return
        }
        _state.update { it.copy(step = ImportStep.CHECK, error = null) }
    }

    fun back(): Boolean {
        if (_state.value.step == ImportStep.CHECK) {
            _state.update { it.copy(step = ImportStep.PICK) }
            return true
        }
        return false
    }

    fun toggle(key: String) {
        _state.update { state ->
            state.copy(excluded = if (key in state.excluded) state.excluded - key else state.excluded + key)
        }
    }

    fun rename(key: String, title: String) {
        _state.update { it.copy(titles = it.titles + (key to title)) }
    }

    fun import() {
        val current = _state.value
        val preview = current.preview ?: return
        if (current.isImporting) return
        _state.update { it.copy(isImporting = true, error = null) }
        viewModelScope.launch {
            try {
                val include = current.includedRows.map { it.dedupeKey }.toSet()
                val titles = current.titles.filterValues { it.isNotBlank() }
                val count = importer.import(preview, include, titles)
                _state.update {
                    it.copy(
                        isImporting = false,
                        importedCount = count,
                        importedUpTo = current.includedRows.maxOfOrNull { row -> row.date } ?: preview.statement.lastDate,
                    )
                }
            } catch (exception: IllegalArgumentException) {
                _state.update { it.copy(isImporting = false, error = exception.message ?: "Could not import these payments.") }
            }
        }
    }
}
