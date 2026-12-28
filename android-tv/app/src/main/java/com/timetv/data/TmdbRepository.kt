package com.timetv.data

import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Callable
import java.util.concurrent.Executors

object TmdbRepository {
    private const val API = "https://api.themoviedb.org/3"
    private const val IMG = "https://image.tmdb.org/t/p/"
    private val executor = Executors.newFixedThreadPool(4)
    // 首页背景补图与详情请求隔离，避免大量搜索任务排队时阻塞用户正在打开的详情。
    private val enrichExecutor = Executors.newFixedThreadPool(2)
    private val main = Handler(Looper.getMainLooper())

    private fun <T> async(callable: Callable<T>, onSuccess: (T) -> Unit, onError: (Exception) -> Unit) {
        executor.submit {
            try {
                val result = callable.call()
                main.post { onSuccess(result) }
            } catch (e: Exception) {
                main.post { onError(e) }
            }
        }
    }

    /** 源返回的图片是绝对地址，TMDB 返回的是 path；统一在这里兼容，UI 层无需区分 */
    private fun isAbsolute(path: String): Boolean =
        path.startsWith("http://", true) || path.startsWith("https://", true) ||
            path.startsWith("data:image/", true)

    /** v3 API Key 为 32 位十六进制；同时兼容 v4 Read Access Token（JWT，走 Bearer） */
    fun isValidKeyFormat(key: String): Boolean = TmdbKeyFormat.isValid(key)

    private fun isBearer(key: String): Boolean = TmdbKeyFormat.isBearer(key)

    private fun tmdbImageUrl(size: String, path: String): String {
        val clean = path.trim()
        if (isAbsolute(clean)) return clean
        return IMG + size + if (clean.startsWith("/")) clean else "/$clean"
    }

    fun posterUrl(path: String?): String? = path?.trim()?.takeIf { it.isNotBlank() }?.let {
        if (isAbsolute(it)) it
        else tmdbImageUrl(if (SettingsStore.highQuality()) "original" else "w500", it)
    }

    fun backdropUrl(path: String?, high: Boolean = false): String? = path?.let {
        if (isAbsolute(it)) it
        else tmdbImageUrl(when {
            high || SettingsStore.highQuality() -> "original"
            else -> "w1280"
        }, it)
    }

    fun profileUrl(path: String?): String? = path?.let {
        if (isAbsolute(it)) it else tmdbImageUrl("w342", it)
    }

    /** TMDB 艺术字标题（透明 PNG / SVG） */
    fun logoUrl(path: String?): String? = path?.trim()?.takeIf { it.isNotBlank() }?.let {
        if (isAbsolute(it)) it
        else tmdbImageUrl(if (SettingsStore.highQuality()) "original" else "w500", it)
    }

    private data class LogoCandidate(val path: String, val language: String, val width: Int)

    private fun logoRank(language: String, primary: String): Int = when {
        language.equals(primary, ignoreCase = true) -> 0
        language.startsWith(primary, ignoreCase = true) -> 1
        primary != "en" && language.startsWith("en", ignoreCase = true) -> 2
        language.isBlank() -> 3
        else -> 4
    }

    private fun pickLogo(logos: JSONArray?, language: String = SettingsStore.language()): String? {
        if (logos == null) return null
        val primary = language.substringBefore('-').lowercase()
        val candidates = (0 until logos.length()).mapNotNull { i ->
            val o = logos.optJSONObject(i) ?: return@mapNotNull null
            val path = o.optString("file_path", "").ifBlank { return@mapNotNull null }
            LogoCandidate(
                path = path,
                language = o.optString("iso_639_1", ""),
                width = o.optInt("width", 0)
            )
        }
        // 优先当前语言 Logo，其次英文，再其次无语言 Logo；同一档位取尺寸更大的。
        return candidates.minWithOrNull(
            compareBy<LogoCandidate>(
                { logoRank(it.language, primary) },
                { -it.width }
            )
        )?.path
    }

    private fun fetchLogoPath(type: String, id: Int): String? =
        pickLogo(get("/$type/$id/images", "&include_image_language=zh,en,null").optJSONArray("logos"))

