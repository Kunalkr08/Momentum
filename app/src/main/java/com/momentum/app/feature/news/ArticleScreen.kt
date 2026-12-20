package com.momentum.app.feature.news

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.momentum.app.core.designsystem.components.MomentumCircleButton
import com.momentum.app.core.designsystem.components.MomentumPrimaryButton
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.domain.model.NewsArticle
import com.momentum.app.domain.repository.FeedRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ArticleUiState(
    val article: NewsArticle? = null,
    val isLoading: Boolean = true,
    val saved: Boolean = false,
)

/** One story inside the app: its picture, headline and the provider's short summary. */
@HiltViewModel
class ArticleViewModel @Inject constructor(
    private val repository: FeedRepository,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val id: String = savedStateHandle.get<String>(ID_ARG).orEmpty()
    private val article = MutableStateFlow<NewsArticle?>(null)
    private val loading = MutableStateFlow(true)

    val state: StateFlow<ArticleUiState> = combine(article, loading, repository.observeSaved()) { article, loading, saved ->
        ArticleUiState(article, loading, saved.any { it.id == id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ArticleUiState())

    init {
        viewModelScope.launch {
            article.value = repository.article(id)
            loading.value = false
        }
    }

    fun toggleSaved() {
        val current = article.value ?: return
        val saved = state.value.saved
        viewModelScope.launch { repository.setSaved(current, !saved) }
    }

    companion object {
        const val ID_ARG = "id"
    }
}

@Composable
fun ArticleScreen(onBack: () -> Unit, viewModel: ArticleViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val article = state.article

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MomentumCircleButton(icon = Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", onClick = onBack)
            Spacer(Modifier.weight(1f))
            if (article != null) {
                MomentumCircleButton(
                    icon = Icons.Outlined.Share,
                    contentDescription = "Share story",
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, article.title)
                            .putExtra(Intent.EXTRA_TEXT, "${article.title}\n${article.url}")
                        context.startActivity(Intent.createChooser(send, "Share story"))
                    },
                )
                MomentumCircleButton(
                    icon = if (state.saved) Icons.Outlined.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (state.saved) "Remove from saved" else "Save for later",
                    onClick = viewModel::toggleSaved,
                )
            }
        }

        when {
            article == null && state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            article == null -> Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    "This story is no longer available. Go back and pick another one.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            else -> {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    MomentumSurface(modifier = Modifier.fillMaxWidth(), shape = NewsCardShape) {
                        Column {
                            ArticleImage(article, Modifier.fillMaxWidth().height(220.dp))
                            Column(
                                Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 22.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                topicLabel(article.topic)?.let { label ->
                                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, color = topicColor(article.topic))
                                }
                                Text(article.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                                Text(
                                    article.metaLine(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    article.summary ?: "No summary from this source. Open the full story to read it.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    lineHeight = 24.sp,
                                    color = if (article.summary != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Text(
                        "Summary from ${article.source.ifBlank { "the news provider" }}. The full story is on their site.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                MomentumPrimaryButton(
                    text = "Read full article",
                    onClick = { openArticle(context, article.url) },
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
                )
            }
        }
    }
}
