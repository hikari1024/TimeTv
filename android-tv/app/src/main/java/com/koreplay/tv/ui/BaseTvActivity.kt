package com.koreplay.tv.ui

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.appcompat.app.AppCompatActivity
import com.koreplay.tv.data.MediaItem
import com.koreplay.tv.data.SettingsStore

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
        else -> "加载失败：${e.message ?: "未知错误"}"
    }

    protected fun openDetail(item: MediaItem) {
        startActivity(Intent(this, DetailActivity::class.java).apply {
            putExtra(DetailActivity.EXTRA_TYPE, item.mediaType)
            putExtra(DetailActivity.EXTRA_ID, item.id)
        })
    }

    protected fun openPlayer(item: MediaItem, season: Int = 0, episode: Int = 0, episodeTitle: String = "") {
        if (SettingsStore.playbackTemplate().isBlank()) {
            toast("未配置播放源，请先在「设置」填写播放源模板")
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
            toast("再按一次返回键退出 Koreplay TV")
            return true
        }
        return false
    }
}
