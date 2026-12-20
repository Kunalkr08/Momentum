package com.momentum.app.feature.news

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.momentum.app.core.designsystem.components.MomentumCircleButton
import com.momentum.app.core.designsystem.components.MomentumRowDivider
import com.momentum.app.core.designsystem.components.MomentumSecondaryButton
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.domain.model.Batter
import com.momentum.app.domain.model.Bowler
import com.momentum.app.domain.model.Innings
import com.momentum.app.domain.model.MatchDetail
import com.momentum.app.domain.model.MatchState
import com.momentum.app.domain.model.Squad
import com.momentum.app.domain.repository.FeedRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MatchUiState(
    val detail: MatchDetail? = null,
    val isLoading: Boolean = true,
    val error: String? = null,
)

@HiltViewModel
class MatchViewModel @Inject constructor(
    private val repository: FeedRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val id: String = savedStateHandle.get<String>(ID_ARG).orEmpty()
    private val _state = MutableStateFlow(MatchUiState())
    val state: StateFlow<MatchUiState> = _state.asStateFlow()

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(isLoading = true) }
        viewModelScope.launch { refreshOnce() }
    }

    /** Reloads every minute while the match is live. Call from a lifecycle-scoped effect. */
    suspend fun keepLiveFresh() {
        while (true) {
            delay(LIVE_REFRESH_MILLIS)
            if (_state.value.detail?.match?.state == MatchState.LIVE) refreshOnce()
        }
    }

    private suspend fun refreshOnce() {
        repository.match(id).fold(
            onSuccess = { detail -> _state.value = MatchUiState(detail, isLoading = false) },
            onFailure = {
                _state.update {
                    it.copy(isLoading = false, error = "Couldn't load this match. Check your connection and try again.")
                }
            },
        )
    }

    companion object {
        const val ID_ARG = "id"
        private const val LIVE_REFRESH_MILLIS = 60_000L
    }
}

private enum class MatchTab(val label: String) { SUMMARY("Summary"), SCORECARD("Scorecard"), SQUADS("Squads") }

@Composable
fun MatchScreen(onBack: () -> Unit, viewModel: MatchViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepLiveFresh() }
    }
    var tab by rememberSaveable { mutableStateOf(MatchTab.SUMMARY) }
    val detail = state.detail

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MomentumCircleButton(icon = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", onClick = onBack)
                Text("Match", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            }
        }
        when {
            detail == null && state.isLoading -> item {
                Box(Modifier.fillMaxWidth().padding(vertical = 64.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            detail == null -> item {
                Note(state.error ?: "This match isn't available.", actionLabel = "Try again", onAction = viewModel::load)
            }
            else -> {
                item(key = "header") {
                    MomentumSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = NewsCardShape) {
                        ScoreCardContent(detail.match)
                    }
                }
                if (detail.stale) {
                    item { Note("Today's free allowance for match details is used up, so this may be a little out of date.") }
                }
                item(key = "tabs") {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(MatchTab.entries.size) { index ->
                            val entry = MatchTab.entries[index]
                            TopicChip(entry.label, selected = entry == tab, onClick = { tab = entry })
                        }
                    }
                }
                when (tab) {
                    MatchTab.SUMMARY -> summaryItems(detail)
                    MatchTab.SCORECARD -> scorecardItems(detail)
                    MatchTab.SQUADS -> squadItems(detail)
                }
            }
        }
    }
}

private fun LazyListScope.summaryItems(detail: MatchDetail) {
    item(key = "facts") {
        val match = detail.match
        val facts = listOfNotNull(
            (match.status.ifBlank { null } ?: detail.winner?.let { "$it won" })?.let { "Result" to it }
                ?.takeIf { match.state == MatchState.RESULT },
            match.status.ifBlank { null }?.let { "Status" to it }?.takeIf { match.state == MatchState.LIVE },
            match.startsAt?.let { (if (match.state == MatchState.UPCOMING) "Starts" else "Started") to startLabel(it) },
            detail.toss?.let { "Toss" to it },
            detail.venue?.let { "Venue" to it },
            match.title.ifBlank { null }?.let { "Series" to it },
        )
        MomentumSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = NewsCardShape) {
            Column(Modifier.padding(vertical = 6.dp)) {
                facts.forEachIndexed { index, (label, value) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
                        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    }
                    if (index < facts.lastIndex) MomentumRowDivider(startInset = 18.dp)
                }
            }
        }
    }
    val batters = detail.innings.flatMap { it.batting }.sortedByDescending { it.runs }.take(3)
    val bowlers = detail.innings.flatMap { it.bowling }.sortedWith(compareByDescending<Bowler> { it.wickets }.thenBy { it.runs }).take(3)
    if (batters.isNotEmpty()) {
        item(key = "top-batters") {
            Leaders("Top batters", batters.map { it.name to "${it.runs} (${it.balls})" })
        }
    }
    if (bowlers.isNotEmpty()) {
        item(key = "top-bowlers") {
            Leaders("Top bowlers", bowlers.map { it.name to "${it.wickets}/${it.runs} (${overs(it.overs)})" })
        }
    }
    if (batters.isEmpty() && detail.scorecardNote != null) item { Note(detail.scorecardNote) }
}

