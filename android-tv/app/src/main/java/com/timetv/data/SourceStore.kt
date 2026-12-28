package com.timetv.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * 用户配置的订阅地址、解析后的站点缓存、当前生效站点。
 * 全部保存在本机 SharedPreferences，不上传、不内置任何默认源。
 */
object SourceStore {
    private const val PREF = "timetv_sources"
    private const val KEY_SUBS = "subscriptions"
    private const val KEY_SITES = "sites"
    private const val KEY_ACTIVE = "active_site"
    private const val KEY_LIVES = "live_sources"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
    }

    private fun p(): SharedPreferences {
        if (!::prefs.isInitialized) throw IllegalStateException("SourceStore.init(context) must be called first")
        return prefs
    }

    // ---------- 订阅地址 ----------

    fun subscriptions(): List<Subscription> {
        val raw = p().getString(KEY_SUBS, "") ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                Subscription(
                    url = o.optString("url", ""),
                    name = o.optString("name", ""),
                    addedAt = o.optLong("addedAt", 0L)
                ).takeIf { it.url.isNotBlank() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveSubscriptions(list: List<Subscription>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject().put("url", it.url).put("name", it.name).put("addedAt", it.addedAt))
        }
        p().edit().putString(KEY_SUBS, arr.toString()).apply()
    }

    fun addSubscription(url: String, name: String = ""): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        val list = subscriptions().toMutableList()
        if (list.any { it.url == trimmed }) return false
        list.add(Subscription(trimmed, name, System.currentTimeMillis()))
        saveSubscriptions(list)
        return true
    }

    fun removeSubscription(url: String) {
        saveSubscriptions(subscriptions().filterNot { it.url == url })
        // replaceSites 会在当前站点失效时自动切到剩余的第一个可用站点
        replaceSites(url, emptyList())
        replaceLives(url, emptyList())
    }

    // ---------- 站点 ----------

    fun sites(): List<SourceSite> {
        val raw = p().getString(KEY_SITES, "") ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                SourceSite(
                    key = o.optString("key", ""),
                    name = o.optString("name", ""),
                    api = o.optString("api", ""),
                    type = o.optInt("type", 0),
                    ext = o.optString("ext", ""),
                    subscription = o.optString("subscription", ""),
                    spider = o.optString("spider", ""),
                    jar = o.optString("jar", ""),
                    scriptUrl = o.optString("scriptUrl", "")
                ).takeIf { it.key.isNotBlank() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveSites(list: List<SourceSite>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject()
                .put("key", it.key)
                .put("name", it.name)
                .put("api", it.api)
                .put("type", it.type)
                .put("ext", it.ext)
                .put("subscription", it.subscription)
                .put("spider", it.spider)
                .put("jar", it.jar)
                .put("scriptUrl", it.scriptUrl))
        }
        p().edit().putString(KEY_SITES, arr.toString()).apply()
    }

    /** 用某个订阅新解析出的站点整体替换它原来的站点 */
    fun replaceSites(subscription: String, parsed: List<SourceSite>) {
        val kept = sites().filterNot { it.subscription == subscription }
        saveSites(kept + parsed)
        if (activeSite().let { it == null || !it.supported }) {
            setActiveSite((kept + parsed).firstOrNull { it.supported }?.key ?: "")
        }
    }

    fun removeSitesOf(subscription: String) = replaceSites(subscription, emptyList())

    // ---------- 直播列表（订阅根 lives[]） ----------

    fun liveSources(): List<LiveSource> {
        val raw = p().getString(KEY_LIVES, "") ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                LiveSource(
                    subscription = o.optString("subscription", ""),
                    name = o.optString("name", ""),
                    url = o.optString("url", ""),
                    group = o.optString("group", ""),
                    ua = o.optString("ua", ""),
                    logo = o.optString("logo", "")
                ).takeIf { it.url.isNotBlank() }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveLives(list: List<LiveSource>) {
        val arr = JSONArray()
        list.forEach {
            arr.put(JSONObject()
                .put("subscription", it.subscription)
                .put("name", it.name)
                .put("url", it.url)
                .put("group", it.group)
                .put("ua", it.ua)
                .put("logo", it.logo))
        }
        p().edit().putString(KEY_LIVES, arr.toString()).apply()
    }

    fun replaceLives(subscription: String, parsed: List<LiveSource>) {
        saveLives(liveSources().filterNot { it.subscription == subscription } + parsed)
    }

    fun site(key: String): SourceSite? = sites().firstOrNull { it.key == key }

    fun activeSiteKey(): String = p().getString(KEY_ACTIVE, "") ?: ""

    fun setActiveSite(key: String) = p().edit().putString(KEY_ACTIVE, key).apply()

    fun activeSite(): SourceSite? = site(activeSiteKey())?.takeIf { it.supported }

    fun hasSites(): Boolean = sites().any { it.supported }

    /** 供设置页展示：可用站点数 / 总站点数 */
    fun siteSummary(): String {
        val all = sites()
        if (all.isEmpty()) return "未配置"
        return "${all.count { it.supported }} 个可用 / 共 ${all.size} 个"
    }
}
