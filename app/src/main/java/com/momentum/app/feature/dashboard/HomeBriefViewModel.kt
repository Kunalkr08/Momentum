package com.momentum.app.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.core.di.DeviceClock
import com.momentum.app.data.device.CalendarEventSource
import com.momentum.app.data.device.CoarseLocationSource
import com.momentum.app.data.preferences.HomePromptStore
import com.momentum.app.domain.alarm.SnoozePolicy
import com.momentum.app.domain.model.NewsArticle
import com.momentum.app.domain.model.NewsTopic
import com.momentum.app.domain.model.ScoreBoard
import com.momentum.app.domain.model.WeatherBrief
import com.momentum.app.domain.model.spentMinor
import com.momentum.app.domain.repository.AlarmRepository
import com.momentum.app.domain.repository.FeedRepository
import com.momentum.app.domain.repository.FinanceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** "Next up" in the morning brief: today's next calendar event or alarm. */
data class NextUp(val time: LocalTime, val title: String)

data class HomeBriefUiState(
    val weather: WeatherBrief? = null,
    /** Location is not shared yet and has not been asked for: offer to show local weather. */
    val canAskForLocation: Boolean = false,
    val nextUp: NextUp? = null,
    /** Calendar is not shared yet and has not been asked for: offer to show events. */
    val canAskForCalendar: Boolean = false,
    val spentYesterdayMinor: Long? = null,
    /** Live, recent and upcoming matches; empty hides the Scores section. */
    val scores: ScoreBoard = ScoreBoard.EMPTY,
    val topStories: List<NewsArticle> = emptyList(),
)

private data class RemoteParts(
    val weather: WeatherBrief? = null,
    val nextUp: NextUp? = null,
    val scores: ScoreBoard = ScoreBoard.EMPTY,
    val topStories: List<NewsArticle> = emptyList(),
    val hasLocationPermission: Boolean = false,
    val hasCalendarPermission: Boolean = false,
)

/**
 * Everything on Home that is not the habit list. Each part loads on its own and is simply left out
 * when it cannot be loaded, so Home always works, even with no network or backend.
 */
@HiltViewModel
class HomeBriefViewModel @Inject constructor(
    private val feedRepository: FeedRepository,
    private val alarmRepository: AlarmRepository,
    private val location: CoarseLocationSource,
    private val calendar: CalendarEventSource,
    private val prompts: HomePromptStore,
    financeRepository: FinanceRepository,
) : ViewModel() {
    private val remote = MutableStateFlow(RemoteParts())
    private val today = MutableStateFlow(LocalDate.now(DeviceClock))

    @OptIn(ExperimentalCoroutinesApi::class)
    private val spentYesterday = today.flatMapLatest { day ->
        val zone = DeviceClock.zone
        financeRepository.observeTransactions(
            day.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            day.atStartOfDay(zone).toInstant().toEpochMilli(),
        ).map<_, Long?> { it.spentMinor() }.catch { emit(null) }
    }

    val state: StateFlow<HomeBriefUiState> = combine(remote, prompts.prompts, spentYesterday) { parts, asked, spent ->
        HomeBriefUiState(
            weather = parts.weather,
            canAskForLocation = !parts.hasLocationPermission && !asked.locationAsked,
            nextUp = parts.nextUp,
            canAskForCalendar = parts.nextUp == null && !parts.hasCalendarPermission && !asked.calendarAsked,
            spentYesterdayMinor = spent,
            scores = parts.scores,
            topStories = parts.topStories,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeBriefUiState())

    init {
        refresh()
    }

    /** Reloads everything; cached answers less than a few minutes old are reused. */
    fun refresh() {
        today.value = LocalDate.now(DeviceClock)
        viewModelScope.launch {
            val weather = async { loadWeather() }
            val next = async { loadNextUp() }
            val scores = async { feedRepository.scores().getOrNull() ?: ScoreBoard.EMPTY }
            val stories = async { feedRepository.news(NewsTopic.FOR_YOU).getOrNull().orEmpty()
                    // Picture cards lead, as in the design; stories without one follow.
                    .sortedBy { it.imageUrl == null }
                    .take(TOP_STORIES) }
            remote.value = RemoteParts(
                weather = weather.await(),
                nextUp = next.await(),
                scores = scores.await(),
                topStories = stories.await(),
                hasLocationPermission = location.hasPermission(),
                hasCalendarPermission = calendar.hasPermission(),
            )
        }
    }

    /** Keeps a live score current while Home is on screen. Call from a lifecycle-scoped effect. */
    suspend fun keepLiveScoreFresh() {
        while (true) {
            delay(LIVE_REFRESH_MILLIS)
            if (remote.value.scores.live.isEmpty()) continue
            val scores = feedRepository.scores(forceRefresh = true).getOrNull() ?: continue
            remote.update { it.copy(scores = scores) }
        }
    }

    /**
     * Only a refusal hides the "Show local weather" button for good. A grant "only this time"
     * runs out later, and the button should then come back.
     */
    fun onLocationPermissionResult(granted: Boolean) {
        viewModelScope.launch {
            if (!granted) prompts.markLocationAsked()
            val weather = loadWeather()
            remote.update { it.copy(weather = weather, hasLocationPermission = location.hasPermission()) }
        }
    }

    fun onCalendarPermissionResult(granted: Boolean) {
        viewModelScope.launch {
            if (!granted) prompts.markCalendarAsked()
            val next = loadNextUp()
            remote.update { it.copy(nextUp = next, hasCalendarPermission = calendar.hasPermission()) }
        }
    }

    private suspend fun loadWeather(): WeatherBrief? {
        val fix = location.lastKnown() ?: return null
        return feedRepository.brief(fix.latitude, fix.longitude).getOrNull()
    }

    private suspend fun loadNextUp(): NextUp? {
        val now = ZonedDateTime.now(DeviceClock)
        val endOfDay = now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
        val event = calendar.nextEvent(now.toInstant(), endOfDay.toInstant())
            ?.let { NextUp(it.start.atZone(now.zone).toLocalTime(), it.title) }
        val alarm = runCatching { alarmRepository.getEnabledAlarms() }.getOrDefault(emptyList())
            .mapNotNull { alarm ->
                val trigger = SnoozePolicy.nextTrigger(alarm, now) ?: return@mapNotNull null
                val at = Instant.ofEpochMilli(trigger.atEpochMillis).atZone(now.zone)
                if (!at.isBefore(endOfDay)) return@mapNotNull null
                at to alarm.label.ifBlank { "Alarm" }
            }
            .minByOrNull { it.first }
            ?.let { (at, label) -> NextUp(at.toLocalTime(), label) }
        return listOfNotNull(event, alarm).minByOrNull { it.time }
    }

    private companion object {
        const val TOP_STORIES = 8
        const val LIVE_REFRESH_MILLIS = 60_000L
    }
}
