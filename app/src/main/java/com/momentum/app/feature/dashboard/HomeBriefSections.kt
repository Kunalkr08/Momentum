package com.momentum.app.feature.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Dehaze
import androidx.compose.material.icons.outlined.FilterDrama
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.NightsStay
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.momentum.app.core.designsystem.components.MomentumProgressRing
import com.momentum.app.core.designsystem.components.MomentumSurface
import com.momentum.app.core.designsystem.components.SectionHeader
import com.momentum.app.core.format.formatRupees
import com.momentum.app.domain.model.LiveMatch
import com.momentum.app.domain.model.NewsArticle
import com.momentum.app.domain.model.TeamScore
import com.momentum.app.domain.model.WeatherBrief
import com.momentum.app.feature.news.ArticleImage
import com.momentum.app.feature.news.metaLine
import com.momentum.app.feature.news.topicColor
import com.momentum.app.feature.news.topicLabel
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** The morning brief's own palette: the same in light and dark themes. */
private object Brief {
    val Hero = Color(0xFF0E2E21)
    val Tile = Color(0xFF17402F)
    val Mint = Color(0xFF7EE2A8)
    val Muted = Color(0xFFB9D3C5)
    val Track = Color(0xFF2A5C47)
    val StreakText = Color(0xFFCFEBDC)
    val Flame = Color(0xFFFFB27A)
    val Sun = Color(0xFFFFD27A)
}

internal val HomeCardShape = RoundedCornerShape(28.dp)

@Composable
internal fun MorningBriefCard(
    brief: HomeBriefUiState,
    completed: Int,
    total: Int,
    progress: Float,
    streak: Int,
    onShowWeather: () -> Unit,
    onShowCalendar: () -> Unit,
    onOpenFinance: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxWidth(), shape = HomeCardShape, color = Brief.Hero, contentColor = Color.White) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(Modifier.weight(1f)) {
                    val weather = brief.weather
                    when {
                        weather?.temperatureC != null -> WeatherNow(weather)
                        brief.canAskForLocation -> ShowWeatherButton(onShowWeather)
                        else -> Text(
                            if (total == 0) "Nothing due today" else "$completed of $total done",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                MomentumProgressRing(
                    progress = progress,
                    modifier = Modifier.size(60.dp).semantics {
                        contentDescription = "$completed of $total habits done"
                    },
                    strokeWidth = 6.dp,
                    color = Brief.Mint,
                    trackColor = Brief.Track,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clearAndSetSemantics { }) {
                        Text("$completed/$total", fontSize = 14.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = Brief.Mint)
                        Text("habits", fontSize = 9.sp, lineHeight = 11.sp, color = Brief.Muted)
                    }
                }
            }

            val tiles = buildList<@Composable (Modifier) -> Unit> {
                brief.nextUp?.let { next ->
                    add { m -> BriefTile("Next up · ${next.time.format(TimeFormat)}", next.title, m) }
                } ?: run {
                    if (brief.canAskForCalendar) {
                        add { m -> BriefTile("Next up", "Show calendar", m, icon = Icons.Outlined.CalendarMonth, onClick = onShowCalendar) }
                    }
                }
                brief.spentYesterdayMinor?.let { spent ->
                    add { m -> BriefTile("Spent yesterday", formatRupees(spent), m, onClick = onOpenFinance) }
                }
            }
            if (tiles.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    tiles.forEach { tile -> tile(Modifier.weight(1f)) }
                }
            }

            StreakLine(streak = streak, remaining = (total - completed).coerceAtLeast(0), total = total)
        }
    }
}

private val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())

@Composable
private fun WeatherNow(weather: WeatherBrief) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val code = weather.weatherCode
        if (weather.isDay && (code == null || code in 0..2)) {
            // The design's own sun-behind-a-cloud mark for fair weather.
            SunAndCloud(showCloud = code != 0, modifier = Modifier.size(44.dp))
        } else {
            val (icon, tint) = weatherIcon(code, weather.isDay)
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(40.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                buildAnnotatedString {
                    append("${weather.temperatureC!!.roundToInt()}°")
                    weather.condition?.let { condition ->
                        withStyle(SpanStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Brief.Muted)) {
                            append(" $condition")
                        }
                    }
                },
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val details = listOfNotNull(
                weather.highC?.let { "High ${it.roundToInt()}°" },
                weather.airQualityLabel?.let { "Air quality: ${it.lowercase()}" },
            )
            if (details.isNotEmpty()) {
                Text(details.joinToString(" · "), fontSize = 12.sp, lineHeight = 16.sp, color = Brief.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ShowWeatherButton(onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(18.dp), color = Brief.Tile, contentColor = Color.White) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = Brief.Mint, modifier = Modifier.size(18.dp))
            Text("Show local weather", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun BriefTile(
    label: String,
    value: String,
    modifier: Modifier,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val content: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, fontSize = 12.sp, color = Brief.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (icon != null) Icon(icon, contentDescription = null, tint = Brief.Mint, modifier = Modifier.size(16.dp))
                Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
    val shape = RoundedCornerShape(18.dp)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier, shape = shape, color = Brief.Tile, contentColor = Color.White, content = content)
    } else {
        Surface(modifier = modifier, shape = shape, color = Brief.Tile, contentColor = Color.White, content = content)
    }
}

@Composable
private fun StreakLine(streak: Int, remaining: Int, total: Int) {
    val text = when {
        total == 0 -> "Nothing due today. Enjoy your rest day."
        streak <= 0 -> "Check off a habit to start a streak."
        remaining == 0 -> "$streak-day streak. All done for today."
        else -> "$streak-day streak. ${countWord(remaining)} ${if (remaining == 1) "habit" else "habits"} left to keep it going."
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(Icons.Outlined.LocalFireDepartment, contentDescription = null, tint = Brief.Flame, modifier = Modifier.size(16.dp))
        Text(text, fontSize = 13.sp, color = Brief.StreakText)
    }
}

private fun countWord(count: Int): String =
    listOf("One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine").getOrNull(count - 1) ?: count.toString()

private val CloudPath = PathParser().parsePathString("M17 38h18a6 6 0 0 0 0-12 8 8 0 0 0-15 2 5 5 0 0 0-3 10z").toPath()
private val SunRays = listOf(
    Offset(18f, 3f) to Offset(18f, 6f), Offset(18f, 30f) to Offset(18f, 33f),
    Offset(3f, 18f) to Offset(6f, 18f), Offset(30f, 18f) to Offset(33f, 18f),
    Offset(7.4f, 7.4f) to Offset(9.5f, 9.5f), Offset(26.5f, 26.5f) to Offset(28.6f, 28.6f),
    Offset(7.4f, 28.6f) to Offset(9.5f, 26.5f), Offset(26.5f, 9.5f) to Offset(28.6f, 7.4f),
)

/** Drawn on a 44-unit grid, as in the design. */
@Composable
private fun SunAndCloud(showCloud: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val unit = size.minDimension / 44f
        scale(unit, unit, pivot = Offset.Zero) {
            drawCircle(Brief.Sun, radius = 9f, center = Offset(18f, 18f))
            SunRays.forEach { (start, end) -> drawLine(Brief.Sun, start, end, strokeWidth = 2.4f, cap = StrokeCap.Round) }
            if (showCloud) drawPath(CloudPath, Color(0xFFE9F2EC))
        }
    }
}

