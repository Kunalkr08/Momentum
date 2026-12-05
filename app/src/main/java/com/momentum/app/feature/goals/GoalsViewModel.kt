package com.momentum.app.feature.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.Goal
import com.momentum.app.domain.model.GoalMilestone
import com.momentum.app.domain.model.GoalStatus
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.repository.GoalRepository
import com.momentum.app.domain.repository.HabitLogRepository
import com.momentum.app.domain.repository.HabitRepository
import com.momentum.app.domain.usecase.CalculateGoalProgressUseCase
import com.momentum.app.domain.usecase.GoalProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GoalsState(
    val goals: List<Goal> = emptyList(),
    val habits: List<Habit> = emptyList(),
    val progressByGoalId: Map<String, GoalProgress> = emptyMap(),
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class GoalsViewModel @Inject constructor(
    private val goalRepository: GoalRepository,
    habitRepository: HabitRepository,
    logRepository: HabitLogRepository,
    calculateGoalProgress: CalculateGoalProgressUseCase,
) : ViewModel() {
    private val _error = MutableStateFlow<String?>(null)
    private val saved = Channel<Unit>(Channel.BUFFERED)
    val savedEvents = saved.receiveAsFlow()

    private val today = LocalDate.now()

    val state: StateFlow<GoalsState> = combine(
        goalRepository.observeGoals(),
        habitRepository.observeHabits(includeArchived = true),
        logRepository.observeAllLogs("1990-01-01", today.plusDays(1).toString()),
        _error,
    ) { goals, habits, logs, error ->
        GoalsState(
            goals = goals,
            habits = habits.filter { it.status == com.momentum.app.domain.model.HabitStatus.ACTIVE },
            progressByGoalId = goals.associate { goal ->
                goal.id to calculateGoalProgress(goal, habits, logs, today)
            },
            isLoading = false,
            error = error,
        )
    }
        .catch { exception ->
            emit(GoalsState(isLoading = false, error = exception.message ?: "Could not load your goals."))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GoalsState())

    fun createGoal(
        title: String,
        description: String,
        targetDate: String?,
        linkedHabitIds: Set<String>,
        milestoneTitles: List<String>,
    ) {
        _error.value = null
        viewModelScope.launch {
            val id = UUID.randomUUID().toString()
            val goal = Goal(
                id = id,
                title = title.trim(),
                description = description.trim(),
                startDateKey = LocalDate.now().toString(),
                targetDateKey = targetDate?.takeIf(String::isNotBlank),
                status = GoalStatus.ACTIVE,
                linkedHabitIds = linkedHabitIds,
                milestones = milestoneTitles
                    .filter(String::isNotBlank)
                    .map { milestone ->
                        GoalMilestone(
                            id = UUID.randomUUID().toString(),
                            goalId = id,
                            title = milestone.trim(),
                        )
                    },
            )
            if (persistGoal(goal)) saved.send(Unit)
        }
    }

    fun archiveGoal(goal: Goal) {
        _error.value = null
        viewModelScope.launch {
            persistGoal(goal.copy(status = GoalStatus.ARCHIVED))
        }
    }

    fun toggleMilestone(goal: Goal, milestoneId: String) {
        val now = System.currentTimeMillis()
        val updated = goal.copy(
            milestones = goal.milestones.map { milestone ->
                if (milestone.id == milestoneId) {
                    milestone.copy(
                        completedAtEpochMillis = if (milestone.completedAtEpochMillis == null) now else null,
                    )
                } else {
                    milestone
                }
            },
        )
        _error.value = null
        viewModelScope.launch {
            persistGoal(updated)
        }
    }

    private suspend fun persistGoal(goal: Goal): Boolean =
        try {
            goalRepository.saveGoal(goal)
            true
        } catch (exception: IllegalArgumentException) {
            _error.value = exception.message ?: "Please check your goal details."
            false
        } catch (exception: android.database.sqlite.SQLiteException) {
            _error.value = exception.message ?: "Could not save your goal."
            false
        }
}
