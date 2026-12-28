package com.timetv.data

import android.content.Context
import android.content.SharedPreferences
import com.timetv.BuildConfig
import org.json.JSONArray
import org.json.JSONObject

object SettingsStore {
    private const val PREF = "koreplay_tv_settings"
    private const val KEY_TMDB = "tmdb_api_key"
    private const val KEY_REGION = "region"
    private const val KEY_LANGUAGE = "language"
    private const val KEY_QUALITY = "image_quality"
    private const val KEY_SOURCE = "playback_template"
    private const val KEY_WATCHLIST = "watchlist"
    private const val KEY_HOME_TAB = "home_tab"
    private const val KEY_FOCUS_ROW = "focus_row"
    private const val KEY_FOCUS_COL = "focus_col"
    private const val KEY_HISTORY = "watch_history"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    private fun p(): SharedPreferences {
        if (!::prefs.isInitialized) {
            throw IllegalStateException("SettingsStore.init(context) must be called first")
        }
        return prefs
    }

    fun apiKey(): String =
        p().getString(KEY_TMDB, null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.TMDB_API_KEY.orEmpty()

    fun setApiKey(value: String) {
        p().edit().putString(KEY_TMDB, value.trim()).apply()
    }

    fun clearApiKey() {
        p().edit().remove(KEY_TMDB).apply()
    }

    fun hasApiKey(): Boolean = apiKey().isNotBlank()

    /** 设置页只展示尾号，避免在电视大屏上泄露完整密钥 */
    fun apiKeyMasked(): String {
        val key = apiKey()
        if (key.isBlank()) return "未配置"
        return if (key.length <= 4) "••••$key" else "••••••••${key.takeLast(4)}"
    }

    /** 用户自行填写的 Key（不含 buildConfig 内置值），用于判断是否由用户接管 */
    fun userApiKey(): String = p().getString(KEY_TMDB, null).orEmpty().trim()

    fun region(): String = p().getString(KEY_REGION, "CN") ?: "CN"
    fun setRegion(value: String) = p().edit().putString(KEY_REGION, value).apply()

    fun language(): String = p().getString(KEY_LANGUAGE, "zh-CN") ?: "zh-CN"
    fun setLanguage(value: String) = p().edit().putString(KEY_LANGUAGE, value).apply()

    /** 海报 / 横幅清晰度档位：high (w500/w1280) 或 original (original/original) */
    fun highQuality(): Boolean = p().getString(KEY_QUALITY, "high") == "original"
    fun setHighQuality(value: Boolean) =
        p().edit().putString(KEY_QUALITY, if (value) "original" else "high").apply()

    fun playbackTemplate(): String = p().getString(KEY_SOURCE, "") ?: ""
    fun setPlaybackTemplate(value: String) =
        p().edit().putString(KEY_SOURCE, value.trim()).apply()

    fun watchlist(): List<MediaItem> {
        val raw = p().getString(KEY_WATCHLIST, "") ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val parts = line.split("|", limit = 9)
            if (parts.size < 4) return@mapNotNull null
            val id = parts[1].toIntOrNull() ?: return@mapNotNull null
            MediaItem(
                id = id,
                mediaType = parts[0],
                title = parts[2],
                posterPath = parts[3].ifBlank { null },
                backdropPath = parts.getOrNull(4)?.ifBlank { null },
                siteKey = parts.getOrNull(5).orEmpty(),
                vodId = parts.getOrNull(6).orEmpty(),
                tmdbPosterPath = parts.getOrNull(7)?.ifBlank { null },
                tmdbBackdropPath = parts.getOrNull(8)?.ifBlank { null }
            )
        }
    }

    fun isInWatchlist(type: String, id: Int): Boolean =
        watchlist().any { it.mediaType == type && it.id == id }

    fun toggleWatchlist(item: MediaItem): Boolean {
        val current = watchlist().toMutableList()
        val idx = current.indexOfFirst { it.mediaType == item.mediaType && it.id == item.id }
        val added: Boolean
        if (idx >= 0) {
            current.removeAt(idx)
            added = false
        } else {
            current.add(0, item)
            added = true
        }
        p().edit().putString(
            KEY_WATCHLIST,
            current.joinToString("\n") {
                listOf(
                    it.mediaType,
                    it.id.toString(),
                    it.title.replace("|", " "),
                    it.posterPath.orEmpty(),
                    it.backdropPath.orEmpty(),
                    it.siteKey,
                    it.vodId,
                    it.tmdbPosterPath.orEmpty(),
                    it.tmdbBackdropPath.orEmpty()
                ).joinToString("|")
            }
        ).apply()
        return added
    }

    fun saveHomeState(tab: Int, row: Int, col: Int) {
        p().edit().putInt(KEY_HOME_TAB, tab).putInt(KEY_FOCUS_ROW, row).putInt(KEY_FOCUS_COL, col).apply()
    }

    fun homeTab(): Int = p().getInt(KEY_HOME_TAB, 0)
    fun focusRow(): Int = p().getInt(KEY_FOCUS_ROW, 0)
    fun focusCol(): Int = p().getInt(KEY_FOCUS_COL, 0)

    // ---------- 播放历史 ----------

    private fun saveHistory(entries: List<HistoryEntry>) {
        val arr = JSONArray()
        entries.forEach { entry ->
            val item = entry.item
            arr.put(JSONObject()
                .put("mediaType", item.mediaType)
                .put("id", item.id)
                .put("title", item.title)
                .put("posterPath", item.posterPath.orEmpty())
                .put("backdropPath", item.backdropPath.orEmpty())
                .put("tmdbPosterPath", item.tmdbPosterPath.orEmpty())
                .put("tmdbBackdropPath", item.tmdbBackdropPath.orEmpty())
                .put("siteKey", item.siteKey)
                .put("vodId", item.vodId)
                .put("remarks", item.remarks)
                .put("episodeTitle", entry.episodeTitle)
                .put("url", entry.url)
                .put("watchedAt", entry.watchedAt))
        }
        p().edit().putString(KEY_HISTORY, arr.toString()).apply()
    }

    fun history(): List<HistoryEntry> {
        val raw = p().getString(KEY_HISTORY, "") ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val item = MediaItem(
                    id = o.optInt("id", -1),
                    mediaType = o.optString("mediaType", "movie"),
                    title = o.optString("title", ""),
                    posterPath = o.optString("posterPath", "").ifBlank { null },
                    backdropPath = o.optString("backdropPath", "").ifBlank { null },
                    tmdbPosterPath = o.optString("tmdbPosterPath", "").ifBlank { null },
                    tmdbBackdropPath = o.optString("tmdbBackdropPath", "").ifBlank { null },
                    siteKey = o.optString("siteKey", ""),
                    vodId = o.optString("vodId", ""),
                    remarks = o.optString("remarks", "")
                )
                if (item.id < 0 || item.title.isBlank()) null else HistoryEntry(
                    item = item,
                    episodeTitle = o.optString("episodeTitle", ""),
                    url = o.optString("url", ""),
                    watchedAt = o.optLong("watchedAt", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addHistory(item: MediaItem, episodeTitle: String, url: String) {
        val current = history().filterNot {
            it.item.key == item.key && it.episodeTitle == episodeTitle
        }
        saveHistory(
            (listOf(
                HistoryEntry(
                    item = item,
                    episodeTitle = episodeTitle.ifBlank { item.title },
                    url = url,
                    watchedAt = System.currentTimeMillis()
                )
            ) + current).take(80)
        )
    }

    fun clearHistory() {
        p().edit().remove(KEY_HISTORY).apply()
    }
}
