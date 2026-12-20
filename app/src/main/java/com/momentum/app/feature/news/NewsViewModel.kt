package com.momentum.app.feature.news

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.domain.model.NewsArticle
import com.momentum.app.domain.model.NewsTopic
import com.momentum.app.domain.model.ScoreBoard
import com.momentum.app.domain.repository.FeedRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NewsUiState(
    val topic: NewsTopic = NewsTopic.FOR_YOU,
    val articles: List<NewsArticle> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
    val showingSaved: Boolean = false,
    val saved: List<NewsArticle> = emptyList(),
    val showingScores: Boolean = false,
    val scores: ScoresLoad = ScoresLoad(),
) {
    val savedIds: Set<String> get() = saved.mapTo(HashSet()) { it.id }
}

/** The Scores tab: [board] is null until loaded, and stays null if loading failed. */
data class ScoresLoad(val board: ScoreBoard? = null, val isLoading: Boolean = true)

private data class TopicLoad(
    val topic: NewsTopic,
    val articles: List<NewsArticle> = emptyList(),
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class NewsViewModel @Inject constructor(
    private val repository: FeedRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val initialArg = savedStateHandle.get<String>(TOPIC_ARG)
    private val load = MutableStateFlow(TopicLoad(NewsTopic.fromKey(initialArg) ?: NewsTopic.FOR_YOU))
    private val showingSaved = MutableStateFlow(false)
    private val showingScores = MutableStateFlow(initialArg == SCORES)
    private val scores = MutableStateFlow(ScoresLoad())
    private var loadJob: Job? = null
    private var scoresJob: Job? = null

    val state: StateFlow<NewsUiState> = combine(
        load,
        showingSaved,
        repository.observeSaved(),
        showingScores,
        scores,
    ) { load, savedView, saved, scoresView, scores ->
        NewsUiState(
            topic = load.topic,
            articles = load.articles,
            isLoading = load.isLoading,
            error = load.error,
            showingSaved = savedView,
            saved = saved,
            showingScores = scoresView,
            scores = scores,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        NewsUiState(topic = load.value.topic, showingScores = showingScores.value),
    )

    init {
        fetch(load.value.topic, forceRefresh = false)
        if (showingScores.value) fetchScores(forceRefresh = false)
    }

    fun showScores() {
        showingSaved.value = false
        showingScores.value = true
        if (scores.value.board == null || !scores.value.isLoading) fetchScores(forceRefresh = false)
    }

    fun retryScores() = fetchScores(forceRefresh = true)

    private fun fetchScores(forceRefresh: Boolean) {
        scoresJob?.cancel()
        scores.update { it.copy(isLoading = true) }
        scoresJob = viewModelScope.launch {
            val board = repository.scores(forceRefresh).getOrNull()
            scores.value = ScoresLoad(board ?: scores.value.board, isLoading = false)
        }
    }

    fun selectTopic(topic: NewsTopic) {
        showingSaved.value = false
        showingScores.value = false
        if (topic == load.value.topic && load.value.error == null && !load.value.isLoading) return
        fetch(topic, forceRefresh = false)
    }

    fun retry() = fetch(load.value.topic, forceRefresh = true)

    fun toggleSavedView() {
        showingSaved.update { !it }
    }

    fun closeSavedView() {
        showingSaved.value = false
    }

    fun toggleSaved(article: NewsArticle) {
        val saved = article.id in state.value.savedIds
        viewModelScope.launch { repository.setSaved(article, !saved) }
    }

    private fun fetch(topic: NewsTopic, forceRefresh: Boolean) {
        loadJob?.cancel()
        load.value = TopicLoad(topic, articles = if (load.value.topic == topic) load.value.articles else emptyList())
        loadJob = viewModelScope.launch {
            repository.news(topic, forceRefresh).fold(
                onSuccess = { articles -> load.value = TopicLoad(topic, articles, isLoading = false) },
                onFailure = {
                    load.value = TopicLoad(topic, load.value.articles, isLoading = false, error = "Couldn't load stories. Check your connection and try again.")
                },
            )
        }
    }

    companion object {
        const val TOPIC_ARG = "topic"

        /** The [TOPIC_ARG] value that opens the Scores tab. */
        const val SCORES = "scores"
    }
}
