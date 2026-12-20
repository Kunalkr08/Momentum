package com.momentum.app.data.repository

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.momentum.app.data.remote.FeedApi
import com.momentum.app.data.remote.NewsArticleDto
import com.momentum.app.data.remote.ScoreMatchDto
import com.momentum.app.domain.model.Batter
import com.momentum.app.domain.model.Bowler
import com.momentum.app.domain.model.Innings
import com.momentum.app.domain.model.MatchDetail
import com.momentum.app.domain.model.MatchState
import com.momentum.app.domain.model.Player
import com.momentum.app.domain.model.Squad
import com.momentum.app.domain.model.NewsArticle
import com.momentum.app.domain.model.NewsTopic
import com.momentum.app.domain.model.ScoreBoard
import com.momentum.app.domain.model.ScoreMatch
import com.momentum.app.domain.model.TeamScore
import com.momentum.app.domain.model.WeatherBrief
import com.momentum.app.domain.repository.FeedRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.savedNewsStore by preferencesDataStore(name = "saved_news")
private val SAVED_ARTICLES = stringPreferencesKey("saved_articles")

/** What is stored for a saved story: its headline, link and the provider's short summary, never its text. */
private data class SavedArticleRecord(
    val id: String = "",
    val title: String = "",
    val source: String = "",
    val url: String = "",
    val imageUrl: String? = null,
    val topic: String? = null,
    val publishedAtMillis: Long? = null,
    val summary: String? = null,
)

