package com.timetv.data

import android.os.Handler
import android.os.Looper
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.IDN
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * 内容源仓库：只负责按用户配置的订阅地址取数据，不内置任何站点、影片或播放地址。
 *
 * 已支持：
 *  - TVBox 配置订阅（JSON 或 base64(JSON)），解析 sites[]，识别 type 0/1/3
 *  - CMS JSON 接口 (type=0，最常见的 TVBox 源)：分类 / 列表 / 搜索 / 详情 / 播放地址
 *  - CMS XML 接口 (type=1)：同上，基础字段
 *  - 直接填写单站点 API 地址
 *  - 猫源 JAR / Dex、QuickJS 与 Python 源：对应运行时随 APK 内置，无需手动开启或下载模块
 */
object SourceRepository {
    private const val SEP_GROUP = "\$\$\$"
    // loadHome / loadCategoryRows 会在任务内部再并发拉取分类页，线程池需预留足够工作线程，
    // 避免多个页面同时加载时外层任务占满线程、等待内层任务而死锁。
    private val executor = Executors.newFixedThreadPool(12)
    private val main = Handler(Looper.getMainLooper())

    private fun <T> async(callable: Callable<T>, onSuccess: (T) -> Unit, onError: (Exception) -> Unit) {
        executor.submit {
            try {
                val result = callable.call()
                main.post { onSuccess(result) }
            } catch (e: Exception) {
                main.post { onError(e) }
            } catch (e: LinkageError) {
                // 第三方 JAR 可能依赖宿主尚未提供的类 / 原生符号；单个坏源不能带崩整个应用。
                main.post {
                    onError(IllegalStateException("该源缺少运行所需的宿主依赖：${e.message ?: e.javaClass.simpleName}", e))
                }
            }
        }
    }

    /** 部分 TVBox 订阅按 UA 分流，使用生态通用的 okhttp UA 才会返回配置而非介绍页 */
    private const val TVBOX_UA = "okhttp/3.12.1"

