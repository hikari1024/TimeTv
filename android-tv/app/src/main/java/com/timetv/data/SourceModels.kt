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

enum class ScriptKind { NONE, DEX, JAVASCRIPT, PYTHON }

/** 订阅根 lives[] 中的直播列表来源 */
data class LiveSource(
    val subscription: String,
    val name: String,
    val url: String,
    val group: String = "",
    val ua: String = "",
    val logo: String = ""
)

data class SubscriptionContent(
    val sites: List<SourceSite> = emptyList(),
    val lives: List<LiveSource> = emptyList()
)

/** 订阅配置中的一个站点（TVBox 术语：site / 源） */
data class SourceSite(
    val key: String,
    val name: String,
    val api: String = "",
    val type: Int = 0,
    val ext: String = "",
    val subscription: String = "",
    /** 订阅根的 spider 字段：dex spider 包地址（可带 ;md5;校验值） */
    val spider: String = "",
    /** 站点级 jar 字段；优先于订阅根 spider */
    val jar: String = "",
    /** 由 api 的 ./demo.js / ./demo.py 解析出的绝对脚本地址 */
    val scriptUrl: String = ""
) {
    private val directScript: String
        get() = scriptUrl.ifBlank {
            if (UrlUtils.isScriptApi(api)) UrlUtils.resolve(subscription, api) else ""
        }

    val effectiveDexSpec: String
        get() = jar.ifBlank { spider }.ifBlank {
            if (UrlUtils.isJarApi(api)) UrlUtils.resolve(subscription, api) else ""
        }

    val scriptKind: ScriptKind
        get() = when {
            UrlUtils.pathOf(directScript).lowercase().endsWith(".js") -> ScriptKind.JAVASCRIPT
            UrlUtils.pathOf(directScript).lowercase().endsWith(".py") -> ScriptKind.PYTHON
            effectiveDexSpec.isNotBlank() -> ScriptKind.DEX
            else -> ScriptKind.NONE
        }

    val resolvedScriptUrl: String
        get() = directScript

    /** 所有运行时已内置，只要配置里能找到脚本入口就无需用户额外下载模块 */
    val supported: Boolean
        get() = if (type == 3) scriptKind != ScriptKind.NONE else api.startsWith("http", true)

    val isSpider: Boolean get() = type == 3

    val usesScript: Boolean get() = scriptKind != ScriptKind.NONE

    val kindLabel: String
        get() = when (type) {
            0 -> "TVBox / CMS JSON"
            1 -> "CMS XML"
            3 -> when (scriptKind) {
                ScriptKind.PYTHON -> "Python 源"
                ScriptKind.JAVASCRIPT -> "JavaScript 源"
                ScriptKind.DEX -> "猫源 / JAR 蜘蛛"
                ScriptKind.NONE -> "脚本未找到入口"
            }
            else -> "类型 $type"
        }
}

data class LiveChannel(
    val name: String,
    val url: String,
    val group: String,
    val logo: String = ""
)

data class LiveGroup(
    val name: String,
    val channels: List<LiveChannel>
)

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
