package com.timetv.data

/** TVBox lives 最常见的 M3U 与 TXT（分组,#genre#）格式解析，纯 Kotlin 可单测 */
object LivePlaylistParser {
    fun parse(text: String, fallbackGroup: String = "", fallbackLogo: String = ""): List<LiveChannel> {
        val content = text.trim().removePrefix("\uFEFF")
        if (content.isBlank()) return emptyList()
        return if (content.contains("#EXTINF", true) || content.startsWith("#EXTM3U", true)) {
            parseM3u(content, fallbackGroup, fallbackLogo)
        } else {
            parseTxt(content, fallbackGroup, fallbackLogo)
        }
    }

    private fun parseM3u(text: String, fallbackGroup: String, fallbackLogo: String): List<LiveChannel> {
        val out = mutableListOf<LiveChannel>()
        var group = fallbackGroup
        var name = ""
        var logo = fallbackLogo
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            when {
                line.startsWith("#EXTINF", true) -> {
                    group = Regex("""group-title="([^"]*)"""", RegexOption.IGNORE_CASE)
                        .find(line)?.groupValues?.getOrNull(1).orEmpty().ifBlank { fallbackGroup }
                    logo = Regex("""tvg-logo="([^"]*)"""", RegexOption.IGNORE_CASE)
                        .find(line)?.groupValues?.getOrNull(1).orEmpty().ifBlank { fallbackLogo }
                    name = line.substringAfterLast(',', "").trim()
                }
                line.startsWith("#EXTGRP:", true) -> {
                    group = line.substringAfter(':').trim().ifBlank { group }
                }
                line.isNotEmpty() && !line.startsWith("#") && isPlayableUrl(line) -> {
                    out.add(
                        LiveChannel(
                            name = name.ifBlank { "直播 ${out.size + 1}" },
                            url = line,
                            group = group.ifBlank { fallbackGroup.ifBlank { "默认分组" } },
                            logo = logo
                        )
                    )
                    name = ""
                    logo = fallbackLogo
                }
            }
        }
        return out
    }

    private fun parseTxt(text: String, fallbackGroup: String, fallbackLogo: String): List<LiveChannel> {
        val out = mutableListOf<LiveChannel>()
        var group = fallbackGroup.ifBlank { "默认分组" }
        text.lineSequence().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEach
            if (line.endsWith("#genre#", true)) {
                group = line.substringBefore(',').trim().ifBlank { group }
                return@forEach
            }
            val comma = line.indexOf(',')
            if (comma <= 0) return@forEach
            val name = line.substring(0, comma).trim()
            val url = line.substring(comma + 1).trim()
            if (name.isNotEmpty() && isPlayableUrl(url)) {
                out.add(LiveChannel(name, url, group, fallbackLogo))
            }
        }
        return out
    }

    private fun isPlayableUrl(url: String): Boolean =
        url.startsWith("http://", true) || url.startsWith("https://", true) ||
            url.startsWith("rtmp://", true) || url.startsWith("rtsp://", true)
}