private fun LazyListScope.scorecardItems(detail: MatchDetail) {
    if (detail.innings.isEmpty()) {
        item { Note(detail.scorecardNote ?: "The scorecard isn't available for this match.") }
        return
    }
    detail.innings.forEachIndexed { index, innings ->
        item(key = "innings-$index") { InningsCard(innings) }
    }
}

private fun LazyListScope.squadItems(detail: MatchDetail) {
    if (detail.squads.isEmpty()) {
        item { Note(detail.squadNote ?: "Squads aren't available for this match.") }
        return
    }
    detail.squads.forEachIndexed { index, squad ->
        item(key = "squad-$index") { SquadCard(squad) }
    }
    item {
        Text(
            "The free score service doesn't name the playing XI. Once a match starts, players who batted or bowled are marked as playing.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

@Composable
private fun Leaders(title: String, rows: List<Pair<String, String>>) {
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 6.dp))
        MomentumSurface(modifier = Modifier.fillMaxWidth(), shape = NewsCardShape) {
            Column(Modifier.padding(vertical = 6.dp)) {
                rows.forEachIndexed { index, (name, figure) ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(figure, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                    }
                    if (index < rows.lastIndex) MomentumRowDivider(startInset = 18.dp)
                }
            }
        }
    }
}

@Composable
private fun InningsCard(innings: Innings) {
    MomentumSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = NewsCardShape) {
        Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(innings.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                innings.score?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold) }
            }
            if (innings.batting.isNotEmpty()) {
                TableHeader("Batter", listOf("R", "B", "4s", "6s", "SR"))
                innings.batting.forEach { BatterRow(it) }
            }
            if (innings.bowling.isNotEmpty()) {
                TableHeader("Bowler", listOf("O", "M", "R", "W", "Econ"))
                innings.bowling.forEach { BowlerRow(it) }
            }
        }
    }
}

private val NumberWidths = listOf(34.dp, 30.dp, 26.dp, 26.dp, 46.dp)

@Composable
private fun TableHeader(first: String, columns: List<String>) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 2.dp)) {
        Text(first, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        columns.forEachIndexed { index, label ->
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(NumberWidths[index]))
        }
    }
}

@Composable
private fun NumberCells(values: List<String>, boldFirst: Boolean) {
    values.forEachIndexed { index, value ->
        Text(
            value,
            fontSize = 13.sp,
            fontWeight = if (index == 0 && boldFirst) FontWeight.Bold else FontWeight.Normal,
            textAlign = TextAlign.End,
            modifier = Modifier.width(NumberWidths[index]),
        )
    }
}

@Composable
private fun BatterRow(batter: Batter) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.weight(1f).padding(end = 6.dp)) {
            Text(batter.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            batter.dismissal?.let {
                Text(it, fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        NumberCells(
            listOf(batter.runs.toString(), batter.balls.toString(), batter.fours.toString(), batter.sixes.toString(), batter.strikeRate?.let { oneDecimal(it) } ?: "–"),
            boldFirst = true,
        )
    }
}

@Composable
private fun BowlerRow(bowler: Bowler) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(bowler.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 6.dp))
        NumberCells(
            listOf(overs(bowler.overs), bowler.maidens.toString(), bowler.runs.toString(), bowler.wickets.toString(), bowler.economy?.let { oneDecimal(it) } ?: "–"),
            boldFirst = false,
        )
    }
}

@Composable
private fun SquadCard(squad: Squad) {
    val known = squad.players.any { it.played != null }
    val groups = if (known) {
        listOf("Played" to squad.players.filter { it.played == true }, "Didn't bat or bowl" to squad.players.filter { it.played != true })
            .filter { it.second.isNotEmpty() }
    } else {
        listOf("Squad" to squad.players)
    }
    MomentumSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = NewsCardShape) {
        Column(Modifier.padding(vertical = 14.dp)) {
            Text(squad.team, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp))
            groups.forEach { (label, players) ->
                Text(
                    "${label.uppercase(Locale.getDefault())} · ${players.size}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp),
                )
                players.forEach { player ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(player.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        player.role?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Note(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    MomentumSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = NewsCardShape) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (actionLabel != null && onAction != null) MomentumSecondaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

private fun oneDecimal(value: Double) = String.format(Locale.getDefault(), "%.1f", value)

/** 9.4 overs stays "9.4"; 10.0 reads "10". */
private fun overs(value: Double): String = if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
