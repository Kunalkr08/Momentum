package com.momentum.app.feature.news

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.momentum.app.core.designsystem.theme.isMomentumDark
import com.momentum.app.domain.model.MatchState
import com.momentum.app.domain.model.ScoreMatch
import com.momentum.app.domain.model.TeamScore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DayFormat = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
private val TimeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

/** "Today, 12:00 pm", "Tomorrow, 6:30 am" or "Mon 21 Dec, 12:00 pm", in the phone's time zone. */
internal fun startLabel(at: Instant, zone: ZoneId = ZoneId.systemDefault(), today: LocalDate = LocalDate.now(zone)): String {
    val local = at.atZone(zone)
    val day = when (local.toLocalDate()) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> local.format(DayFormat)
    }
    return "$day, ${local.format(TimeFormat).lowercase(Locale.getDefault())}"
}

@Composable
fun LiveBadge() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(8.dp).background(Color(0xFFE5484D), CircleShape))
        Text("LIVE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
    }
}

/** A live match or a result: both teams with their scores, and the status line beneath. */
@Composable
fun ScoreCardContent(match: ScoreMatch, modifier: Modifier = Modifier) {
    Column(modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                listOfNotNull(match.title.ifBlank { null }, "Your team".takeIf { match.followed }).joinToString(" · "),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            when (match.state) {
                MatchState.LIVE -> LiveBadge()
                MatchState.RESULT -> Text(
                    listOfNotNull("Result", match.startsAt?.atZone(ZoneId.systemDefault())?.format(DayFormat)).joinToString(" · "),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                MatchState.UPCOMING -> Unit
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TeamSide(match.teams[0], alignEnd = false, first = true, upcoming = match.state == MatchState.UPCOMING, modifier = Modifier.weight(1f))
            Text("vs", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TeamSide(match.teams[1], alignEnd = true, first = false, upcoming = match.state == MatchState.UPCOMING, modifier = Modifier.weight(1f))
        }
        val status = if (match.state == MatchState.UPCOMING) match.startsAt?.let { "Starts ${startLabel(it)}" } ?: match.status else match.status
        if (status.isNotBlank()) {
            Text(
                status,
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

/** One line for a fixture: "Next · Thailand vs Philippines" and when it starts. */
@Composable
fun UpcomingRow(match: ScoreMatch, label: String? = null, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                listOfNotNull(label, "${match.teams[0].name} vs ${match.teams[1].name}").joinToString(" · "),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                match.title,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            match.startsAt?.let { startLabel(it) } ?: "Time to be confirmed",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun TeamSide(team: TeamScore, alignEnd: Boolean, first: Boolean, upcoming: Boolean, modifier: Modifier) {
    val dark = isMomentumDark
    val badge: @Composable () -> Unit = {
        Box(
            Modifier.size(40.dp).background(
                when {
                    first && dark -> Color(0xFF1E3A55)
                    first -> Color(0xFFDDEFFF)
                    dark -> Color(0xFF4A3A12)
                    else -> Color(0xFFFFF1C7)
                },
                CircleShape,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                team.shortName.take(4),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = when {
                    first && dark -> Color(0xFFA9CFF5)
                    first -> Color(0xFF14548F)
                    dark -> Color(0xFFF2D27A)
                    else -> Color(0xFF7A5200)
                },
            )
        }
    }
    val numbers: @Composable () -> Unit = {
        Column(horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start) {
            val text = team.score ?: if (upcoming) team.name else "Yet to bat"
            Text(
                text,
                fontSize = if (team.score != null) 20.sp else 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = if (first) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
