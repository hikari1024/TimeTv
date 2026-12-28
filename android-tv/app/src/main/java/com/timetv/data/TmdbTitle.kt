package com.timetv.data

/**
 * 站源片名经常带「第二季」「剧版」「2」「更新至xx集」等后缀，而 TMDB 往往只收录
 * 基础片名。这里只做可预测的片名归一化，不猜发行年份，避免把同名影片套到错的内容上。
 */
object TmdbTitle {
    private val seasonSuffix = Regex(
        """[\s　]*(?:第[0-9一二三四五六七八九十百千零〇两]+季|(?:Season|SEASON)\s*\d+)$"""
    )
    private val editionSuffix = Regex(
        """[\s　]*(?:电视剧版|剧版|连续剧|动画版|动漫版|电影版|完整版|未删减版|国语版|粤语版|中字版)$"""
    )
    private val statusSuffix = Regex(
        """[\s　]*(?:更新至[^ \s　]+|全[0-9一二三四五六七八九十百千零〇两]+集|完结)$"""
    )
    private val yearSuffix = Regex("""[\s　]*[（(](?:19|20)\d{2}[）)]$""")
    private val trailingNumber = Regex("""[\s　]*[0-9]{1,2}$""")

    /**
     * 显式片名后缀通常比站源给出的 mediaType 可靠：spider 列表往往不带分类信息，
     * 容易被统一当成电影。没有显式后缀时返回 null，由调用方按原 mediaType 匹配。
     */
    fun preferredType(title: String): String? {
        val t = title.trim()
        return when {
            seasonSuffix.containsMatchIn(t) -> "tv"
            t.contains("更新至") || Regex("全[0-9一二三四五六七八九十百千零〇两]+集$").containsMatchIn(t) -> "tv"
            t.endsWith("剧版") || t.endsWith("电视剧版") || t.endsWith("连续剧") -> "tv"
            t.endsWith("电影版") -> "movie"
            else -> null
        }
    }

    /** 先去后缀，再去「剧版」等标签，最后尝试末尾季数数字；始终以原片名开头。 */
    fun searchVariants(title: String): List<String> {
        val raw = title.trim()
        if (raw.isBlank()) return emptyList()
        val out = linkedSetOf(raw)

        var base = raw
        repeat(3) {
            val next = yearSuffix.replace(statusSuffix.replace(seasonSuffix.replace(base, ""), ""), "").trim()
            if (next.isBlank() || next == base) return@repeat
            base = next
            out.add(base)
        }

        var edition = editionSuffix.replace(base, "")
        edition = edition.trim()
        if (edition.isNotBlank()) out.add(edition)

        // 「大主宰2」这类把季数直接贴片名末尾的写法，只在最后尝试去掉季数。
        val numbered = trailingNumber.replace(edition.ifBlank { base }, "").trim()
        if (numbered.length >= 2 && numbered != edition && numbered != base) out.add(numbered)
        return out.toList()
    }

    fun normalize(value: String): String = value.lowercase()
        .replace(Regex("""[\s　·:：\-—_/()（）【】\[\]!！?？]+"""), "")
}
