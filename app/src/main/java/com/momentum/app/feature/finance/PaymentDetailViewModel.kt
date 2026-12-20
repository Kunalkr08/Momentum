package com.momentum.app.feature.finance

import android.database.sqlite.SQLiteException
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.FinanceTransaction
import com.momentum.app.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PaymentDetailState(
    val payment: FinanceTransaction? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class PaymentDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: FinanceRepository,
) : ViewModel() {
    private val id: String = checkNotNull(savedStateHandle["transactionId"])
    private val error = MutableStateFlow<String?>(null)

    val state: StateFlow<PaymentDetailState> = combine(repository.observeTransaction(id), error) { payment, message ->
        PaymentDetailState(payment = payment, isLoading = false, error = message)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PaymentDetailState())

    /** What is in the description box right now; saved a moment after typing stops. */
    private val _description = MutableStateFlow<String?>(null)
    val description: StateFlow<String?> = _description.asStateFlow()
    private var saveJob: Job? = null

    fun loadDescription(note: String) {
        if (_description.value == null) _description.value = note
    }

    fun onDescriptionChange(text: String) {
        _description.value = text
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MILLIS)
            saveDescription(text)
        }
    }

    fun rename(title: String): Boolean {
        val trimmed = title.trim()
        if (trimmed.isEmpty() && state.value.payment?.isImported == false) {
            error.value = "Add a name for this payment."
            return false
        }
        viewModelScope.launch { run { repository.renameTransaction(id, trimmed) } }
        return true
    }

    fun setHidden(hidden: Boolean) {
        viewModelScope.launch { run { repository.setHiddenFromTotals(id, hidden) } }
    }

    suspend fun delete(): Boolean = run { repository.deleteTransaction(id) }

    override fun onCleared() {
        // Leaving the screen right after typing must not lose the description.
        val pending = _description.value
        if (saveJob?.isActive == true && pending != null) {
            CoroutineScope(Dispatchers.IO + NonCancellable).launch { saveDescription(pending) }
        }
        super.onCleared()
    }

    private suspend fun saveDescription(text: String) {
        run { repository.updateDescription(id, text.trim()) }
    }

    private suspend fun run(block: suspend () -> Unit): Boolean =
        try {
            error.value = null
            block()
            true
        } catch (exception: IllegalArgumentException) {
            error.value = exception.message ?: "Could not save this payment."
            false
        } catch (exception: SQLiteException) {
            error.value = exception.message ?: "Could not save this payment."
            false
        }

    private companion object {
        const val SAVE_DELAY_MILLIS = 500L
    }
}
