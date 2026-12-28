package com.timetv.ui

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.appcompat.app.AppCompatActivity
import com.timetv.data.MediaItem
import com.timetv.data.SettingsStore

abstract class BaseTvActivity : AppCompatActivity() {

    private var lastBackPress = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        installTvFocusEngine(this)
    }

    protected fun friendlyError(e: Exception): String = when {
        e.message == "MISSING_API_KEY" -> "尚未设置 TMDB API Key，请前往「设置」填写"
        e.message == "INVALID_API_KEY" -> "TMDB API Key 无效，请检查「设置」"
        e.message?.startsWith("HTTP_401") == true -> "TMDB API Key 无效或已过期"
        e.message?.contains("failed to connect", true) == true ||
            e.message?.contains("timeout", true) == true -> "网络不可达，请检查网络或代理设置"
        e.message?.startsWith("HTTP_") == true -> "内容源返回 ${e.message}，可尝试切换站点或刷新订阅"
        e.message?.contains("没有返回") == true || e.message?.contains("没有匹配") == true ->
            "${e.message}，可在「设置 → 当前内容源」切换站点"
        else -> "加载失败：${e.message ?: "未知错误"}"
    }

    protected fun openDetail(item: MediaItem) {
        startActivity(Intent(this, DetailActivity::class.java).apply {
            putExtra(DetailActivity.EXTRA_TYPE, item.mediaType)
            putExtra(DetailActivity.EXTRA_ID, item.id)
            putExtra(DetailActivity.EXTRA_TITLE, item.title)
            putExtra(DetailActivity.EXTRA_POSTER, item.posterPath.orEmpty())
            putExtra(DetailActivity.EXTRA_SITE, item.siteKey)
            putExtra(DetailActivity.EXTRA_VOD_ID, item.vodId)
        })
    }

    /** playUrl 由内容源详情提供；为空时回落到用户配置的播放源模板 */
    protected fun openPlayer(
        item: MediaItem,
        season: Int = 0,
        episode: Int = 0,
        episodeTitle: String = "",
        playUrl: String? = null
    ) {
        if (playUrl.isNullOrBlank() && SettingsStore.playbackTemplate().isBlank()) {
            toast("该内容没有可播放地址，请在「设置」配置内容源或播放源模板")
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }
        startActivity(Intent(this, PlayerActivity::class.java).apply {
            putExtra(PlayerActivity.EXTRA_TITLE, item.title)
            putExtra(PlayerActivity.EXTRA_ID, item.id)
            putExtra(PlayerActivity.EXTRA_TYPE, item.mediaType)
            putExtra(PlayerActivity.EXTRA_SEASON, season)
            putExtra(PlayerActivity.EXTRA_EPISODE, episode)
            putExtra(PlayerActivity.EXTRA_EPISODE_TITLE, episodeTitle)
            putExtra(PlayerActivity.EXTRA_PLAY_URL, playUrl.orEmpty())
        })
    }

    /** 首页按返回键需二次确认，避免遥控器误触退出 */
    protected fun doubleBackToExit(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && event?.repeatCount == 0) {
            val now = System.currentTimeMillis()
            if (now - lastBackPress < 2000) {
                finish()
                return true
            }
            lastBackPress = now
            toast("再按一次返回键退出 TimeTv")
            return true
        }
        return false
    }
}