@Singleton
class FeedRepositoryImpl @Inject constructor(
    private val api: FeedApi,
    private val gson: Gson,
    @ApplicationContext private val context: Context,
) : FeedRepository {
    private data class Cached<T>(val value: T, val atMillis: Long)

    private val briefCache = ConcurrentHashMap<String, Cached<WeatherBrief>>()
    private val newsCache = ConcurrentHashMap<NewsTopic, Cached<List<NewsArticle>>>()
    @Volatile private var scoresCache: Cached<ScoreBoard>? = null

    override suspend fun brief(latitude: Double, longitude: Double, forceRefresh: Boolean): Result<WeatherBrief> {
        val key = String.format(Locale.ROOT, "%.1f,%.1f", latitude, longitude)
        briefCache[key]?.takeIf { !forceRefresh && it.isFresh(BRIEF_TTL_MILLIS) }?.let { return Result.success(it.value) }
        return load {
            val dto = api.brief(latitude, longitude)
            WeatherBrief(
                temperatureC = dto.temperatureC,
                highC = dto.highC,
                weatherCode = dto.weatherCode,
                condition = dto.condition,
                isDay = dto.isDay ?: true,
                airQualityLabel = dto.airQualityLabel,
            ).also { briefCache[key] = Cached(it, now()) }
        }
    }

    override suspend fun news(topic: NewsTopic, forceRefresh: Boolean): Result<List<NewsArticle>> {
        newsCache[topic]?.takeIf { !forceRefresh && it.isFresh(NEWS_TTL_MILLIS) }?.let { return Result.success(it.value) }
        return load {
            api.news(topic.key).articles.orEmpty().mapNotNull { it.toArticle() }
                .also { newsCache[topic] = Cached(it, now()) }
        }
    }

    override suspend fun scores(forceRefresh: Boolean): Result<ScoreBoard> {
        scoresCache?.takeIf { !forceRefresh && it.isFresh(SCORES_TTL_MILLIS) }?.let { return Result.success(it.value) }
        return load {
            val dto = api.scores()
            ScoreBoard(
                live = dto.live.orEmpty().mapNotNull { it.toMatch() },
                recent = dto.recent.orEmpty().mapNotNull { it.toMatch() },
                upcoming = dto.upcoming.orEmpty().mapNotNull { it.toMatch() },
            ).also { scoresCache = Cached(it, now()) }
        }
    }

    override suspend fun match(id: String): Result<MatchDetail> = load {
        val dto = api.match(id)
        val header = ScoreMatchDto(
            id = dto.id,
            sport = dto.sport,
            title = dto.title,
            status = dto.status,
            state = dto.state,
            startsAt = dto.startsAt,
            followed = false,
            teams = dto.teams,
        ).toMatch() ?: error("The match has no teams")
        MatchDetail(
            match = header,
            venue = dto.venue?.takeIf { it.isNotBlank() },
            toss = dto.toss?.takeIf { it.isNotBlank() },
            winner = dto.winner?.takeIf { it.isNotBlank() },
            innings = dto.innings.orEmpty().map { innings ->
                Innings(
                    title = innings.title.orEmpty(),
                    score = innings.score,
                    batting = innings.batting.orEmpty().mapNotNull { batter ->
                        val name = batter.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        Batter(name, batter.dismissal, batter.runs ?: 0, batter.balls ?: 0, batter.fours ?: 0, batter.sixes ?: 0, batter.strikeRate)
                    },
                    bowling = innings.bowling.orEmpty().mapNotNull { bowler ->
                        val name = bowler.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        Bowler(name, bowler.overs ?: 0.0, bowler.maidens ?: 0, bowler.runs ?: 0, bowler.wickets ?: 0, bowler.economy)
                    },
                )
            },
            scorecardNote = dto.scorecardNote,
            squads = dto.squads.orEmpty().mapNotNull { squad ->
                val team = squad.team?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                Squad(team, squad.players.orEmpty().mapNotNull { player ->
                    player.name?.takeIf { it.isNotBlank() }?.let { Player(it, player.role, player.played) }
                })
            },
            squadNote = dto.squadNote,
            stale = dto.stale == true,
        )
    }

    override suspend fun article(id: String): NewsArticle? =
        newsCache.values.asSequence().flatMap { it.value }.firstOrNull { it.id == id }
            ?: observeSaved().first().firstOrNull { it.id == id }

    override fun observeSaved(): Flow<List<NewsArticle>> =
        context.savedNewsStore.data.map { preferences -> decode(preferences[SAVED_ARTICLES]).map { it.toArticle() } }

    override suspend fun setSaved(article: NewsArticle, saved: Boolean) {
        context.savedNewsStore.edit { preferences ->
            val others = decode(preferences[SAVED_ARTICLES]).filter { it.id != article.id }
            val updated = if (saved) listOf(article.toRecord()) + others else others
            preferences[SAVED_ARTICLES] = gson.toJson(updated.take(MAX_SAVED))
        }
    }

    private fun decode(json: String?): List<SavedArticleRecord> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            gson.fromJson<List<SavedArticleRecord>>(json, object : TypeToken<List<SavedArticleRecord>>() {}.type)
        }.getOrNull().orEmpty().filter { it.id.isNotBlank() && it.url.isNotBlank() }
    }

    private suspend fun <T> load(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        }

    private fun Cached<*>.isFresh(ttlMillis: Long) = now() - atMillis < ttlMillis

    private fun now() = System.currentTimeMillis()

    private fun NewsArticleDto.toArticle(): NewsArticle? {
        val title = title?.trim().orEmpty()
        val link = url?.trim().orEmpty()
        if (title.isEmpty() || !link.isWebLink()) return null
        return NewsArticle(
            id = id?.takeIf { it.isNotBlank() } ?: link,
            title = title,
            source = source?.trim().orEmpty(),
            url = link,
            imageUrl = imageUrl?.trim()?.takeIf { it.isWebLink() },
            topic = NewsTopic.fromKey(topic),
            publishedAt = publishedAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
            summary = summary?.trim()?.takeIf { it.isNotEmpty() },
        )
    }

    private fun ScoreMatchDto.toMatch(): ScoreMatch? {
        val teams = teams.orEmpty().mapNotNull { team ->
            val name = team.name?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            TeamScore(name, team.shortName?.takeIf { it.isNotBlank() } ?: name.take(3).uppercase(), team.score, team.detail)
        }
        if (teams.size < 2) return null
        val matchState = when (state) {
            "live" -> MatchState.LIVE
            "result" -> MatchState.RESULT
            "upcoming" -> MatchState.UPCOMING
            else -> return null
        }
        return ScoreMatch(
            id = id.orEmpty(),
            sport = sport.orEmpty(),
            title = title.orEmpty(),
            status = status.orEmpty(),
            state = matchState,
            startsAt = startsAt?.let { runCatching { Instant.parse(it) }.getOrNull() },
            followed = followed == true,
            teams = teams,
        )
    }

    private fun NewsArticle.toRecord() = SavedArticleRecord(
        id = id,
        title = title,
        source = source,
        url = url,
        imageUrl = imageUrl,
        topic = topic?.key,
        publishedAtMillis = publishedAt?.toEpochMilli(),
        summary = summary,
    )

    private fun SavedArticleRecord.toArticle() = NewsArticle(
        id = id,
        title = title,
        source = source,
        url = url,
        imageUrl = imageUrl,
        topic = NewsTopic.fromKey(topic),
        publishedAt = publishedAtMillis?.let(Instant::ofEpochMilli),
        summary = summary,
    )

    private fun String.isWebLink() = startsWith("https://") || startsWith("http://")

    private companion object {
        const val BRIEF_TTL_MILLIS = 15 * 60 * 1000L
        const val NEWS_TTL_MILLIS = 10 * 60 * 1000L
        const val SCORES_TTL_MILLIS = 60 * 1000L
        const val MAX_SAVED = 200
    }
}
