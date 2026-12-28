package com.timetv.data

/**
 * 空壳影视客户端的「源」模型。
 *
 * TimeTv 本身不提供任何影片内容，所有分类、列表、详情与播放地址都来自用户在
 * 「设置 → 内容源」中配置的订阅地址。兼容 TVBox / 猫影视 / py 源生态的配置格式：
 * 订阅地址返回 TVBox 配置 JSON（或 base64 后的 JSON），其中 sites[] 描述每个站点。
 */
data class Subscription(
    val url: String,
    val name: String = "",
    val addedAt: Long = 0L
)

/** 订阅配置中的一个站点（TVBox 术语：site / 源） */
data class SourceSite(
    val key: String,
    val name: String,
    val api: String = "",
    val type: Int = 0,
    val ext: String = "",
    val subscription: String = ""
) {
    /** type=3 是 spider（jar/js/py），需要脚本运行时，当前纯 Kotlin 版本无法执行 */
    val supported: Boolean get() = type != 3 && api.startsWith("http", true)

    val kindLabel: String
        get() = when (type) {
            0 -> "TVBox / CMS JSON"
            1 -> "CMS XML"
            3 -> when {
                ext.contains(".py", true) -> "py 源（需脚本运行时）"
                ext.contains(".js", true) || ext.contains(".jar", true) -> "猫源 / JS 蜘蛛（需脚本运行时）"
                else -> "spider（需脚本运行时）"
            }
            else -> "类型 $type"
        }
}

data class SourceCategory(val id: String, val name: String)

data class VodList(
    val categories: List<SourceCategory> = emptyList(),
    val items: List<MediaItem> = emptyList(),
    val pageCount: Int = 1,
    val total: Int = 0
)

/** 播放线路：一个线路下有多集 */
data class PlayGroup(val name: String, val episodes: List<PlayEpisode>)

data class PlayEpisode(val name: String, val url: String)

data class VodDetail(
    val item: MediaItem,
    val content: String = "",
    val groups: List<PlayGroup> = emptyList(),
    val categories: List<SourceCategory> = emptyList()
)
