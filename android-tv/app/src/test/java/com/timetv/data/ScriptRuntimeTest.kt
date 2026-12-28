package com.timetv.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ScriptRuntimeTest {
    @Test
    fun readsCatVodPlayerHeadersAndArrayUrl() {
        val json = """
            {
              "parse": 0,
              "url": ["标清", "https://cdn.example.com/show/index.m3u8"],
              "header": {
                "Referer": "https://example.com/",
                "User-Agent": "okhttp/3.12.1"
              }
            }
        """.trimIndent()

        val source = ScriptRuntime.playbackSource(json)

        assertEquals("https://cdn.example.com/show/index.m3u8", source.url)
        assertEquals("https://example.com/", source.headers["Referer"])
        assertEquals("okhttp/3.12.1", source.headers["User-Agent"])
    }

    @Test
    fun readsSerializedHeadersAndDropsInvalidLines() {
        val json = """
            {
              "url": "http://127.0.0.1:9978/proxy?url=abc",
              "headers": "{\"Referer\":\"https://example.com/\",\"Cookie\":\"a=1\\nb=2\"}"
            }
        """.trimIndent()

        val source = ScriptRuntime.playbackSource(json)

        assertEquals("http://127.0.0.1:9978/proxy?url=abc", source.url)
        assertEquals("https://example.com/", source.headers["Referer"])
        assertEquals("a=1b=2", source.headers["Cookie"])
    }

    @Test
    fun plainUrlHasNoHeaders() {
        val source = ScriptRuntime.playbackSource("https://cdn.example.com/a.mp4")

        assertEquals("https://cdn.example.com/a.mp4", source.url)
        assertEquals(emptyMap<String, String>(), source.headers)
    }
}
