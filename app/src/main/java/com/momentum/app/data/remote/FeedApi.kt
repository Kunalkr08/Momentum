package com.momentum.app.data.remote

import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

data class BriefDto(
    val temperatureC: Double? = null,
    val highC: Double? = null,
    val weatherCode: Int? = null,
    val condition: String? = null,
    val isDay: Boolean? = null,
    val airQualityIndex: Int? = null,
    val airQualityLabel: String? = null,
)

data class NewsArticleDto(
    val id: String? = null,
    val title: String? = null,
    val source: String? = null,
    val url: String? = null,
    val imageUrl: String? = null,
    val topic: String? = null,
    val publishedAt: String? = null,
    val summary: String? = null,
)

data class NewsDto(
    val topic: String? = null,
    val articles: List<NewsArticleDto>? = null,
)

data class TeamScoreDto(
    val name: String? = null,
    val shortName: String? = null,
    val score: String? = null,
    val detail: String? = null,
)

data class ScoreMatchDto(
    val id: String? = null,
    val sport: String? = null,
    val title: String? = null,
    val status: String? = null,
    val state: String? = null,
    val startsAt: String? = null,
    val followed: Boolean? = null,
    val teams: List<TeamScoreDto>? = null,
)

data class ScoresDto(
    val live: List<ScoreMatchDto>? = null,
    val recent: List<ScoreMatchDto>? = null,
    val upcoming: List<ScoreMatchDto>? = null,
)

data class BatterDto(
    val name: String? = null,
    val dismissal: String? = null,
    val runs: Int? = null,
    val balls: Int? = null,
    val fours: Int? = null,
    val sixes: Int? = null,
    val strikeRate: Double? = null,
)

data class BowlerDto(
    val name: String? = null,
    val overs: Double? = null,
    val maidens: Int? = null,
    val runs: Int? = null,
    val wickets: Int? = null,
    val economy: Double? = null,
)

data class InningsDto(
    val title: String? = null,
    val score: String? = null,
    val batting: List<BatterDto>? = null,
    val bowling: List<BowlerDto>? = null,
)

data class PlayerDto(val name: String? = null, val role: String? = null, val played: Boolean? = null)

data class SquadDto(val team: String? = null, val players: List<PlayerDto>? = null)

data class MatchDetailDto(
    val id: String? = null,
    val sport: String? = null,
    val title: String? = null,
    val status: String? = null,
    val state: String? = null,
    val startsAt: String? = null,
    val venue: String? = null,
    val toss: String? = null,
    val winner: String? = null,
    val teams: List<TeamScoreDto>? = null,
    val innings: List<InningsDto>? = null,
    val scorecardNote: String? = null,
    val squads: List<SquadDto>? = null,
    val squadNote: String? = null,
    val stale: Boolean? = null,
)

/** The backend's Home feed. These routes need no sign-in, so they go through a client without the account token. */
interface FeedApi {
    @GET("api/v1/brief")
    suspend fun brief(@Query("lat") latitude: Double, @Query("lon") longitude: Double): BriefDto

    @GET("api/v1/news")
    suspend fun news(@Query("topic") topic: String): NewsDto

    @GET("api/v1/scores")
    suspend fun scores(): ScoresDto

    @GET("api/v1/scores/match/{id}")
    suspend fun match(@Path("id") id: String): MatchDetailDto
}
