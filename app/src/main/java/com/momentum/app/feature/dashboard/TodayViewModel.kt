package com.momentum.app.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.DayCompletionState
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitLog
import com.momentum.app.domain.model.Category
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.domain.model.HabitStatus
import com.momentum.app.domain.repository.CategoryRepository
import com.momentum.app.domain.repository.HabitLogRepository
import com.momentum.app.domain.repository.HabitRepository
import com.momentum.app.domain.repository.UserPreferencesRepository
import com.momentum.app.domain.usecase.CalculateDayStateUseCase
import com.momentum.app.domain.usecase.inHabitTimeZone
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HabitTileUi(
    val habit: Habit,
    val log: HabitLog?,
    val completionState: DayCompletionState,
)

data class TodayUiState(
    val date: LocalDate = LocalDate.now(),
    val habits: List<HabitTileUi> = emptyList(),
    val categories: List<Category> = emptyList(),
    val displayName: String = "",
    val isLoading: Boolean = true,
    val error: String? = null,
) {
    val dueHabits: List<HabitTileUi>
        get() = habits.filter {
            it.completionState != DayCompletionState.REST &&
                it.completionState != DayCompletionState.NOT_DUE
        }

    val completedCount: Int
        get() = dueHabits.count { it.completionState == DayCompletionState.COMPLETED }

    val completionFraction: Float
        get() = if (dueHabits.isEmpty()) 0f else completedCount.toFloat() / dueHabits.size
}

@HiltViewModel
class TodayViewModel @Inject constructor(
    private val habitRepository: HabitRepository,
    private val habitLogRepository: HabitLogRepository,
    private val calculateDayState: CalculateDayStateUseCase,
    categoryRepository: CategoryRepository,
    preferencesRepository: UserPreferencesRepository,
) : ViewModel() {
    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val actionError = MutableStateFlow<String?>(null)
    private var lastObservedToday = LocalDate.now()

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<TodayUiState> = selectedDate
        .flatMapLatest { date ->
            combine(
                habitRepository.observeHabits(),
                habitLogRepository.observeAllLogs(
                    date.minusDays(1).toString(),
                    date.plusDays(1).toString(),
                ),
                categoryRepository.observeCategories(),
                actionError,
                preferencesRepository.observePreferences(),
            ) { habits, logs, categories, error, preferences ->
                val logsByHabitAndDate = logs.associateBy { it.habitId to it.dateKey }
                TodayUiState(
                    date = date,
                    habits = habits
                        .filter { it.status == HabitStatus.ACTIVE }
                        .map { habit ->
                            val habitDate = date.inHabitTimeZone(habit)
                            val log = logsByHabitAndDate[habit.id to habitDate.toString()]
                            HabitTileUi(
                                habit = habit,
                                log = log,
                                completionState = calculateDayState(habit, habitDate, log),
                            )
                        },
                    categories = categories,
                    displayName = preferences.displayName,
                    isLoading = false,
                    error = error,
                )
            }.catch { exception ->
                emit(
                    TodayUiState(
                        date = date,
                        isLoading = false,
                        error = exception.message ?: "Could not load today's habits.",
                    ),
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    fun selectDate(date: LocalDate) {
        actionError.value = null
        selectedDate.value = date
    }

    fun refreshToday() {
        val today = LocalDate.now()
        if (selectedDate.value == lastObservedToday) selectedDate.value = today
        lastObservedToday = today
    }

    fun recordProgress(
        habit: Habit,
        value: Double,
        startTimeMinutes: Int? = null,
        endTimeMinutes: Int? = null,
    ) {
        launchAction {
            habitLogRepository.recordProgress(
                habitId = habit.id,
                dateKey = selectedDate.value.inHabitTimeZone(habit).toString(),
                value = value,
                startTimeMinutes = startTimeMinutes,
                endTimeMinutes = endTimeMinutes,
            )
        }
    }

    fun toggleBoolean(habit: Habit, currentLog: HabitLog?) {
        if (habit.trackingType != HabitTrackingType.BOOLEAN) return
        if (currentLog?.status == com.momentum.app.domain.model.HabitLogStatus.COMPLETED) {
            launchAction {
                habitLogRepository.deleteLog(
                    habitId = habit.id,
                    dateKey = selectedDate.value.inHabitTimeZone(habit).toString(),
                )
            }
        } else {
            recordProgress(habit, habit.targetValue)
        }
    }

    fun skipDay(habit: Habit) {
        launchAction {
            habitLogRepository.skipDay(
                habitId = habit.id,
                dateKey = selectedDate.value.inHabitTimeZone(habit).toString(),
            )
        }
    }

    private fun launchAction(action: suspend () -> Unit) {
        actionError.value = null
        viewModelScope.launch {
            try {
                action()
            } catch (exception: IllegalArgumentException) {
                actionError.value = exception.message ?: "Please check your progress details."
            } catch (exception: android.database.sqlite.SQLiteException) {
                actionError.value = exception.message ?: "Could not save your progress."
            }
        }
    }
}
