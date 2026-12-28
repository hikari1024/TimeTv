package com.timetv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageUrlParserTest {
    @Test
    fun parsesDoubanRefererAndUserAgentSuffix() {
        val parsed = ImageUrlParser.parse(
            "https://img9.doubanio.com/view/photo/s_ratio_poster/public/p2938352566.jpg" +
                "@Referer=https://movie.douban.com/@User-Agent=Mozilla/5.0 (Linux; Android 14)"
        )

        assertEquals(
            "https://img9.doubanio.com/view/photo/s_ratio_poster/public/p2938352566.jpg",
            parsed.url
        )
        assertEquals("https://movie.douban.com/", parsed.headers["Referer"])
        assertEquals("Mozilla/5.0 (Linux; Android 14)", parsed.headers["User-Agent"])
    }

    @Test
    fun leavesNormalImageUrlUntouched() {
        val raw = "https://image.tmdb.org/t/p/w500/abc.jpg?x=1"
        val parsed = ImageUrlParser.parse(raw)

        assertEquals(raw, parsed.url)
        assertTrue(parsed.headers.isEmpty())
    }

    @Test
    fun doesNotTreatAtSignInFileNameAsHeader() {
        val raw = "https://cdn.example/images/icon@2x.png"
        val parsed = ImageUrlParser.parse(raw)

        assertEquals(raw, parsed.url)
        assertTrue(parsed.headers.isEmpty())
    }

    @Test
    fun parsesSingleHeader() {
        val parsed = ImageUrlParser.parse("https://img.example/a.jpg@Referer=https://site.example/")

        assertEquals("https://img.example/a.jpg", parsed.url)
        assertEquals("https://site.example/", parsed.headers["Referer"])
    }
}
