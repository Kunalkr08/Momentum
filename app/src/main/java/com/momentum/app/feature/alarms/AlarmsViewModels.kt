package com.momentum.app.feature.alarms

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.alarm.AlarmFormatter
import com.momentum.app.domain.alarm.RecurrenceCalculator
import com.momentum.app.domain.model.Alarm
import com.momentum.app.domain.model.AlarmEndRule
import com.momentum.app.domain.repository.AlarmRepository
import com.momentum.app.domain.repository.AlarmScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AlarmRow(
    val alarm: Alarm,
    val summary: String,
    val nextRing: ZonedDateTime?,
)

data class NextAlarm(val row: AlarmRow, val at: ZonedDateTime, val countdown: String)

data class AlarmsState(
    val rows: List<AlarmRow> = emptyList(),
    val next: NextAlarm? = null,
    val activeCount: Int = 0,
    val pausedCount: Int = 0,
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class AlarmsViewModel @Inject constructor(
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
) : ViewModel() {
    private val refresh = MutableStateFlow(0)
    private val error = MutableStateFlow<String?>(null)

    val state: StateFlow<AlarmsState> = combine(repository.observeAlarms(), refresh, error) { alarms, _, error ->
        buildState(alarms, ZonedDateTime.now(ZoneId.systemDefault())).copy(error = error)
    }
        .catch { emit(AlarmsState(isLoading = false, error = it.message ?: "Could not load your alarms.")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlarmsState())

    /** Recomputes countdowns, e.g. when the screen comes back into view. */
    fun refresh() {
        refresh.update { it + 1 }
    }

    fun setEnabled(alarm: Alarm, enabled: Boolean) {
        viewModelScope.launch {
            try {
                val now = ZonedDateTime.now(ZoneId.systemDefault())
                // Turning a one-off alarm back on after it rang moves it to the next time it can ring.
                val revived = if (enabled && RecurrenceCalculator.nextOccurrence(alarm.rule, now) == null) {
                    reviveForNextRing(alarm, now)
                } else {
                    null
                }
                if (revived != null) {
                    repository.saveAlarm(revived)
                } else {
                    repository.setEnabled(alarm.id, enabled)
                }
                val updated = repository.getAlarm(alarm.id) ?: return@launch
                if (updated.enabled) scheduler.schedule(updated) else scheduler.cancel(updated.id)
            } catch (exception: Exception) {
                error.value = exception.message ?: "Could not update the alarm."
            }
        }
    }

    fun delete(alarm: Alarm) {
        viewModelScope.launch {
            scheduler.cancel(alarm.id)
            repository.deleteAlarm(alarm.id)
        }
    }

    fun clearError() {
        error.value = null
    }

    companion object {
        internal fun buildState(alarms: List<Alarm>, now: ZonedDateTime): AlarmsState {
            val rows = alarms.map { alarm ->
                val snooze = alarm.snoozedUntilEpochMillis
                    ?.takeIf { it > now.toInstant().toEpochMilli() }
                    ?.let { ZonedDateTime.ofInstant(Instant.ofEpochMilli(it), now.zone) }
                val next = if (alarm.enabled) snooze ?: RecurrenceCalculator.nextOccurrence(alarm.rule, now) else null
                var summary = AlarmFormatter.ruleSummary(alarm.rule)
                if (snooze != null && alarm.enabled) summary += " · Snoozed until ${AlarmFormatter.clock(snooze.toLocalTime())}"
                if (!alarm.enabled) summary += " · Off"
                AlarmRow(alarm, summary, next)
            }
            val next = rows.filter { it.nextRing != null }.minByOrNull { it.nextRing!! }
            return AlarmsState(
                rows = rows,
                next = next?.let { NextAlarm(it, it.nextRing!!, AlarmFormatter.timeUntil(now, it.nextRing)) },
                activeCount = alarms.count { it.enabled },
                pausedCount = alarms.count { !it.enabled },
                isLoading = false,
            )
        }

        /** Moves an expired one-off alarm to its next possible time; repeats whose end has passed stay off. */
        internal fun reviveForNextRing(alarm: Alarm, now: ZonedDateTime): Alarm? {
            val recurrence = alarm.recurrence
            if (recurrence !is com.momentum.app.domain.model.AlarmRecurrence.Once) return null
            val today = now.toLocalDate()
            val date = if (alarm.time.isAfter(now.toLocalTime())) today else today.plusDays(1)
            return alarm.copy(
                enabled = true,
                recurrence = com.momentum.app.domain.model.AlarmRecurrence.Once(date),
                endRule = AlarmEndRule.Never,
                startDate = date,
            )
        }
    }
}

data class AlarmEditorState(
    val draft: AlarmDraft? = null,
    val summary: String = "",
    val firstRing: String? = null,
    val upcoming: String = "",
    val errors: List<String> = emptyList(),
    val showErrors: Boolean = false,
    val isSaving: Boolean = false,
    val notFound: Boolean = false,
) {
    val isNew: Boolean get() = draft?.id == null
}

@HiltViewModel
class AlarmEditorViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: AlarmRepository,
    private val scheduler: AlarmScheduler,
) : ViewModel() {
    private val alarmId: String? = savedStateHandle.get<String>("alarmId")
    private val mutableState = MutableStateFlow(AlarmEditorState())
    val state: StateFlow<AlarmEditorState> = mutableState.asStateFlow()

    /** Whether the user picked the one-off date, so changing the time no longer moves it. */
    private var onceDateChosen = false

    private val saved = Channel<Unit>(Channel.BUFFERED)
    val savedEvents = saved.receiveAsFlow()

    init {
        viewModelScope.launch {
            val today = now().toLocalDate()
            val draft = if (alarmId == null) {
                AlarmDraft.new(today)
            } else {
                repository.observeAlarm(alarmId).first()?.let {
                    onceDateChosen = true
                    AlarmDraft.from(it, today)
                }
            }
            if (draft == null) {
                mutableState.value = AlarmEditorState(notFound = true)
            } else {
                publish(if (alarmId == null) autoOnceDate(draft) else draft)
            }
        }
    }

    fun update(transform: (AlarmDraft) -> AlarmDraft) {
        val current = mutableState.value.draft ?: return
        publish(autoOnceDate(transform(current)))
    }

    fun setTime(hour: Int, minute: Int) = update { it.copy(hour = hour, minute = minute) }

    fun setOnceDate(date: java.time.LocalDate) {
        onceDateChosen = true
        update { it.copy(onceDate = date) }
    }

    fun save() {
        val draft = mutableState.value.draft ?: return
        val now = now()
        val errors = draft.validate(now)
        if (errors.isNotEmpty()) {
            mutableState.update { it.copy(errors = errors, showErrors = true) }
            return
        }
        mutableState.update { it.copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val alarm = draft.toAlarm(UUID.randomUUID().toString(), now)
                repository.saveAlarm(alarm)
                scheduler.schedule(alarm)
                saved.send(Unit)
            } catch (exception: Exception) {
                mutableState.update {
                    it.copy(isSaving = false, showErrors = true, errors = listOf(exception.message ?: "Could not save the alarm."))
                }
            }
        }
    }

    fun delete() {
        val id = mutableState.value.draft?.id ?: return
        viewModelScope.launch {
            scheduler.cancel(id)
            repository.deleteAlarm(id)
            saved.send(Unit)
        }
    }

    /** For a new one-off alarm, ring today if the time is still ahead, else tomorrow. */
    private fun autoOnceDate(draft: AlarmDraft): AlarmDraft {
        if (onceDateChosen || draft.repeatKind != RepeatKind.ONCE) return draft
        val now = now()
        val date = if (draft.time.isAfter(now.toLocalTime())) now.toLocalDate() else now.toLocalDate().plusDays(1)
        return draft.copy(onceDate = date)
    }

    private fun publish(draft: AlarmDraft) {
        val now = now()
        val errors = draft.validate(now)
        mutableState.update {
            it.copy(
                draft = draft,
                summary = draft.summary(now.toLocalDate()),
                firstRing = draft.firstRingText(now),
                upcoming = AlarmFormatter.upcomingDates(draft.upcoming(now)),
                errors = errors,
                showErrors = it.showErrors && errors.isNotEmpty(),
                notFound = false,
            )
        }
    }

    private fun now(): ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())
}
