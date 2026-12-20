package com.momentum.app.feature.news

import com.momentum.app.domain.model.NewsArticle
import com.momentum.app.domain.model.NewsTopic
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class NewsLayoutTest {
    private fun article(id: String, image: Boolean) = NewsArticle(
        id = id,
        title = "Story $id",
        source = "Source",
        url = "https://example.com/$id",
        imageUrl = if (image) "https://example.com/$id.jpg" else null,
        topic = NewsTopic.TECH,
        publishedAt = null,
    )

    @Test
    fun topStoryIsTheFirstWithAPictureAndTheGridTakesPairsOfPictures() {
        val articles = listOf(article("a", false), article("b", true), article("c", true), article("d", false), article("e", true))

        val layout = NewsLayout.of(articles)

        assertEquals("b", layout.top.id)
        assertEquals(listOf("c", "e"), layout.grid.map { it.id })
        assertEquals(listOf("a", "d"), layout.rest.map { it.id })
    }

    @Test
    fun anOddPictureGoesToTheListSoTheGridHasNoGap() {
        val layout = NewsLayout.of(listOf(article("a", true), article("b", true), article("c", false)))

        assertEquals(emptyList<String>(), layout.grid.map { it.id })
        assertEquals(listOf("b", "c"), layout.rest.map { it.id })
    }

    @Test
    fun timeAgoReadsNaturally() {
        val now = Instant.parse("2026-12-20T12:00:00Z")
        assertEquals("Just now", timeAgo(now.minusSeconds(20), now))
        assertEquals("5m ago", timeAgo(now.minusSeconds(300), now))
        assertEquals("2h ago", timeAgo(now.minusSeconds(2 * 3600 + 60), now))
        assertEquals("1d ago", timeAgo(now.minusSeconds(26 * 3600), now))
    }

    @Test
    fun metaLineLeavesOutUnknownParts() {
        assertEquals("Source", article("a", false).metaLine())
    }
}
