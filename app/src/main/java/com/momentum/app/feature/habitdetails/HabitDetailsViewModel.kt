package com.momentum.app.feature.habitdetails

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitLog
import com.momentum.app.domain.repository.HabitLogRepository
import com.momentum.app.domain.repository.HabitRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn

data class HabitDetailsState(
    val habit: Habit? = null,
    val logs: List<HabitLog> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class HabitDetailsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    habitRepository: HabitRepository,
    logRepository: HabitLogRepository,
) : ViewModel() {
    private val habitId = requireNotNull(savedStateHandle.get<String>("habitId"))
    private val habitFlow = habitRepository.observeHabit(habitId)

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<HabitDetailsState> = habitFlow
        .flatMapLatest { habit ->
            if (habit == null) {
                flowOf(HabitDetailsState(habit = null, isLoading = false))
            } else {
                val today = LocalDate.now(ZoneId.of(habit.timeZoneId))
                logRepository.observeLogs(
                    habitId,
                    today.minusDays(29).toString(),
                    today.toString(),
                ).combine(flowOf(habit)) { logs, currentHabit ->
                    HabitDetailsState(habit = currentHabit, logs = logs, isLoading = false)
                }
            }
        }
        .catch { exception ->
            emit(HabitDetailsState(isLoading = false, error = exception.message ?: "Could not load habit."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HabitDetailsState())
}
