package com.momentum.app.feature.habits

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.Category
import com.momentum.app.domain.model.Habit
import com.momentum.app.domain.model.HabitFrequency
import com.momentum.app.domain.model.HabitStatus
import com.momentum.app.domain.model.HabitTrackingType
import com.momentum.app.domain.repository.CategoryRepository
import com.momentum.app.domain.repository.HabitRepository
import com.momentum.app.domain.repository.ReminderRepository
import com.momentum.app.domain.usecase.DeleteReminderUseCase
import com.momentum.app.domain.usecase.SaveReminderUseCase
import com.momentum.app.domain.model.Reminder
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HabitEditorState(
    val id: String? = null,
    val name: String = "",
    val description: String = "",
    val categoryId: String? = null,
    val trackingType: HabitTrackingType = HabitTrackingType.BOOLEAN,
    val targetValue: String = "1",
    val targetUnit: String = "",
    val frequency: HabitFrequency = HabitFrequency.DAILY,
    val scheduleDaysMask: Int = 0,
    val targetCountPerWeek: String = "3",
    val restDaysMask: Int = 0,
    val reminders: List<Reminder> = emptyList(),
    val removedReminderIds: Set<String> = emptySet(),
    val categories: List<Category> = emptyList(),
    val isSaving: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class HabitEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val habitRepository: HabitRepository,
    private val categoryRepository: CategoryRepository,
    private val reminderRepository: ReminderRepository,
    private val saveReminder: SaveReminderUseCase,
    private val deleteReminder: DeleteReminderUseCase,
) : ViewModel() {
    private val habitId = savedStateHandle.get<String>("habitId")
    private val draftHabitId = UUID.randomUUID().toString()
    private val _state = MutableStateFlow(HabitEditorState(id = habitId))
    val state: StateFlow<HabitEditorState> = _state.asStateFlow()
    private val saved = Channel<Unit>(Channel.BUFFERED)
    val savedEvents = saved.receiveAsFlow()

    init {
        viewModelScope.launch {
            categoryRepository.observeCategories().collect { categories ->
                _state.update { it.copy(categories = categories) }
            }
        }
        if (habitId != null) {
            viewModelScope.launch {
                reminderRepository.observeReminders(habitId).collect { reminders ->
                    _state.update { it.copy(reminders = reminders) }
                }
            }
            viewModelScope.launch {
                habitRepository.observeHabit(habitId).collect { habit ->
                    if (habit != null) {
                        _state.update {
                            it.copy(
                                id = habit.id,
                                name = habit.name,
                                description = habit.description,
                                categoryId = habit.categoryId,
                                trackingType = habit.trackingType,
                                targetValue = habit.targetValue.toString(),
                                targetUnit = habit.targetUnit,
                                frequency = habit.frequency,
                                scheduleDaysMask = habit.scheduleDaysMask,
                                targetCountPerWeek = habit.targetCountPerWeek.toString(),
                                restDaysMask = habit.restDaysMask,
                            )
                        }
                    }
                }
            }
        }
    }

    fun updateName(value: String) = _state.update { it.copy(name = value, error = null) }
    fun updateDescription(value: String) = _state.update { it.copy(description = value) }
    fun updateCategory(value: String?) = _state.update { it.copy(categoryId = value) }
    fun updateTrackingType(value: HabitTrackingType) = _state.update { it.copy(trackingType = value) }
    fun updateTargetValue(value: String) = _state.update { it.copy(targetValue = value) }
    fun updateTargetUnit(value: String) = _state.update { it.copy(targetUnit = value) }
    fun updateFrequency(value: HabitFrequency) = _state.update { it.copy(frequency = value) }
    fun updateTargetCountPerWeek(value: String) = _state.update { it.copy(targetCountPerWeek = value) }
    fun addReminder(timeMinutes: Int) {
        require(timeMinutes in 0..1439)
        val current = _state.value
        val reminder = Reminder(
            id = UUID.randomUUID().toString(),
            habitId = current.id ?: draftHabitId,
            timeMinutes = timeMinutes,
        )
        _state.update { it.copy(reminders = it.reminders + reminder, error = null) }
    }

    fun updateReminder(reminder: Reminder) = _state.update { state ->
        state.copy(
            reminders = state.reminders.map { if (it.id == reminder.id) reminder else it },
            error = null,
        )
    }

    fun showError(message: String) = _state.update { it.copy(error = message) }

    fun removeReminder(reminderId: String) = _state.update { state ->
        state.copy(
            reminders = state.reminders.filterNot { it.id == reminderId },
            removedReminderIds = state.removedReminderIds + reminderId,
            error = null,
        )
    }

    fun toggleScheduleDay(dayIndex: Int) = _state.update {
        // An empty mask means "every day" and is shown with all days selected,
        // so the first tap removes that day instead of making it the only day.
        val everyDay = 0b111_1111
        val current = if (it.scheduleDaysMask == 0) everyDay else it.scheduleDaysMask
        val next = current xor (1 shl dayIndex)
        it.copy(scheduleDaysMask = if (next == everyDay) 0 else next)
    }

    fun toggleRestDay(dayIndex: Int) = _state.update {
        it.copy(restDaysMask = it.restDaysMask xor (1 shl dayIndex))
    }

    fun save() {
        val current = _state.value
        val target = current.targetValue.toDoubleOrNull()
        if (current.name.isBlank()) {
            _state.update { it.copy(error = "Add a name for this habit.") }
            return
        }
        if (target == null || !target.isFinite() || target < 0.0) {
            _state.update { it.copy(error = "Enter a valid non-negative target.") }
            return
        }
        val weeklyTarget = current.targetCountPerWeek.toIntOrNull()
        if (weeklyTarget == null || weeklyTarget !in 1..7) {
            _state.update { it.copy(error = "Weekly frequency must be between 1 and 7 days.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, error = null) }
            try {
                val existing = current.id?.let { habitRepository.getHabit(it) }
                val now = System.currentTimeMillis()
                habitRepository.saveHabit(
                    Habit(
                        id = existing?.id ?: draftHabitId,
                        name = current.name.trim(),
                        description = current.description.trim(),
                        categoryId = current.categoryId,
                        iconName = existing?.iconName ?: defaultIcon(current.trackingType),
                        colorHex = existing?.colorHex ?: "#A8F0BC",
                        trackingType = current.trackingType,
                        targetValue = target,
                        targetUnit = current.targetUnit.trim(),
                        frequency = current.frequency,
                        scheduleDaysMask = current.scheduleDaysMask,
                        targetCountPerWeek = weeklyTarget,
                        restDaysMask = current.restDaysMask,
                        status = existing?.status ?: HabitStatus.ACTIVE,
                        timeZoneId = existing?.timeZoneId ?: ZoneId.systemDefault().id,
                        createdAtEpochMillis = existing?.createdAtEpochMillis ?: now,
                        updatedAtEpochMillis = now,
                    ),
                )
                current.removedReminderIds.forEach { deleteReminder(it) }
                current.reminders.forEach { saveReminder(it) }
                saved.send(Unit)
            } catch (exception: IllegalArgumentException) {
                _state.update { it.copy(error = exception.message ?: "Please check your habit details.") }
            } catch (exception: android.database.sqlite.SQLiteException) {
                _state.update { it.copy(error = exception.message ?: "Could not save this habit.") }
            } catch (exception: SecurityException) {
                _state.update { it.copy(error = exception.message ?: "Could not schedule this reminder.") }
            } catch (exception: IllegalStateException) {
                _state.update { it.copy(error = exception.message ?: "Could not schedule this reminder.") }
            } finally {
                _state.update { it.copy(isSaving = false) }
            }
        }
    }

    private fun defaultIcon(type: HabitTrackingType): String = when (type) {
        HabitTrackingType.BOOLEAN -> "check"
        HabitTrackingType.NUMERIC -> "insights"
        HabitTrackingType.DURATION -> "timer"
        HabitTrackingType.COUNT -> "list"
        HabitTrackingType.TIME_BASED -> "schedule"
    }
}
