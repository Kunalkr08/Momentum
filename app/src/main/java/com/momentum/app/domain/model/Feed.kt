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

/** A headline that opens on the publisher's site. The app never keeps an article's text. */
data class NewsArticle(
    val id: String,
    val title: String,
    val source: String,
    val url: String,
    val imageUrl: String?,
    val topic: NewsTopic?,
    val publishedAt: Instant?,
)

data class TeamScore(
    val name: String,
    val shortName: String,
    val score: String?,
    val detail: String?,
)

data class LiveMatch(
    val id: String,
    val sport: String,
    val title: String,
    val status: String,
    val teams: List<TeamScore>,
)
