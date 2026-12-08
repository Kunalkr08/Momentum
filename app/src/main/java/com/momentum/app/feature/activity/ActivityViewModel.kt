package com.momentum.app.feature.activity

import android.database.sqlite.SQLiteException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.data.activity.ActivitySyncCoordinator
import com.momentum.app.data.activity.ActivitySyncScheduler
import com.momentum.app.domain.model.ActivityCapabilities
import com.momentum.app.domain.model.ActivitySettings
import com.momentum.app.domain.model.DailyActivity
import com.momentum.app.domain.model.HourlyActivity
import com.momentum.app.domain.model.PreferredActivitySource
import com.momentum.app.domain.repository.ActivityRepository
import com.momentum.app.domain.usecase.ReadActivityCapabilities
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActivityDashboardUiState(
    val date: LocalDate = LocalDate.now(),
    val activity: DailyActivity? = null,
    val hourlyActivity: List<HourlyActivity> = emptyList(),
    val week: List<DailyActivity> = emptyList(),
    val month: List<DailyActivity> = emptyList(),
    val records: List<DailyActivity> = emptyList(),
    val settings: ActivitySettings = ActivitySettings(),
    val capabilities: ActivityCapabilities? = null,
    val isRefreshing: Boolean = false,
    val isLoading: Boolean = true,
    val error: String? = null,
) {
    val stepCount: Long get() = activity?.totalSteps ?: 0L
    val stepGoal: Int get() = activity?.stepGoal ?: settings.dailyStepGoal
    val progress: Float
        get() = if (stepGoal <= 0) 0f else (stepCount.toFloat() / stepGoal).coerceIn(0f, 1f)
    val averageSteps: Long
        get() = month.takeIf { it.isNotEmpty() }?.map { it.totalSteps }?.average()?.toLong() ?: 0L
    val personalRecord: DailyActivity?
        get() = records.maxByOrNull { it.totalSteps }
}

private data class ActivityDashboardData(
    val date: LocalDate,
    val activity: DailyActivity?,
    val hourly: List<HourlyActivity>,
    val week: List<DailyActivity>,
    val month: List<DailyActivity>,
    val records: List<DailyActivity>,
    val settings: ActivitySettings,
)

@HiltViewModel
class ActivityViewModel @Inject constructor(
    private val repository: ActivityRepository,
    private val coordinator: ActivitySyncCoordinator,
    private val scheduler: ActivitySyncScheduler,
    private val readCapabilities: ReadActivityCapabilities,
) : ViewModel() {
    private val selectedDate = MutableStateFlow(LocalDate.now())
    private val capabilities = MutableStateFlow<ActivityCapabilities?>(null)
    private val refreshing = MutableStateFlow(false)
    private val error = MutableStateFlow<String?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val dashboardData = selectedDate.flatMapLatest { date ->
        combine(
            repository.observeActivity(date),
            repository.observeHourlyActivity(date),
        ) { activity, hourly -> activity to hourly }
            .combine(repository.observeActivityRange(date.minusDays(6), date)) { today, week ->
                Triple(today.first, today.second, week)
            }
            .combine(repository.observeActivityRange(date.minusDays(29), date)) { current, month ->
                current to month
            }
            .combine(repository.observeActivityRange(date.minusYears(10), date)) { current, records ->
                current to records
            }
            .combine(repository.observeSettings()) { current, settings ->
                ActivityDashboardData(
                    date = date,
                    activity = current.first.first.first,
                    hourly = current.first.first.second,
                    week = current.first.first.third,
                    month = current.first.second,
                    records = current.second,
                    settings = settings,
                )
            }
    }

    val state: StateFlow<ActivityDashboardUiState> = combine(
        dashboardData,
        capabilities,
        refreshing,
        error,
    ) { data, caps, isRefreshing, currentError ->
        ActivityDashboardUiState(
            date = data.date,
            activity = data.activity,
            hourlyActivity = data.hourly,
            week = data.week,
            month = data.month,
            records = data.records,
            settings = data.settings,
            capabilities = caps,
            isRefreshing = isRefreshing,
            isLoading = caps == null,
            error = currentError,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityDashboardUiState())

    init {
        refreshCapabilities()
    }

    fun refreshToday() {
        selectedDate.value = LocalDate.now()
        refreshCapabilities()
    }

    fun onScreenResumed() {
        refreshToday()
    }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            error.value = null
            try {
                coordinator.synchronize()
                capabilities.value = readCapabilities()
            } catch (exception: SecurityException) {
                error.value = "Health Connect permission was revoked. Reconnect it to refresh activity."
                capabilities.value = readCapabilities()
            } catch (exception: IllegalArgumentException) {
                error.value = exception.message ?: "The requested activity range is invalid."
            } catch (exception: IllegalStateException) {
                error.value = exception.message ?: "Activity data could not be refreshed."
            } catch (exception: IOException) {
                error.value = exception.message ?: "Health Connect could not be reached. Try again."
            } catch (exception: SQLiteException) {
                error.value = exception.message ?: "Activity data could not be saved on this device."
            } finally {
                refreshing.value = false
            }
        }
    }

    fun refreshCapabilities() {
        viewModelScope.launch {
            try {
                capabilities.value = readCapabilities()
                error.value = null
            } catch (exception: SecurityException) {
                error.value = "Health Connect permission was revoked. Reconnect to continue syncing."
            } catch (exception: IllegalStateException) {
                error.value = exception.message ?: "Activity permissions could not be checked."
            }
        }
    }

    fun onPermissionChanged() {
        refreshCapabilities()
        coordinator.onForeground()
    }

    fun updateStepGoal(goal: Int) {
        viewModelScope.launch {
            try {
                repository.updateSettings(repository.getSettings().copy(dailyStepGoal = goal))
                error.value = null
            } catch (exception: IllegalArgumentException) {
                error.value = exception.message ?: "Choose a step goal between 100 and 100,000."
            } catch (exception: SQLiteException) {
                error.value = exception.message ?: "The step goal could not be saved."
            }
        }
    }

    fun updatePreferredSource(source: PreferredActivitySource) {
        viewModelScope.launch {
            try {
                repository.updateSettings(repository.getSettings().copy(preferredDataSource = source))
                coordinator.onForeground()
                error.value = null
            } catch (exception: SQLiteException) {
                error.value = exception.message ?: "The activity source preference could not be saved."
            }
        }
    }

    fun setAutomaticSyncEnabled(enabled: Boolean) {
        viewModelScope.launch {
            try {
                val settings = repository.getSettings()
                if (enabled) {
                    val latestCapabilities = readCapabilities()
                    if (!latestCapabilities.canReadHealthConnectSteps ||
                        !latestCapabilities.canReadHealthConnectInBackground
                    ) {
                        error.value = "Grant Health Connect step and background-read permissions to enable periodic sync."
                        capabilities.value = latestCapabilities
                        return@launch
                    }
                }
                repository.updateSettings(settings.copy(automaticSyncEnabled = enabled))
                try {
                    scheduler.setEnabled(enabled)
                } catch (exception: IllegalStateException) {
                    repository.updateSettings(settings)
                    throw exception
                }
                error.value = null
            } catch (exception: SecurityException) {
                error.value = "Health Connect permission was revoked. Reconnect before enabling background sync."
            } catch (exception: SQLiteException) {
                error.value = exception.message ?: "The sync preference could not be saved."
            } catch (exception: IllegalStateException) {
                error.value = exception.message ?: "Periodic activity sync could not be scheduled."
            }
        }
    }
}
