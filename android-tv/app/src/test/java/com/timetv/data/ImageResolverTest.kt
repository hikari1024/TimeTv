package com.timetv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageResolverTest {
    private fun item(
        poster: String? = "https://source.example/poster.jpg",
        backdrop: String? = null,
        tmdbPoster: String? = "/tmdb-poster.jpg",
        tmdbBackdrop: String? = "/tmdb-backdrop.jpg"
    ) = MediaItem(
        id = 1,
        mediaType = "movie",
        title = "测试影片",
        posterPath = poster,
        backdropPath = backdrop,
        tmdbPosterPath = tmdbPoster,
        tmdbBackdropPath = tmdbBackdrop
    )

    @Test
    fun withoutTmdbKeyOnlySourceImagesAreUsed() {
        val poster = ImageResolver.poster(item(), tmdbEnabled = false)
        val backdrop = ImageResolver.backdrop(item(), tmdbEnabled = false)

        assertEquals("https://source.example/poster.jpg", poster.primary)
        assertNull(poster.fallback)
        // 站源没有横图时，详情背景回退到站源竖图
        assertEquals("https://source.example/poster.jpg", backdrop.primary)
        assertNull(backdrop.fallback)
    }

    @Test
    fun tmdbBecomesPrimaryOnDetailButSourceRemainsFallback() {
        val poster = ImageResolver.poster(item(), tmdbEnabled = true)
        val backdrop = ImageResolver.backdrop(item(), tmdbEnabled = true)

        assertEquals("/tmdb-poster.jpg", poster.primary)
        assertEquals("https://source.example/poster.jpg", poster.fallback)
        assertEquals("/tmdb-backdrop.jpg", backdrop.primary)
        assertEquals("https://source.example/poster.jpg", backdrop.fallback)
    }

    @Test
    fun homeRowsPreferSourcePosterAndFallBackToTmdb() {
        val poster = ImageResolver.poster(item(), tmdbEnabled = true, preferSource = true)

        assertEquals("https://source.example/poster.jpg", poster.primary)
        assertEquals("/tmdb-poster.jpg", poster.fallback)
    }

    @Test
    fun homeRowsUseTmdbWhenSourcePosterIsMissing() {
        val poster = ImageResolver.poster(item(poster = null), tmdbEnabled = true, preferSource = true)

        assertEquals("/tmdb-poster.jpg", poster.primary)
        assertNull(poster.fallback)
    }

    @Test
    fun sourceBackdropIsPreferredAsFallbackOverPoster() {
        val source = "https://source.example/backdrop.jpg"
        val backdrop = ImageResolver.backdrop(item(backdrop = source), tmdbEnabled = true)

        assertEquals("/tmdb-backdrop.jpg", backdrop.primary)
        assertEquals(source, backdrop.fallback)
    }
}