    /**
     * 将用户输入规范化为可解析 URL：
     * 中文 / IDN 域名（如 www.嗷呜.cc）在部分电视 DNS 上无法解析，需转 punycode。
     */
    private fun normalizeUrl(raw: String): String {
        var s = raw.trim()
        if (!s.contains("://")) s = "http://$s"
        val u = URL(s)
        val host = u.host
        val asciiHost = try {
            if (host.all { it.code < 128 }) host
            else IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES)
        } catch (_: Exception) {
            host
        }
        val portPart = if (u.port != -1) ":${u.port}" else ""
        val pathPart = u.path.ifBlank { "/" }
        val queryPart = u.query?.let { "?$it" }.orEmpty()
        return "${u.protocol}://$asciiHost$portPart$pathPart$queryPart"
    }

    /**
     * Android 的 HttpURLConnection 不会自动跟随 http -> https 跨协议重定向，
     * 而嗷呜系订阅正是 302 跳到 https 的加密 PNG，因此这里手动跟随重定向。
     */
    private fun httpRequest(url: String, method: String, payload: String? = null): String {
        var current = normalizeUrl(url)
        for (hop in 0..4) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 25000
                requestMethod = method
                instanceFollowRedirects = false
                setRequestProperty("Accept", "*/*")
                setRequestProperty("User-Agent", TVBOX_UA)
                if (payload != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=utf-8")
                }
            }
            try {
                if (payload != null) conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val location = conn.getHeaderField("Location")
                if (code in 300..399 && !location.isNullOrBlank()) {
                    current = URL(URL(current), location).toString()
                    continue
                }
                val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
                val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
                if (code !in 200..299) throw IllegalStateException("HTTP_$code")
                return body
            } finally {
                conn.disconnect()
            }
        }
        throw IllegalStateException("重定向次数过多")
    }

    private fun httpGet(url: String): String = httpRequest(url, "GET")

    private fun httpPostJson(url: String, payload: String): String = httpRequest(url, "POST", payload)

    private fun apiUrl(api: String, params: Map<String, String>): String {
        val sep = if (api.contains("?")) "&" else "?"
        return api + sep + params.entries.joinToString("&") {
            "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}"
        }
    }

    private fun stripHtml(raw: String): String = raw
        .replace(Regex("<[^>]*>"), "")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .trim()

    private fun stableId(siteKey: String, vodId: String): Int {
        val digits = vodId.filter { it.isDigit() }.take(9)
        val n = digits.toLongOrNull()
        return if (n != null && n > 0 && n < Int.MAX_VALUE) n.toInt()
        else (siteKey + vodId).hashCode() and 0x7fffffff
    }

    private fun guessType(typeName: String): String = when {
        typeName.contains("剧") || typeName.contains("动漫") || typeName.contains("综艺") -> "tv"
        else -> "movie"
    }

    // ---------- 订阅配置 ----------

    fun fetchSubscription(
        url: String,
        onSuccess: (SubscriptionContent) -> Unit,
        onError: (Exception) -> Unit
    ) {
        async({
            val normalized = normalizeUrl(url)
            val body = try {
                httpGet(normalized)
            } catch (e: Exception) {
                null
            }
            if (body != null) {
                try {
                    return@async parseSubscription(url, body)
                } catch (_: Exception) {
                    // 不是明文配置：继续尝试加密订阅解密
                }
            }
            // 部分订阅（嗷呜系）把配置藏在 PNG 中，需调用订阅站点自身的解密接口还原 JSON
            try {
                decodeEncryptedSubscription(url, normalized)
            } catch (decodeError: Exception) {
                throw IllegalStateException(
                    "订阅无法解析或连接失败；加密配置解密失败：${decodeError.message}",
                    decodeError
                )
            }
        }, onSuccess, onError)
    }

    /** 调用订阅同源的 /api/decode.php 还原图载加密配置 */
    private fun decodeEncryptedSubscription(rawUrl: String, normalized: String): SubscriptionContent {
        val u = URL(normalized)
        val portPart = if (u.port != -1) ":${u.port}" else ""
        val endpoint = "${u.protocol}://${u.host}$portPart/api/decode.php"
        val request = JSONObject().put("url", normalized).toString()
        val response = httpPostJson(endpoint, request)
        val root = try {
            JSONObject(response)
        } catch (e: Exception) {
            throw IllegalStateException("解密接口未返回 JSON", e)
        }
        if (!root.optBoolean("ok", false)) {
            throw IllegalStateException(root.optString("message", "接口拒绝解密"))
        }
        val data = root.opt("data") ?: throw IllegalStateException("解密结果为空")
        val plain = if (data is String) data else data.toString()
        return parseSubscription(rawUrl, plain)
    }

    private fun parseSubscription(url: String, body: String): SubscriptionContent {
        val baseUrl = normalizeUrl(url)
        var text = body.trim()
        if (!text.startsWith("{") && !text.startsWith("[")) {
            val decoded = try {
                String(Base64.decode(text.replace(Regex("\\s"), ""), Base64.DEFAULT), Charsets.UTF_8).trim()
            } catch (_: Exception) {
                ""
            }
            text = if (decoded.startsWith("{") || decoded.startsWith("[")) decoded else {
                // 不是配置 JSON：允许用户直接填一个单站点 API 地址
                if (url.startsWith("http", true) &&
                    (url.contains("provide/vod", true) || url.contains("api.php", true) || url.contains("ac="))
                ) {
                    return SubscriptionContent(
                        sites = listOf(
                            SourceSite(
                                key = "${url.hashCode() and 0x7fffffff}:single",
                                name = "自定义站点",
                                api = url,
                                type = 0,
                                subscription = url
                            )
                        )
                    )
                }
                throw IllegalStateException("订阅地址返回的不是有效配置（非 JSON / 非 base64 / 非 API 地址）")
            }
        }

        val root = if (text.startsWith("[")) {
            JSONObject().put("sites", JSONArray(text))
        } else {
            JSONObject(text)
        }
        val arr = root.optJSONArray("sites") ?: JSONArray()
        // 订阅级 spider 包：type=3 站点的全部逻辑都在这个 dex 包里
        val rawSpiderSpec = root.optString("spider", "").ifBlank {
            root.opt("spider")?.toString().orEmpty().let { if (it == "null") "" else it }
        }
        val spiderSpec = UrlUtils.resolveSpec(rawSpiderSpec, baseUrl)
        val tag = (url.hashCode() and 0x7fffffff).toString()
        val out = mutableListOf<SourceSite>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name", "").ifBlank { o.optString("title", "站点 ${i + 1}") }
            val rawKey = o.optString("key", "").ifBlank { "$name:$i" }
            val api = o.optString("api", "")
            val scriptUrl = if (UrlUtils.isScriptApi(api)) UrlUtils.resolve(baseUrl, api) else ""
            val jar = UrlUtils.resolveSpec(o.optString("jar", ""), baseUrl)
            val type = o.optString("type", "0").toIntOrNull() ?: 0
            val extRaw = o.opt("ext")
            val ext = when (extRaw) {
                null -> ""
                is String -> extRaw
                else -> extRaw.toString()
            }
            if (api.isBlank() && type != 3) continue
            if (type == 3 && !UrlUtils.isScriptApi(api) && !api.startsWith("csp_", true) &&
                !UrlUtils.isJarApi(api) && jar.isBlank() && spiderSpec.isBlank()
            ) continue
            out.add(
                SourceSite(
                    key = "$tag:$rawKey",
                    name = name,
                    api = api,
                    type = type,
                    ext = ext,
                    subscription = url,
                    spider = spiderSpec,
                    jar = jar,
                    scriptUrl = scriptUrl
                )
            )
        }
        val lives = mutableListOf<LiveSource>()
        root.optJSONArray("lives")?.let { arrLives ->
            for (i in 0 until arrLives.length()) {
                val o = arrLives.optJSONObject(i) ?: continue
                val rawUrl = o.optString("url", "").ifBlank { o.optString("api", "") }
                if (rawUrl.isBlank()) continue
                val liveUrl = UrlUtils.resolve(baseUrl, rawUrl)
                if (!liveUrl.startsWith("http", true)) continue
                val logo = UrlUtils.imageUrl(baseUrl, o.optString("logo", "")).orEmpty()
                lives.add(
                    LiveSource(
                        subscription = url,
                        name = o.optString("name", "").ifBlank { "直播 ${i + 1}" },
                        url = liveUrl,
                        group = o.optString("group", ""),
                        ua = o.optString("ua", ""),
                        logo = logo
                    )
                )
            }
        }
        if (out.isEmpty() && lives.isEmpty()) {
            throw IllegalStateException("配置中没有可用站点或直播列表")
        }
        return SubscriptionContent(out, lives)
    }

    // ---------- 内置脚本运行时 (type=3) ----------

    private fun scriptSession(site: SourceSite): ScriptSession {
        val app = SpiderRuntime.context()
            ?: throw IllegalStateException("应用尚未完成初始化，无法加载脚本源")
        return ScriptRuntime.session(site, app)
    }

    private fun spiderDetail(site: SourceSite, vodId: String): Pair<VodList, String> {
        val raw = scriptSession(site).detailContent(listOf(vodId))
        if (raw.isBlank()) throw IllegalStateException("spider 未返回详情")
        return parseJsonVodList(raw, site) to raw
    }

    private fun spiderVodList(
        site: SourceSite,
        tid: String,
        page: Int,
        keyword: String,
        detailId: String
    ): VodList {
        if (detailId.isNotBlank()) return spiderDetail(site, detailId).first
        val session = scriptSession(site)
        val json = when {
            // 影视仓 / TVBox 的聚合搜索默认传 quick=true；Wex 系源在 quick=false 时
            // 会直接返回空列表。为空时再回退 false，兼容只实现了非快速搜索的旧源。
            keyword.isNotBlank() -> session.searchContent(keyword, true, page.toString()).ifBlank {
                session.searchContent(keyword, false, page.toString())
            }
            tid.isNotBlank() -> session.categoryContent(tid, page.toString(), false, emptyMap())
            else -> session.homeContent(true)
        }
        if (json.isBlank()) throw IllegalStateException("spider 未返回数据")
        return parseJsonVodList(json, site)
    }

    /** catvod 详情 JSON 常带 vod_play_from / vod_play_url，与 CMS 格式一致 */
    private fun extractSpiderPlayGroups(raw: String, out: MutableList<PlayGroup>) {
        val o = JSONObject(raw).optJSONArray("list")?.optJSONObject(0) ?: return
        parsePlayUrls(o.optString("vod_play_from", ""), o.optString("vod_play_url", ""), out)
    }

    /** 将选集里的播放值交给脚本 playerContent 解析成真正可播放的 URL */
    fun resolvePlay(
        site: SourceSite,
        flag: String,
        id: String,
        onSuccess: (PlaybackSource) -> Unit,
        onError: (Exception) -> Unit
    ) {
        async({
            val raw = scriptSession(site).playerContent(flag, id, emptyList())
            val source = ScriptRuntime.playbackSource(raw)
            val url = source.url
            if (url.isBlank()) throw IllegalStateException("脚本未返回可播放地址")
            if (!url.startsWith("http://", true) && !url.startsWith("https://", true) &&
                !url.startsWith("rtmp://", true) && !url.startsWith("rtsp://", true)
            ) {
                throw IllegalStateException("脚本返回的播放地址需要额外解析：${url.take(80)}")
            }
            source
        }, onSuccess, onError)
    }

    // ---------- CMS JSON / XML ----------

    private fun parseJsonVodList(body: String, site: SourceSite): VodList {
        val root = JSONObject(body)
        val categories = mutableListOf<SourceCategory>()
        root.optJSONArray("class")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("type_id", "").ifBlank { o.optString("id", "") }
                val name = o.optString("type_name", "").ifBlank { o.optString("name", "") }
                if (id.isNotBlank() && name.isNotBlank()) categories.add(SourceCategory(id, name))
            }
        }
        val items = mutableListOf<MediaItem>()
        root.optJSONArray("list")?.let { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val vid = o.optString("vod_id", "").ifBlank { o.optString("id", "") }
                val name = o.optString("vod_name", "").ifBlank { o.optString("name", "") }
                if (vid.isBlank() || name.isBlank()) continue
                val base = if (site.api.startsWith("http", true)) site.api else site.subscription
                val poster = UrlUtils.imageUrl(base, o.optString("vod_pic", ""))
                val backdropRaw = o.optString("vod_pic_slide", "")
                    .ifBlank { o.optString("vod_pic_bg", "") }
                val backdrop = UrlUtils.imageUrl(base, backdropRaw)
                items.add(
                    MediaItem(
                        id = stableId(site.key, vid),
                        mediaType = guessType(o.optString("type_name", "")),
                        title = name,
                        overview = stripHtml(o.optString("vod_content", "")),
                        posterPath = poster,
                        backdropPath = backdrop,
                        voteAverage = o.optString("vod_score", "").toDoubleOrNull() ?: 0.0,
                        releaseDate = o.optString("vod_year", ""),
                        siteKey = site.key,
                        vodId = vid,
                        remarks = o.optString("vod_remarks", "")
                    )
                )
            }
        }
        return VodList(categories, items, root.optInt("pagecount", 1), root.optInt("total", items.size))
    }

    /** 极简 CMS XML 解析器：只取 TVBox 使用的 class / list / video / dl 字段 */
    private fun parseXmlVodList(body: String, site: SourceSite): VodList {
        val categories = mutableListOf<SourceCategory>()
        val classBlock = Regex("<class[^>]*>([\\s\\S]*?)</class>").find(body)?.groupValues?.get(1).orEmpty()
        Regex("<ty\\s+id=[\"']([^\"']*)[\"'][^>]*>([\\s\\S]*?)</ty>").findAll(classBlock).forEach { m ->
            val id = m.groupValues[1].trim()
            val name = stripHtml(m.groupValues[2])
            if (id.isNotBlank() && name.isNotBlank()) categories.add(SourceCategory(id, name))
        }
        val items = mutableListOf<MediaItem>()
        val listBlock = Regex("<list[^>]*>([\\s\\S]*?)</list>").find(body)?.groupValues?.get(1)
            ?: body
        fun field(block: String, tag: String): String =
            Regex("<$tag[^>]*>([\\s\\S]*?)</$tag>").find(block)?.groupValues?.get(1)?.let(::stripHtml).orEmpty()

        Regex("<video>([\\s\\S]*?)</video>").findAll(listBlock).forEach { m ->
            val b = m.groupValues[1]
            val vid = field(b, "id").ifBlank { field(b, "last") }
            val name = field(b, "name")
            if (vid.isBlank() || name.isBlank()) return@forEach
            val base = if (site.api.startsWith("http", true)) site.api else site.subscription
            val poster = UrlUtils.imageUrl(base, field(b, "pic"))
            val backdrop = UrlUtils.imageUrl(
                base,
                field(b, "pic_slide").ifBlank { field(b, "pic_bg") }
            )
            items.add(
                MediaItem(
                    id = stableId(site.key, vid),
                    mediaType = guessType(field(b, "type")),
                    title = name,
                    overview = field(b, "des").ifBlank { field(b, "note") },
                    posterPath = poster,
                    backdropPath = backdrop,
                    releaseDate = field(b, "year"),
                    siteKey = site.key,
                    vodId = vid,
                    remarks = field(b, "note")
                )
            )
        }
        val pageCount = Regex("<pagecount[^>]*>([\\s\\S]*?)</pagecount>").find(body)
            ?.groupValues?.get(1)?.trim()?.toIntOrNull() ?: 1
        return VodList(categories, items, pageCount, items.size)
    }

    private fun fetchVodList(
        site: SourceSite,
        tid: String = "",
        page: Int = 1,
        keyword: String = "",
        detailId: String = ""
    ): VodList {
        if (site.type == 3) return spiderVodList(site, tid, page, keyword, detailId)
        val params = LinkedHashMap<String, String>()
        params["ac"] = if (detailId.isNotBlank()) "detail" else "videolist"
        if (detailId.isNotBlank()) params["ids"] = detailId
        if (tid.isNotBlank()) params["t"] = tid
        if (keyword.isNotBlank()) params["wd"] = keyword
        if (detailId.isBlank()) params["pg"] = page.toString()
        val body = httpGet(apiUrl(site.api, params))
        val parsed = if (site.type == 1) parseXmlVodList(body, site) else parseJsonVodList(body, site)
        if (parsed.items.isEmpty() && parsed.categories.isEmpty() &&
            detailId.isBlank() && tid.isBlank() && keyword.isBlank()
        ) {
            // 部分源把分类放在 ?ac=list
            try {
                val alt = httpGet(apiUrl(site.api, mapOf("ac" to "list")))
                val altParsed = if (site.type == 1) parseXmlVodList(alt, site) else parseJsonVodList(alt, site)
                if (altParsed.categories.isNotEmpty() || altParsed.items.isNotEmpty()) return altParsed
            } catch (_: Exception) {
            }
        }
        return parsed
    }

    /** 首页：最新更新 + 前几个分类各取第一页，并发请求 */
    fun loadHome(site: SourceSite, onSuccess: (HomeData) -> Unit, onError: (Exception) -> Unit) {
        async({
            val base = fetchVodList(site)
            val rows = mutableListOf<MediaRow>()
            if (base.items.isNotEmpty()) rows.add(MediaRow("最新更新", base.items))
            val picked = base.categories.take(5)
            val futures = picked.map { cat ->
                executor.submit(Callable { cat.name to fetchVodList(site, cat.id, 1).items })
            }
            futures.forEach { f ->
                try {
                    val (name, items) = f.get()
                    if (items.isNotEmpty()) rows.add(MediaRow(name, items))
                } catch (_: Exception) {
                }
            }
            if (rows.isEmpty()) throw IllegalStateException("该源没有返回任何内容")
            val hero = rows.flatMap { it.items }.filter { it.posterPath != null }
                .distinctBy { it.title }.take(8)
            HomeData(hero, rows)
        }, onSuccess, onError)
    }

    /** 电影 / 剧集页：按分类名称过滤，无匹配时展示全部分类 */
    fun loadCategoryRows(
        site: SourceSite,
        tab: Int,
        onSuccess: (HomeData) -> Unit,
        onError: (Exception) -> Unit
    ) {
        async({
            val base = fetchVodList(site)
            val keywords = if (tab == 1) listOf("电影", "影片", "剧场")
            else listOf("剧", "连续", "电视", "动漫", "综艺")
            val cats = base.categories.filter { c -> keywords.any { c.name.contains(it) } }
                .ifEmpty { base.categories }
            val rows = mutableListOf<MediaRow>()
            val futures = cats.take(6).map { cat ->
                executor.submit(Callable { cat.name to fetchVodList(site, cat.id, 1).items })
            }
            futures.forEach { f ->
                try {
                    val (name, items) = f.get()
                    if (items.isNotEmpty()) rows.add(MediaRow(name, items))
                } catch (_: Exception) {
                }
            }
            if (rows.isEmpty()) throw IllegalStateException("该源没有匹配的分类内容")
            val hero = rows.flatMap { it.items }.filter { it.posterPath != null }
                .distinctBy { it.title }.take(8)
            HomeData(hero, rows)
        }, onSuccess, onError)
    }

    fun search(
        site: SourceSite,
        keyword: String,
        onSuccess: (List<MediaItem>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        async({
            if (keyword.isBlank()) return@async emptyList()
            val first = try {
                fetchVodList(site, keyword = keyword).items
            } catch (_: Exception) {
                emptyList()
            }
            if (first.isNotEmpty() || site.type == 3) return@async first
            // 少数源用 ac=search
            val alt = httpGet(apiUrl(site.api, mapOf("ac" to "search", "wd" to keyword)))
            if (site.type == 1) parseXmlVodList(alt, site).items
            else parseJsonVodList(alt, site).items
        }, onSuccess, onError)
    }

    fun loadDetail(
        site: SourceSite,
        vodId: String,
        fallback: MediaItem? = null,
        onSuccess: (VodDetail) -> Unit,
        onError: (Exception) -> Unit
    ) {
        async({
            val groups = mutableListOf<PlayGroup>()
            val item: MediaItem
            val content: String
            val categories: List<SourceCategory>
            if (site.type == 3) {
                // 部分 spider 的 detailContent 返回空（加固运行时未完整提供宿主能力）。
                // 此时用列表项做兜底，详情页仍能展示海报/标题/片单，而不是整页报错。
                val (list, raw) = try {
                    spiderDetail(site, vodId)
                } catch (e: Exception) {
                    if (fallback != null) VodList(items = listOf(fallback)) to "" else throw e
                }
                val loaded = list.items.firstOrNull() ?: throw IllegalStateException("该源未返回影片详情")
                item = loaded.mergeFallback(fallback)
                content = item.overview
                categories = list.categories
                try {
                    extractSpiderPlayGroups(raw, groups)
                } catch (_: Exception) {
                    // 详情结构不标准时仍展示简介与海报，只是没有选集
                }
            } else {
                var list = fetchVodList(site, detailId = vodId)
                if (list.items.isEmpty()) {
                    // 部分源详情走 ac=videolist&ids=
                    val alt = httpGet(apiUrl(site.api, mapOf("ac" to "videolist", "ids" to vodId)))
                    list = if (site.type == 1) parseXmlVodList(alt, site) else parseJsonVodList(alt, site)
                }
                val loaded = list.items.firstOrNull() ?: throw IllegalStateException("该源未返回影片详情")
                item = loaded.mergeFallback(fallback)
                content = item.overview
                categories = list.categories
                try {
                    if (site.type != 1) {
                        val body = httpGet(apiUrl(site.api, mapOf("ac" to "detail", "ids" to vodId)))
                        val o = JSONObject(body).optJSONArray("list")?.optJSONObject(0)
                        o?.let {
                            parsePlayUrls(it.optString("vod_play_from", ""), it.optString("vod_play_url", ""), groups)
                        }
                    } else {
                        val body = httpGet(apiUrl(site.api, mapOf("ac" to "videolist", "ids" to vodId)))
                        val dd = Regex("<dd>([\\s\\S]*?)</dd>").find(body)?.groupValues?.get(1).orEmpty()
                        val eps = dd.split("#").mapNotNull { seg ->
                            val parts = seg.split('$', limit = 2)
                            val url = parts.getOrNull(1)?.trim().orEmpty()
                            if (url.isBlank()) null else PlayEpisode(parts[0].trim().ifBlank { "播放" }, url)
                        }
                        if (eps.isNotEmpty()) groups.add(PlayGroup("默认线路", eps))
                    }
                } catch (_: Exception) {
                    // 详情结构不标准时仍展示简介与海报，只是没有选集
                }
            }
            VodDetail(item, content, groups, categories)
        }, onSuccess, onError)
    }

    private fun parsePlayUrls(from: String, playUrl: String, out: MutableList<PlayGroup>) {
        val names = from.split(SEP_GROUP).map { it.trim() }
        val blocks = playUrl.split(SEP_GROUP)
        val count = maxOf(names.size, blocks.size)
        for (i in 0 until count) {
            val eps = blocks.getOrNull(i).orEmpty().split("#").mapNotNull { seg ->
                val parts = seg.split('$', limit = 2)
                val url = parts.getOrNull(1)?.trim().orEmpty()
                if (url.isBlank()) null else PlayEpisode(parts[0].trim().ifBlank { "播放" }, url)
            }
            if (eps.isNotEmpty()) out.add(PlayGroup(names.getOrNull(i)?.ifBlank { "默认线路" } ?: "默认线路", eps))
        }
    }

    /**
     * 详情接口只返回站源字段。首页通常已经异步补齐了 TMDB 高清横图 / 艺术字标题，
     * 这里把它们带进详情首帧，避免先闪一下低清站源图再等 TMDB 二次请求。
     */
    private fun MediaItem.mergeFallback(fallback: MediaItem?): MediaItem {
        val f = fallback ?: return this
        return copy(
            posterPath = posterPath ?: f.posterPath,
            backdropPath = backdropPath ?: f.backdropPath,
            tmdbPosterPath = tmdbPosterPath ?: f.tmdbPosterPath,
            tmdbBackdropPath = tmdbBackdropPath ?: f.tmdbBackdropPath,
            tmdbLogoPath = tmdbLogoPath ?: f.tmdbLogoPath,
            tmdbVoteAverage = if (tmdbVoteAverage > 0) tmdbVoteAverage else f.tmdbVoteAverage,
            tmdbOverview = tmdbOverview.ifBlank { f.tmdbOverview }
        )
    }

    /** 供设置页检测单个站点是否可用（只请求分类接口） */
    fun probe(site: SourceSite, onResult: (Boolean, String) -> Unit) {
        async({
            val list = fetchVodList(site)
            true to "可用 · ${list.categories.size} 个分类 / ${list.items.size} 条内容"
        }, { (ok, msg) -> onResult(ok, msg) }, { e -> onResult(false, e.message ?: "不可达") })
    }
}
