package com.momentum.app.feature.news

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.momentum.app.core.designsystem.components.MomentumCircleButton
import com.momentum.app.core.designsystem.components.MomentumSecondaryButton
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.theme.isMomentumDark
import com.momentum.app.domain.model.NewsArticle
import com.momentum.app.domain.model.NewsTopic
import com.momentum.app.domain.model.ScoreMatch
import com.momentum.app.core.designsystem.components.MomentumRowDivider

private val CardShape = NewsCardShape
private val TileShape = NewsTileShape
private val HeroGreen = Color(0xFF0E2E21)

@Composable
fun NewsScreen(
    onBack: () -> Unit,
    onOpenArticle: (id: String) -> Unit,
    onOpenMatch: (id: String) -> Unit,
    viewModel: NewsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val open: (NewsArticle) -> Unit = { onOpenArticle(it.id) }
    BackHandler(enabled = state.showingSaved) { viewModel.closeSavedView() }

    LazyColumn(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(top = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MomentumCircleButton(
                    icon = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = if (state.showingSaved) "Back to news" else "Back to Home",
                    onClick = { if (state.showingSaved) viewModel.closeSavedView() else onBack() },
                )
                Text(
                    if (state.showingSaved) "Saved" else "News",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.weight(1f),
                )
                MomentumCircleButton(
                    icon = if (state.showingSaved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (state.showingSaved) "Show all news" else "Saved stories",
                    onClick = viewModel::toggleSavedView,
                )
            }
        }

        if (state.showingSaved) {
            savedItems(state, open, viewModel::toggleSaved)
            return@LazyColumn
        }

        item {
            // Start scrolled so the selected chip shows, e.g. "Scores" when opened from Home.
            val chips = rememberLazyListState(
                initialFirstVisibleItemIndex = if (state.showingScores) NewsTopic.entries.size else state.topic.ordinal,
            )
            LazyRow(
                state = chips,
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(NewsTopic.entries, key = { it.key }) { topic ->
                    TopicChip(topic.label, selected = !state.showingScores && topic == state.topic, onClick = { viewModel.selectTopic(topic) })
                }
                item(key = NewsViewModel.SCORES) {
                    TopicChip("Scores", selected = state.showingScores, onClick = viewModel::showScores)
                }
            }
        }

        if (state.showingScores) {
            scoreItems(state.scores, onRetry = viewModel::retryScores, onOpenMatch = onOpenMatch)
            return@LazyColumn
        }

        val articles = state.articles
        when {
            articles.isEmpty() && state.isLoading -> item {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            articles.isEmpty() && state.error != null -> item {
                MessageCard(state.error!!, actionLabel = "Try again", onAction = viewModel::retry)
            }
            articles.isEmpty() -> item {
                MessageCard("No ${state.topic.label.lowercase()} stories right now. Check back later.", actionLabel = "Refresh", onAction = viewModel::retry)
            }
            else -> {
                val layout = NewsLayout.of(articles)
                val savedIds = state.savedIds
                item(key = "top-${layout.top.id}") {
                    TopStoryCard(layout.top, saved = layout.top.id in savedIds, onOpen = open, onToggleSaved = viewModel::toggleSaved)
                }
                layout.grid.chunked(2).forEach { row ->
                    item(key = "grid-${row.first().id}") {
                        // Both cards in a row take the taller one's height, as in the design's grid.
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            row.forEach { article ->
                                PictureCard(article, onOpen = open, modifier = Modifier.weight(1f).fillMaxHeight())
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                if (layout.rest.isNotEmpty()) {
                    item(key = "rest") {
                        HeadlineList(layout.rest, savedIds, onOpen = open, onToggleSaved = viewModel::toggleSaved)
                    }
                }
                item {
                    Text(
                        "Tap a story for its summary; the full story is on the publisher's site. Pictures come from each article.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }
        }
    }
}

/** Splits a topic's stories into the big top story, a picture grid and a headline list. */
internal data class NewsLayout(val top: NewsArticle, val grid: List<NewsArticle>, val rest: List<NewsArticle>) {
    companion object {
        fun of(articles: List<NewsArticle>): NewsLayout {
            val top = articles.firstOrNull { it.imageUrl != null } ?: articles.first()
            val remaining = articles - top
            val grid = remaining.filter { it.imageUrl != null }.take(GRID_SIZE).let { if (it.size % 2 == 1) it.dropLast(1) else it }
            return NewsLayout(top, grid, remaining - grid.toSet())
        }

        private const val GRID_SIZE = 4
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.savedItems(
    state: NewsUiState,
    onOpen: (NewsArticle) -> Unit,
    onToggleSaved: (NewsArticle) -> Unit,
) {
    if (state.saved.isEmpty()) {
        item {
            MessageCard("Nothing saved yet. Tap the bookmark on a story to keep it for later.")
        }
    } else {
        item { HeadlineList(state.saved, state.savedIds, onOpen = onOpen, onToggleSaved = onToggleSaved) }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.scoreItems(
    scores: ScoresLoad,
    onRetry: () -> Unit,
    onOpenMatch: (String) -> Unit,
) {
    val board = scores.board
    when {
        board == null && scores.isLoading -> item {
            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        board == null -> item {
            MessageCard("Couldn't load scores. Check your connection and try again.", actionLabel = "Try again", onAction = onRetry)
        }
        board.isEmpty -> item {
            MessageCard("No matches to show right now. Check back later.", actionLabel = "Refresh", onAction = onRetry)
        }
        else -> {
            scoreGroup("Live now", board.live, onOpenMatch)
            scoreGroup("Results", board.recent, onOpenMatch)
            if (board.upcoming.isNotEmpty()) {
                item(key = "upcoming") {
                    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ScoreGroupTitle("Coming up")
                        MomentumSurface(modifier = Modifier.fillMaxWidth(), shape = CardShape) {
                            Column {
                                board.upcoming.forEachIndexed { index, match ->
                                    UpcomingRow(match, modifier = Modifier.clickable { onOpenMatch(match.id) })
                                    if (index < board.upcoming.lastIndex) MomentumRowDivider(startInset = 18.dp)
                                }
                            }
                        }
                    }
                }
            }
            item {
                Text(
                    "Cricket scores from CricketData. Live scores update every few minutes while your team plays.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.scoreGroup(
    title: String,
    matches: List<ScoreMatch>,
    onOpenMatch: (String) -> Unit,
) {
    if (matches.isEmpty()) return
    item(key = "title-$title") { ScoreGroupTitle(title, Modifier.padding(horizontal = 16.dp)) }
    matches.forEach { match ->
        item(key = "$title-${match.id}") {
            MomentumSurface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                shape = CardShape,
                onClick = { onOpenMatch(match.id) },
            ) {
                ScoreCardContent(match)
            }
        }
    }
}

@Composable
private fun ScoreGroupTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, style = MaterialTheme.typography.titleLarge, modifier = modifier.padding(horizontal = 6.dp))
}

@Composable
internal fun TopicChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val selectedColor = if (isMomentumDark) MaterialTheme.colorScheme.primary else HeroGreen
    Surface(
        onClick = onClick,
        modifier = Modifier.height(44.dp).semantics { stateDescription = if (selected) "Selected" else "Not selected" },
        shape = RoundedCornerShape(50),
        color = if (selected) selectedColor else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) {
            if (isMomentumDark) MaterialTheme.colorScheme.onPrimary else Color.White
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun TopicLabel(article: NewsArticle, suffix: String? = null) {
    val label = listOfNotNull(topicLabel(article.topic), suffix).joinToString(" · ")
    if (label.isNotEmpty()) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            color = topicColor(article.topic),
        )
    }
}

@Composable
private fun BookmarkButton(article: NewsArticle, saved: Boolean, onToggleSaved: (NewsArticle) -> Unit) {
    IconButton(
        onClick = { onToggleSaved(article) },
        modifier = Modifier.size(44.dp).semantics {
            contentDescription = if (saved) "Remove from saved" else "Save for later"
        },
    ) {
        Icon(
            if (saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
            contentDescription = null,
            tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun TopStoryCard(
    article: NewsArticle,
    saved: Boolean,
    onOpen: (NewsArticle) -> Unit,
    onToggleSaved: (NewsArticle) -> Unit,
) {
    MomentumSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = CardShape, onClick = { onOpen(article) }) {
        Column {
            ArticleImage(article, Modifier.fillMaxWidth().height(200.dp))
            Column(
                modifier = Modifier.padding(start = 18.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TopicLabel(article, suffix = "TOP STORY")
                Text(
                    article.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 10.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        article.metaLine(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    BookmarkButton(article, saved, onToggleSaved)
                }
            }
        }
    }
}

@Composable
private fun PictureCard(article: NewsArticle, onOpen: (NewsArticle) -> Unit, modifier: Modifier = Modifier) {
    MomentumSurface(modifier = modifier, shape = TileShape, onClick = { onOpen(article) }) {
        Column(Modifier.fillMaxHeight()) {
            ArticleImage(article, Modifier.fillMaxWidth().height(110.dp))
            Column(
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TopicLabel(article)
                Text(
                    article.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    article.publishedAt?.let { timeAgo(it) } ?: article.source,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun HeadlineList(
    articles: List<NewsArticle>,
    savedIds: Set<String>,
    onOpen: (NewsArticle) -> Unit,
    onToggleSaved: (NewsArticle) -> Unit,
) {
    MomentumSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = CardShape) {
        Column(Modifier.padding(6.dp)) {
            articles.forEach { article ->
                Surface(
                    onClick = { onOpen(article) },
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Transparent,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ArticleImage(article, Modifier.size(64.dp).clip(NewsThumbShape), compactLabel = true)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                article.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                listOfNotNull(article.topic?.takeIf { it != NewsTopic.FOR_YOU }?.label, article.metaLine().ifBlank { null })
                                    .joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BookmarkButton(article, article.id in savedIds, onToggleSaved)
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageCard(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    MomentumSurface(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), shape = CardShape) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) MomentumSecondaryButton(text = actionLabel, onClick = onAction)
        }
    }
}
