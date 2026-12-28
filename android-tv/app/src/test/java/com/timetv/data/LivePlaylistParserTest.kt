package com.timetv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePlaylistParserTest {
    @Test
    fun parsesTxtGroupsAndChannels() {
        val channels = LivePlaylistParser.parse(
            """
            央视频道,#genre#
            CCTV-1,http://live.example/cctv1.m3u8
            卫视,#genre#
            湖南卫视,http://live.example/hunan.m3u8
            """.trimIndent()
        )

        assertEquals(2, channels.size)
        assertEquals("央视频道", channels[0].group)
        assertEquals("CCTV-1", channels[0].name)
        assertEquals("湖南卫视", channels[1].name)
    }

    @Test
    fun parsesM3uWithGroupTitleAndLogo() {
        val channels = LivePlaylistParser.parse(
            """
            #EXTM3U
            #EXTINF:-1 tvg-logo="https://img.example/logo.png" group-title="央视",CCTV-1
            http://live.example/cctv1.m3u8
            #EXTINF:-1,备用频道
            https://live.example/backup.m3u8
            """.trimIndent(),
            fallbackGroup = "默认"
        )

        assertEquals(2, channels.size)
        assertEquals("央视", channels[0].group)
        assertEquals("CCTV-1", channels[0].name)
        assertEquals("https://img.example/logo.png", channels[0].logo)
        assertEquals("默认", channels[1].group)
        assertEquals("备用频道", channels[1].name)
    }

    @Test
    fun ignoresNonPlayableLines() {
        val channels = LivePlaylistParser.parse(
            "坏行,not-a-url\nCCTV,rtmp://live.example/live/stream\n"
        )

        assertEquals(1, channels.size)
        assertTrue(channels[0].url.startsWith("rtmp://"))
    }
}