    private fun get(path: String, extraQuery: String = ""): JSONObject {
        val key = SettingsStore.apiKey()
        if (key.isBlank()) throw IllegalStateException("MISSING_API_KEY")
        val bearer = isBearer(key)
        val query = buildList {
            if (path.contains("?")) add(path.substringAfter("?"))
            if (!bearer) add("api_key=${URLEncoder.encode(key, "UTF-8")}")
            extraQuery.trimStart('?', '&').takeIf { it.isNotBlank() }?.let(::add)
        }.joinToString("&")
        val url = URL("$API${path.substringBefore("?")}" + if (query.isBlank()) "" else "?$query")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 15000
            readTimeout = 20000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            if (bearer) setRequestProperty("Authorization", "Bearer $key")
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val body = BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
            if (code == 401) throw IllegalStateException("INVALID_API_KEY")
            if (code !in 200..299) throw IllegalStateException("HTTP_$code: ${body.take(200)}")
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 校验用户填写的 v3 Key 是否可用。使用 /3/configuration 这个只读接口，
     * 401 表示 Key 无效，2xx 表示有效；网络异常单独反馈，不误判为 Key 错误。
     */
    const val KEY_VALID = 1
    const val KEY_INVALID = 0
    const val KEY_NETWORK_ERROR = 2

    fun validateApiKey(key: String, onResult: (state: Int, message: String) -> Unit) {
        executor.submit {
            val result: Pair<Int, String> = try {
                val clean = key.trim()
                val bearer = isBearer(clean)
                val url = if (bearer) "$API/configuration"
                else "$API/configuration?api_key=${URLEncoder.encode(clean, "UTF-8")}"
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12000
                    readTimeout = 15000
                    requestMethod = "GET"
                    setRequestProperty("Accept", "application/json")
                    if (bearer) setRequestProperty("Authorization", "Bearer $clean")
                }
                try {
                    when (val code = conn.responseCode) {
                        200 -> KEY_VALID to "Key 有效，已保存"
                        401 -> KEY_INVALID to "Key 无效，请检查后重新输入"
                        else -> KEY_NETWORK_ERROR to "TMDB 返回 HTTP $code，Key 已本地保存"
                    }
                } finally {
                    conn.disconnect()
                }
            } catch (e: Exception) {
                KEY_NETWORK_ERROR to "网络不可达，Key 已本地保存，稍后会自动生效"
            }
            main.post { onResult(result.first, result.second) }
        }
    }

    private fun languageQuery(): String =
        "&language=${URLEncoder.encode(SettingsStore.language(), "UTF-8")}" +
            "&region=${URLEncoder.encode(SettingsStore.region(), "UTF-8")}"