private fun weatherIcon(code: Int?, isDay: Boolean): Pair<ImageVector, Color> = when (code) {
    0, 1 -> if (isDay) Icons.Outlined.WbSunny to Brief.Sun else Icons.Outlined.NightsStay to Brief.Muted
    2 -> Icons.Outlined.FilterDrama to Brief.Sun
    3 -> Icons.Outlined.Cloud to Color(0xFFE9F2EC)
    45, 48 -> Icons.Outlined.Dehaze to Color(0xFFE9F2EC)
    in 51..67, in 80..82 -> Icons.Outlined.Umbrella to Color(0xFF8DB4EE)
    in 71..77, 85, 86 -> Icons.Outlined.AcUnit to Color(0xFFE9F2EC)
    in 95..99 -> Icons.Outlined.Thunderstorm to Brief.Sun
    else -> Icons.Outlined.FilterDrama to Brief.Sun
}

@Composable
internal fun LiveScoreSection(match: LiveMatch, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Live now", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(8.dp).background(Color(0xFFE5484D), CircleShape))
                Text("LIVE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
            }
        }
        MomentumSurface(modifier = Modifier.fillMaxWidth(), shape = HomeCardShape, onClick = onOpen) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    listOf(match.title.ifBlank { match.sport.replaceFirstChar { it.uppercase() } }, "Your team").joinToString(" · "),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TeamSide(match.teams[0], alignEnd = false, emphasized = true, modifier = Modifier.weight(1f))
                    Text("vs", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TeamSide(match.teams[1], alignEnd = true, emphasized = false, modifier = Modifier.weight(1f))
                }
                if (match.status.isNotBlank()) {
                    Text(
                        match.status,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.background, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TeamSide(team: TeamScore, alignEnd: Boolean, emphasized: Boolean, modifier: Modifier) {
    val badge: @Composable () -> Unit = {
        Box(
            Modifier.size(40.dp).background(
                if (emphasized) Color(0xFFDDEFFF) else Color(0xFFFFF1C7),
                CircleShape,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                team.shortName.take(4),
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (emphasized) Color(0xFF14548F) else Color(0xFF7A5200),
            )
        }
    }
    val numbers: @Composable () -> Unit = {
        Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
            Text(
                team.score ?: "Yet to bat",
                fontSize = if (team.score != null) 20.sp else 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (emphasized) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            team.detail?.let {
                Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, textAlign = if (alignEnd) TextAlign.End else TextAlign.Start)
            }
        }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp, if (alignEnd) Alignment.End else Alignment.Start),
    ) {
        if (alignEnd) {
            numbers()
            badge()
        } else {
            badge()
            numbers()
        }
    }
}

@Composable
internal fun TopStoriesSection(
    stories: List<NewsArticle>,
    onSeeAll: () -> Unit,
    onOpenStory: (NewsArticle) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = "Top stories",
            trailing = "See all",
            onTrailingClick = onSeeAll,
            modifier = Modifier.padding(horizontal = 22.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(stories, key = { it.id }) { story -> StoryCard(story, onOpenStory) }
        }
    }
}

@Composable
private fun StoryCard(story: NewsArticle, onOpen: (NewsArticle) -> Unit) {
    MomentumSurface(modifier = Modifier.width(250.dp), shape = RoundedCornerShape(24.dp), onClick = { onOpen(story) }) {
        Column {
            ArticleImage(story, Modifier.fillMaxWidth().height(140.dp))
            Column(
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                topicLabel(story.topic)?.let { label ->
                    Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, color = topicColor(story.topic))
                }
                Text(
                    story.title,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    minLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    story.metaLine(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
