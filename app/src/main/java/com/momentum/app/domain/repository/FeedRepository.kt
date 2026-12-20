package com.momentum.app.domain.repository

import com.momentum.app.domain.model.MatchDetail
import com.momentum.app.domain.model.NewsArticle
import com.momentum.app.domain.model.NewsTopic
import com.momentum.app.domain.model.ScoreBoard
import com.momentum.app.domain.model.WeatherBrief
import kotlinx.coroutines.flow.Flow

/**
 * Weather, headlines and live scores from the Momentum backend, which talks to the providers.
 * Every call returns a [Result]: Home hides a section whose data cannot be loaded.
 */
interface FeedRepository {
    suspend fun brief(latitude: Double, longitude: Double, forceRefresh: Boolean = false): Result<WeatherBrief>
    suspend fun news(topic: NewsTopic, forceRefresh: Boolean = false): Result<List<NewsArticle>>
    suspend fun scores(forceRefresh: Boolean = false): Result<ScoreBoard>
    suspend fun match(id: String): Result<MatchDetail>

    /** A story the app has shown or saved, by id; null if it is no longer known. */
    suspend fun article(id: String): NewsArticle?

    /** Stories saved for later, newest saved first. Kept on the phone only. */
    fun observeSaved(): Flow<List<NewsArticle>>
    suspend fun setSaved(article: NewsArticle, saved: Boolean)
}