    private fun parseItems(arr: JSONArray, forcedType: String? = null): List<MediaItem> {
        val out = mutableListOf<MediaItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title", "").ifBlank { o.optString("name", "") }
            val type = forcedType ?: when {
                o.has("title") || o.optString("media_type") == "movie" -> "movie"
                o.has("name") || o.optString("media_type") == "tv" -> "tv"
                else -> "movie"
            }
            val genres = o.optJSONArray("genre_ids")?.let { g ->
                (0 until g.length()).mapNotNull { g.optInt(it) }
            } ?: emptyList()
            val id = o.optInt("id", -1)
            if (id < 0 || title.isBlank()) continue
            val poster = o.optString("poster_path", "").ifBlank { null }
            val backdrop = o.optString("backdrop_path", "").ifBlank { null }
            out.add(
                MediaItem(
                    id = id,
                    mediaType = type,
                    title = title,
                    overview = o.optString("overview", ""),
                    posterPath = poster,
                    backdropPath = backdrop,
                    voteAverage = o.optDouble("vote_average", 0.0),
                    releaseDate = o.optString("release_date", "").ifBlank { o.optString("first_air_date", "") },
                    genreIds = genres,
                    popularity = o.optDouble("popularity", 0.0),
                    seasonCount = o.optInt("number_of_seasons", 0),
                    tmdbPosterPath = poster,
                    tmdbBackdropPath = backdrop,
                    tmdbVoteAverage = o.optDouble("vote_average", 0.0),
                    tmdbOverview = o.optString("overview", "")
                )
            )
        }
        return out
    }

    fun loadHome(onSuccess: (HomeData) -> Unit, onError: (Exception) -> Unit) {
        async({
            val hero = parseItems(
                get("/trending/all/week", languageQuery()).optJSONArray("results") ?: JSONArray()
            ).filter { it.backdropPath != null }.take(8)

            val rows = mutableListOf<MediaRow>()
            val trending = parseItems(
                get("/trending/all/week", languageQuery()).optJSONArray("results") ?: JSONArray()
            )
            if (trending.isNotEmpty()) rows.add(MediaRow("本周热播", trending, ranked = true))

            val nowPlaying = parseItems(
                get("/movie/now_playing", languageQuery() + "&page=1").optJSONArray("results") ?: JSONArray(),
                "movie"
            )
            if (nowPlaying.isNotEmpty()) rows.add(MediaRow("正在热映", nowPlaying))

            val topMovies = parseItems(
                get("/movie/top_rated", languageQuery() + "&page=1").optJSONArray("results") ?: JSONArray(),
                "movie"
            )
            if (topMovies.isNotEmpty()) rows.add(MediaRow("影史高分电影", topMovies))

            val popularTv = parseItems(
                get("/tv/popular", languageQuery() + "&page=1").optJSONArray("results") ?: JSONArray(),
                "tv"
            )
            if (popularTv.isNotEmpty()) rows.add(MediaRow("热门剧集", popularTv))

            val topTv = parseItems(
                get("/tv/top_rated", languageQuery() + "&page=1").optJSONArray("results") ?: JSONArray(),
                "tv"
            )
            if (topTv.isNotEmpty()) rows.add(MediaRow("高分剧集", topTv))

            HomeData(hero, rows)
        }, onSuccess, onError)
    }

    fun loadCategory(
        category: String,
        onSuccess: (List<MediaRow>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        async({
            val rows = mutableListOf<MediaRow>()
            if (category == "movie") {
                rows += MediaRow(
                    "热门电影",
                    parseItems(get("/movie/popular", languageQuery()).optJSONArray("results") ?: JSONArray(), "movie"),
                    ranked = true
                )
                rows += MediaRow(
                    "正在热映",
                    parseItems(get("/movie/now_playing", languageQuery()).optJSONArray("results") ?: JSONArray(), "movie")
                )
                rows += MediaRow(
                    "高分电影",
                    parseItems(get("/movie/top_rated", languageQuery()).optJSONArray("results") ?: JSONArray(), "movie")
                )
            } else {
                rows += MediaRow(
                    "热门剧集",
                    parseItems(get("/tv/popular", languageQuery()).optJSONArray("results") ?: JSONArray(), "tv"),
                    ranked = true
                )
                rows += MediaRow(
                    "今日播出",
                    parseItems(get("/tv/airing_today", languageQuery()).optJSONArray("results") ?: JSONArray(), "tv")
                )
                rows += MediaRow(
                    "高分剧集",
                    parseItems(get("/tv/top_rated", languageQuery()).optJSONArray("results") ?: JSONArray(), "tv")
                )
            }
            rows.filter { it.items.isNotEmpty() }
        }, onSuccess, onError)
    }

    fun loadDetail(
        type: String,
        id: Int,
        onSuccess: (MediaDetail) -> Unit,
        onError: (Exception) -> Unit
    ) {
        async({
            val append = "&append_to_response=images,videos,credits,similar,recommendations" +
                "&include_image_language=${URLEncoder.encode("zh,en,null", "UTF-8")}"
            val o = get("/$type/$id", languageQuery() + append)

            val title = o.optString("title", "").ifBlank { o.optString("name", "") }
            val poster = o.optString("poster_path", "").ifBlank { null }
            val backdrop = o.optString("backdrop_path", "").ifBlank { null }
            val logo = pickLogo(o.optJSONObject("images")?.optJSONArray("logos"))
            val item = MediaItem(
                id = o.optInt("id", id),
                mediaType = type,
                title = title,
                overview = o.optString("overview", ""),
                posterPath = poster,
                backdropPath = backdrop,
                voteAverage = o.optDouble("vote_average", 0.0),
                releaseDate = o.optString("release_date", "").ifBlank { o.optString("first_air_date", "") },
                genreIds = emptyList(),
                popularity = o.optDouble("popularity", 0.0),
                seasonCount = o.optInt("number_of_seasons", 0),
                tmdbPosterPath = poster,
                tmdbBackdropPath = backdrop,
                tmdbLogoPath = logo
            )

            val genres = o.optJSONArray("genres")?.let { g ->
                (0 until g.length()).mapNotNull { g.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() } }
            } ?: emptyList()

            val cast = o.optJSONObject("credits")?.optJSONArray("cast")?.let { c ->
                (0 until c.length()).mapNotNull { i ->
                    val p = c.optJSONObject(i) ?: return@mapNotNull null
                    CastMember(
                        name = p.optString("name", ""),
                        character = p.optString("character", ""),
                        profilePath = p.optString("profile_path", "").ifBlank { null }
                    )
                }.take(12)
            } ?: emptyList()

            val videos = o.optJSONObject("videos")?.optJSONArray("results")?.let { v ->
                (0 until v.length()).mapNotNull { i ->
                    val p = v.optJSONObject(i) ?: return@mapNotNull null
                    if (p.optString("site") != "YouTube") return@mapNotNull null
                    VideoItem(
                        key = p.optString("key", ""),
                        name = p.optString("name", ""),
                        site = p.optString("site", ""),
                        type = p.optString("type", "")
                    )
                }.filter { it.key.isNotBlank() }
            } ?: emptyList()

            val backdrops = o.optJSONObject("images")?.optJSONArray("backdrops")?.let { b ->
                (0 until b.length()).mapNotNull { i ->
                    b.optJSONObject(i)?.optString("file_path")?.ifBlank { null }
                }
            } ?: emptyList()

            val seasons = o.optJSONArray("seasons")?.let { s ->
                (0 until s.length()).mapNotNull { i ->
                    val p = s.optJSONObject(i) ?: return@mapNotNull null
                    val num = p.optInt("season_number", -1)
                    if (num < 0) return@mapNotNull null
                    SeasonInfo(
                        seasonNumber = num,
                        name = p.optString("name", "第 $num 季"),
                        episodeCount = p.optInt("episode_count", 0),
                        posterPath = p.optString("poster_path", "").ifBlank { null }
                    )
                }
            } ?: emptyList()

            val similarArr = o.optJSONObject("similar")?.optJSONArray("results")
                ?: o.optJSONObject("recommendations")?.optJSONArray("results")
                ?: JSONArray()
            val similar = parseItems(similarArr).take(12)

            MediaDetail(
                item = item,
                tagline = o.optString("tagline", ""),
                runtime = o.optInt("runtime", o.optInt("episode_run_time", 0)),
                genres = genres,
                status = o.optString("status", ""),
                homepage = o.optString("homepage", ""),
                cast = cast,
                videos = videos,
                backdrops = backdrops.distinct(),
                logoPath = logo,
                seasons = seasons,
                similar = similar
            )
        }, onSuccess, onError)
    }

    fun loadSeason(
        tvId: Int,
        seasonNumber: Int,
        onSuccess: (List<EpisodeInfo>) -> Unit,
        onError: (Exception) -> Unit
    ) {
        async({
            val arr = get("/tv/$tvId/season/$seasonNumber", languageQuery())
                .optJSONArray("episodes") ?: JSONArray()
            val out = mutableListOf<EpisodeInfo>()
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                out.add(
                    EpisodeInfo(
                        episodeNumber = p.optInt("episode_number", i + 1),
                        name = p.optString("name", "第 ${i + 1} 集"),
                        overview = p.optString("overview", ""),
                        stillPath = p.optString("still_path", "").ifBlank { null },
                        runtime = p.optInt("runtime", 0),
                        voteAverage = p.optDouble("vote_average", 0.0),
                        seasonNumber = seasonNumber
                    )
                )
            }
            out
        }, onSuccess, onError)
    }

    fun search(query: String, onSuccess: (List<MediaItem>) -> Unit, onError: (Exception) -> Unit) {
        async({ searchSync(query) }, onSuccess, onError)
    }

    private fun searchSync(query: String): List<MediaItem> {
        if (query.isBlank()) return emptyList()
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        return parseItems(
            get("/search/multi", languageQuery() + "&include_adult=false&query=$encoded")
                .optJSONArray("results") ?: JSONArray()
        ).filter { it.mediaType == "movie" || it.mediaType == "tv" }
    }

    /** 从 TMDB 搜索结果里尽量选同名且年份吻合的一项，避免把同名影片的图片套错 */
    fun bestMatch(item: MediaItem, found: List<MediaItem>): MediaItem? {
        return matchExact(item, found, item.title) ?: matchLoose(item, found)
    }

    private fun matchExact(item: MediaItem, found: List<MediaItem>, title: String): MediaItem? {
        if (found.isEmpty()) return null
        val explicitType = TmdbTitle.preferredType(item.title)
        val preferredType = explicitType ?: item.mediaType.takeIf { it == "movie" || it == "tv" }
        val target = TmdbTitle.normalize(title)
        val exact = found.filter { TmdbTitle.normalize(it.title) == target }
        val typed = when {
            preferredType == null -> exact
            exact.any { it.mediaType == preferredType } -> exact.filter { it.mediaType == preferredType }
            // 明确写了「剧版 / 第 X 季」时，不能拿同名电影的海报兜底。
            explicitType != null -> emptyList()
            else -> exact
        }
        return typed.firstOrNull {
            item.year.isNotBlank() && it.year == item.year
        } ?: typed.firstOrNull()
    }

    private fun matchLoose(item: MediaItem, found: List<MediaItem>): MediaItem? {
        if (found.isEmpty()) return null
        val explicitType = TmdbTitle.preferredType(item.title)
        // 出现明确季/剧版标记但同名结果类型不符时，宁可不补图也不套错影片。
        if (explicitType != null && found.none { it.mediaType == explicitType }) return null
        val preferredType = explicitType ?: item.mediaType.takeIf { it == "movie" || it == "tv" }
        val preferred = if (preferredType == null) found else found.filter { it.mediaType == preferredType }
        val pool = preferred.ifEmpty { if (explicitType != null) return null else found }
        return pool.firstOrNull { item.year.isNotBlank() && it.year == item.year }
            ?: pool.firstOrNull()
    }

    /**
     * 先按完整片名找精确匹配，再逐一尝试去掉「第 X 季 / 剧版 / 更新至」等后缀。
     * 每个候选片名都必须精确命中；避免为「大主宰第二季」直接抓一个无关的同名电影。
     */
    private fun findBestSync(item: MediaItem): MediaItem? {
        var looseCandidate: List<MediaItem> = emptyList()
        var lastError: Exception? = null
        for (query in TmdbTitle.searchVariants(item.title)) {
            val found = try {
                searchSync(query)
            } catch (e: Exception) {
                lastError = e
                continue
            }
            if (looseCandidate.isEmpty()) looseCandidate = found
            matchExact(item, found, query)?.let { return it }
        }
        if (lastError != null && looseCandidate.isEmpty()) throw lastError
        return if (TmdbTitle.preferredType(item.title) != null) null else matchLoose(item, looseCandidate)
    }

    fun findBest(
        item: MediaItem,
        onSuccess: (MediaItem?) -> Unit,
        onError: (Exception) -> Unit
    ) {
        async({ findBestSync(item) }, onSuccess, onError)
    }

    /**
     * 首页站源数据本身不经过 TMDB。配置 Key 后异步补齐海报/背景的 TMDB 路径，
     * 用于站源图缺失或加载失败时的兜底；不阻塞首页内容展示。
     */
    fun enrichHomeImages(data: HomeData, onItem: (MediaItem) -> Unit) {
        fun heroIdentity(item: MediaItem): String =
            "${item.siteKey}|${item.vodId}|${item.key}|${item.title}"
        val heroKeys = data.hero.map(::heroIdentity).toSet()
        val selected = (data.hero + data.rows.flatMap { it.items.take(20) })
            .distinctBy { it.title }
            .filter { it.title.isNotBlank() }
            .take(100)
        selected.forEach { item ->
            enrichExecutor.submit {
                try {
                    val match = findBestSync(item)
                    if (match != null) {
                        val tmdbPoster = match.tmdbPosterPath ?: match.posterPath
                        val tmdbBackdrop = match.tmdbBackdropPath ?: match.backdropPath ?: tmdbPoster
                        val logo = if (heroIdentity(item) in heroKeys) {
                            runCatching { fetchLogoPath(match.mediaType, match.id) }.getOrNull()
                        } else null
                        main.post {
                            onItem(item.copy(
                                tmdbPosterPath = tmdbPoster,
                                tmdbBackdropPath = tmdbBackdrop,
                                tmdbLogoPath = logo ?: item.tmdbLogoPath,
                                tmdbVoteAverage = match.voteAverage.takeIf { it > 0 } ?: item.tmdbVoteAverage,
                                tmdbOverview = match.overview.ifBlank { item.tmdbOverview }
                            ))
                        }
                    }
                } catch (_: Exception) {
                    // 首页补图失败不影响站源图片与页面展示
                }
            }
        }
    }
}
