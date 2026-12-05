package com.momentum.app.feature.journal

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.DailyJournal
import com.momentum.app.domain.repository.DailyJournalRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class JournalState(
    val date: LocalDate = LocalDate.now(),
    val entry: DailyJournal? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class JournalViewModel @Inject constructor(
    private val repository: DailyJournalRepository,
) : ViewModel() {
    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val _error = MutableStateFlow<String?>(null)
    private val saved = Channel<Unit>(Channel.BUFFERED)
    val savedEvents = saved.receiveAsFlow()

    private val entryFlow = selectedDate.flatMapLatest { date ->
        repository.observeEntry(date.toString()).map { entry -> date to entry }
    }

    val state: StateFlow<JournalState> = entryFlow
        .combine(_error) { (date, entry), error ->
            JournalState(date = date, entry = entry, isLoading = false, error = error)
        }
        .catch { exception ->
            emit(JournalState(date = selectedDate.value, isLoading = false, error = exception.message))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), JournalState())

    fun selectDate(date: LocalDate) {
        _error.value = null
        selectedDate.value = date
    }

    fun save(mood: Int?, body: String) {
        _error.value = null
        viewModelScope.launch {
            try {
                val date = selectedDate.value
                val old = repository.observeEntry(date.toString()).first()
                val now = System.currentTimeMillis()
                repository.saveEntry(
                    DailyJournal(
                        dateKey = date.toString(),
                        mood = mood,
                        body = body.trim(),
                        createdAtEpochMillis = old?.createdAtEpochMillis ?: now,
                        updatedAtEpochMillis = now,
                    ),
                )
                saved.send(Unit)
            } catch (exception: IllegalArgumentException) {
                _error.value = exception.message ?: "Please check your journal entry."
            } catch (exception: android.database.sqlite.SQLiteException) {
                _error.value = exception.message ?: "Could not save your journal entry."
            }
        }
    }

    fun delete() {
        viewModelScope.launch {
            _error.value = null
            try {
                repository.deleteEntry(selectedDate.value.toString())
            } catch (exception: IllegalArgumentException) {
                _error.value = exception.message ?: "Please check the entry date."
            } catch (exception: android.database.sqlite.SQLiteException) {
                _error.value = exception.message ?: "Could not delete the journal entry."
            }
        }
    }
}
