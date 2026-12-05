package com.momentum.app.feature.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.DayCompletionState
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.repository.HabitLogRepository
import com.momentum.app.domain.repository.HabitRepository
import com.momentum.app.domain.usecase.CalculateDayStateUseCase
import com.momentum.app.domain.usecase.inHabitTimeZone
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

data class CalendarDay(
    val date: LocalDate,
    val completedCount: Int,
    val dueCount: Int,
)

data class CalendarState(
    val month: YearMonth = YearMonth.now(),
    val selectedDate: LocalDate = LocalDate.now(),
    val days: List<CalendarDay> = emptyList(),
    val selectedHabits: List<Pair<Habit, DayCompletionState>> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class CalendarViewModel @Inject constructor(
    habitRepository: HabitRepository,
    logRepository: HabitLogRepository,
    private val dayState: CalculateDayStateUseCase,
) : ViewModel() {
    private val selectedMonth = MutableStateFlow(YearMonth.now())
    private val selectedDate = MutableStateFlow(LocalDate.now())

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<CalendarState> = selectedMonth.flatMapLatest { month ->
        combine(
            habitRepository.observeHabits(),
            logRepository.observeAllLogs(
                month.atDay(1).minusDays(1).toString(),
                month.atEndOfMonth().plusDays(1).toString(),
            ),
            selectedDate,
        ) { habits, logs, selected ->
            val active = habits.filter { it.status == com.momentum.app.domain.model.HabitStatus.ACTIVE }
            val logsByHabitAndDate = logs.associateBy { it.habitId to it.dateKey }
            val days = (1..month.lengthOfMonth()).map { day ->
                val date = month.atDay(day)
                val states = active.map { habit ->
                    val habitDate = date.inHabitTimeZone(habit)
                    val log = logsByHabitAndDate[habit.id to habitDate.toString()]
                    dayState(habit, habitDate, log)
                }
                CalendarDay(
                    date = date,
                    completedCount = states.count { it == DayCompletionState.COMPLETED },
                    dueCount = states.count { it != DayCompletionState.REST && it != DayCompletionState.NOT_DUE },
                )
            }
            CalendarState(
                month = month,
                selectedDate = selected,
                days = days,
                selectedHabits = active.map { habit ->
                    val habitDate = selected.inHabitTimeZone(habit)
                    habit to dayState(habit, habitDate, logsByHabitAndDate[habit.id to habitDate.toString()])
                },
                isLoading = false,
            )
        }.catch { exception ->
            emit(
                CalendarState(
                    month = month,
                    selectedDate = selectedDate.value,
                    isLoading = false,
                    error = exception.message ?: "Could not load the calendar.",
                ),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarState())

    fun selectDate(date: LocalDate) {
        if (YearMonth.from(date) != selectedMonth.value) selectedMonth.value = YearMonth.from(date)
        selectedDate.value = date
    }

    fun shiftMonth(amount: Long) {
        val nextMonth = selectedMonth.value.plusMonths(amount)
        selectedMonth.value = nextMonth
        selectedDate.value = nextMonth.atDay(1)
    }
}
