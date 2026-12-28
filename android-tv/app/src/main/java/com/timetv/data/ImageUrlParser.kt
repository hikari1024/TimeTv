package com.timetv.data

data class ParsedImageUrl(
    val url: String,
    val headers: Map<String, String> = emptyMap()
)

/**
 * TVBox 源常用 `https://img.example/a.jpg@Referer=https://site/@User-Agent=...`
 * 的形式给图片附带请求头。Coil 不会理解这种后缀，直接请求会得到占位图；
 * 这里拆出真实 URL 和请求头，供 ImageLoader 拦截器使用。
 */
object ImageUrlParser {
    private val headerStart = Regex(
        """(?i)@(Referer|User-Agent|Cookie|Origin|Accept|Accept-Language|Authorization|Range|Host)="""
    )

    private val canonicalNames = mapOf(
        "referer" to "Referer",
        "user-agent" to "User-Agent",
        "cookie" to "Cookie",
        "origin" to "Origin",
        "accept" to "Accept",
        "accept-language" to "Accept-Language",
        "authorization" to "Authorization",
        "range" to "Range",
        "host" to "Host"
    )

    fun parse(raw: String): ParsedImageUrl {
        val value = raw.trim()
        if (!value.startsWith("http://", true) && !value.startsWith("https://", true)) {
            return ParsedImageUrl(value)
        }
        val matches = headerStart.findAll(value).toList()
        if (matches.isEmpty()) return ParsedImageUrl(value)
        val url = value.substring(0, matches.first().range.first)
        if (url.isBlank()) return ParsedImageUrl(value)
        val headers = LinkedHashMap<String, String>()
        matches.forEachIndexed { index, match ->
            val rawName = match.groupValues[1].lowercase()
            val headerValue = value.substring(
                match.range.last + 1,
                matches.getOrNull(index + 1)?.range?.first ?: value.length
            ).trim()
            if (headerValue.isNotEmpty()) {
                headers[canonicalNames[rawName] ?: match.groupValues[1]] = headerValue
            }
        }
        return ParsedImageUrl(url, headers)
    }
}
