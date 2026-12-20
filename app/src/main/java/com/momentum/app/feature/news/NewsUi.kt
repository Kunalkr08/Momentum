package com.momentum.app.feature.news

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import coil3.compose.SubcomposeAsyncImage
import com.momentum.app.core.designsystem.theme.isMomentumDark
import com.momentum.app.domain.model.NewsArticle
import com.momentum.app.domain.model.NewsTopic
import java.time.Duration
import java.time.Instant

/** Opens a story on the publisher's site: in a Custom Tab where a browser offers one, else any browser. */
fun openArticle(context: Context, url: String) {
    val uri = Uri.parse(url)
    if (uri.scheme != "https" && uri.scheme != "http") return
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(context, uri)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            // No browser at all: nothing to open it with.
        }
    }
}

/** Corners of news cards: smaller than the app's other cards, so pictures keep more of their frame. */
val NewsCardShape = RoundedCornerShape(18.dp)
internal val NewsTileShape = RoundedCornerShape(16.dp)
internal val NewsThumbShape = RoundedCornerShape(12.dp)

/** "Source · 2h ago", leaving out whichever part is unknown. */
fun NewsArticle.metaLine(now: Instant = Instant.now()): String =
    listOfNotNull(source.takeIf { it.isNotBlank() }, publishedAt?.let { timeAgo(it, now) }).joinToString(" · ")

fun timeAgo(at: Instant, now: Instant = Instant.now()): String {
    val minutes = Duration.between(at, now).toMinutes().coerceAtLeast(0)
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "${minutes}m ago"
        minutes < 24 * 60 -> "${minutes / 60}h ago"
        else -> "${minutes / (24 * 60)}d ago"
    }
}

/** Each topic's label color from the design, lifted on dark cards so it stays readable. */
@Composable
fun topicColor(topic: NewsTopic?): Color {
    val base = when (topic) {
        NewsTopic.TECH -> Color(0xFF2F62A8)
        NewsTopic.CRICKET -> Color(0xFF1B6B49)
        NewsTopic.FOOTBALL -> Color(0xFF9A3E0C)
        NewsTopic.F1 -> Color(0xFFB3261E)
        NewsTopic.FOR_YOU, null -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    return if (isMomentumDark && topic != null && topic != NewsTopic.FOR_YOU) lerp(base, Color.White, 0.5f) else base
}

fun topicLabel(topic: NewsTopic?): String? = topic?.takeIf { it != NewsTopic.FOR_YOU }?.label?.uppercase()

/**
 * The article's own picture, or a tinted block with its topic while loading or when it has none.
 * [compactLabel] shortens the topic to fit a small thumbnail, as the design's "FOOT" tag does.
 */
@Composable
fun ArticleImage(article: NewsArticle, modifier: Modifier = Modifier, compactLabel: Boolean = false) {
    val tint = topicColor(article.topic)
    val placeholder: @Composable () -> Unit = {
        Box(
            Modifier.fillMaxSize().background(tint.copy(alpha = if (isMomentumDark) 0.25f else 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            val label = topicLabel(article.topic) ?: "NEWS"
            Text(
                if (compactLabel) label.take(4) else label,
                maxLines = 1,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = tint,
            )
        }
    }
    Box(modifier) {
        if (article.imageUrl == null) {
            placeholder()
        } else {
            SubcomposeAsyncImage(
                model = article.imageUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = { placeholder() },
                error = { placeholder() },
            )
        }
    }
}
