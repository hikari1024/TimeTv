package com.timetv.data

import java.net.URL

/**
 * 纯 URL 工具，不依赖 Android，方便 JVM 单测。
 *
 * 订阅里的脚本地址可以写 `./demo.js`、`../js/demo.py`，旧站源甚至会把图片写成
 * `/upload/a.jpg`、`//img.example.com/a.jpg` 或 `upload/a.jpg`。这些地址交给
 * Coil 前必须补全，否则会被 TMDB 图片拼接逻辑误当成 TMDB path。
 */
object UrlUtils {
    private fun hasHttpScheme(value: String): Boolean =
        value.startsWith("http://", true) || value.startsWith("https://", true)

    private fun schemeOf(base: String): String = when {
        base.startsWith("https://", true) -> "https"
        else -> "http"
    }

    fun origin(base: String?): String? {
        if (base.isNullOrBlank()) return null
        val normalized = if (hasHttpScheme(base)) base else "http://${base.trim()}"
        return runCatching {
            val url = URL(normalized)
            val port = if (url.port > 0) ":${url.port}" else ""
            "${url.protocol}://${url.host}$port"
        }.getOrNull()
    }

    /** 解析订阅中相对于配置文件位置的 URL（例如 ./demo.js、../spider.jar） */
    fun resolve(base: String?, relative: String): String {
        val ref = relative.trim()
        if (ref.isBlank()) return ref
        if (hasHttpScheme(ref) || ref.startsWith("data:", true)) return ref
        if (ref.startsWith("//")) return "${schemeOf(base.orEmpty())}:$ref"
        if (base.isNullOrBlank()) return ref
        val normalizedBase = if (hasHttpScheme(base)) base else "http://$base"
        return runCatching { URL(URL(normalizedBase), ref).toString() }.getOrDefault(ref)
    }

    /** spider/jar 字段格式为 `URL;md5;32位md5`，只解析第一段的 URL，校验段原样保留 */
    fun resolveSpec(spec: String, base: String?): String {
        val parts = spec.split(";")
        if (parts.isEmpty() || parts[0].isBlank()) return ""
        return parts.mapIndexed { index, part ->
            if (index == 0) resolve(base, part) else part
        }.joinToString(";")
    }

    fun pathOf(url: String): String = url.substringBefore('#').substringBefore('?')

    fun isScriptApi(api: String): Boolean {
        val path = pathOf(api).lowercase()
        return path.endsWith(".js") || path.endsWith(".py")
    }

    fun isJarApi(api: String): Boolean = pathOf(api).lowercase().endsWith(".jar")

    /** 站源图片：相对路径优先按站点根目录补全，避免被误解析到 api.php 的同级目录 */
    fun imageUrl(base: String?, raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isBlank()) return null
        if (hasHttpScheme(value) || value.startsWith("data:", true)) return value
        if (value.startsWith("//")) return "${schemeOf(base.orEmpty())}:$value"
        val root = origin(base)
        return when {
            value.startsWith("/") && root != null -> root + value
            value.startsWith("./") || value.startsWith("../") -> resolve(base, value)
            root != null -> "$root/${value.removePrefix("/")}"
            else -> value
        }
    }
}
