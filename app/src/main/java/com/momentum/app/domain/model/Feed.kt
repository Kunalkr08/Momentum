package com.momentum.app.domain.model

import java.time.Instant

/** Weather now, today's high and air quality near the phone. Any field may be missing. */
data class WeatherBrief(
    val temperatureC: Double?,
    val highC: Double?,
    val weatherCode: Int?,
    val condition: String?,
    val isDay: Boolean,
    val airQualityLabel: String?,
)

enum class NewsTopic(val key: String, val label: String) {
    FOR_YOU("for_you", "For you"),
    TECH("tech", "Tech"),
    CRICKET("cricket", "Cricket"),
    FOOTBALL("football", "Football"),
    F1("f1", "F1"),
    ;

    companion object {
        fun fromKey(key: String?): NewsTopic? = entries.firstOrNull { it.key == key }
    }
}

/**
 * A headline. [summary] is the short description the news provider publishes for it (a sentence or
 * two), shown in the app; the full story stays on the publisher's site at [url].
 */
data class NewsArticle(
    val id: String,
    val title: String,
    val source: String,
    val url: String,
    val imageUrl: String?,
    val topic: NewsTopic?,
    val publishedAt: Instant?,
    val summary: String? = null,
)

data class TeamScore(
    val name: String,
    val shortName: String,
    val score: String?,
    val detail: String?,
)

enum class MatchState { LIVE, RESULT, UPCOMING }

/** A match in play, just finished or still to come. [followed] marks one of the followed teams. */
data class ScoreMatch(
    val id: String,
    val sport: String,
    val title: String,
    val status: String,
    val state: MatchState,
    val startsAt: Instant?,
    val followed: Boolean,
    val teams: List<TeamScore>,
)

/** Live matches, recent results and upcoming fixtures, followed teams first in each. */
data class ScoreBoard(
    val live: List<ScoreMatch>,
    val recent: List<ScoreMatch>,
    val upcoming: List<ScoreMatch>,
) {
    val isEmpty: Boolean get() = live.isEmpty() && recent.isEmpty() && upcoming.isEmpty()

    companion object {
        val EMPTY = ScoreBoard(emptyList(), emptyList(), emptyList())
    }
}
