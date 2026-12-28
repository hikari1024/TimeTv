package com.timetv.ui
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.VideoView
import com.timetv.R
import com.timetv.data.SettingsStore
import com.timetv.ui.dp

class PlayerActivity : BaseTvActivity() {

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_ID = "id"
        const val EXTRA_TYPE = "type"
        const val EXTRA_SEASON = "season"
        const val EXTRA_EPISODE = "episode"
        const val EXTRA_EPISODE_TITLE = "episode_title"
        const val EXTRA_PLAY_URL = "play_url"
    }

    private lateinit var videoView: VideoView
    private lateinit var overlay: LinearLayout
    private lateinit var titleText: TextView
    private lateinit var statusText: TextView
    private lateinit var progress: ProgressBar
    private val handler = Handler(Looper.getMainLooper())
    private var controlsVisible = true
    private val hideControls = Runnable { hideOverlay() }
    private val updateProgress = object : Runnable {
        override fun run() {
            if (videoView.duration > 0) {
                progress.progress = (videoView.currentPosition * 100 / videoView.duration)
                statusText.text = "${formatTime(videoView.currentPosition)} / ${formatTime(videoView.duration)}"
            }
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root)

        videoView = VideoView(this).apply {
            setOnCompletionListener { statusText.text = "播放完成" }
            setOnErrorListener { _, what, extra ->
                toast("播放失败 ($what/$extra)，请检查播放源地址或格式")
                false
            }
            setOnPreparedListener { mp: MediaPlayer ->
                mp.setOnInfoListener { _, what, _ ->
                    if (what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) statusText.text = getString(R.string.playing)
                    false
                }
            }
        }
        root.addView(videoView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#B3000000"))
            setPadding(dp(48f), dp(28f), dp(48f), dp(28f))
            gravity = Gravity.BOTTOM
        }
        root.addView(overlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        titleText = TextView(this).apply {
            textSize = 22f
            setTextColor(Color.WHITE)
            setTypeface(null, android.graphics.Typeface.BOLD)
        }
        overlay.addView(titleText, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12f)
        })

        statusText = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#CCCCCC"))
            setText(R.string.player_hint)
        }
        overlay.addView(statusText, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12f)
        })

        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100 }
        overlay.addView(progress, LinearLayout.LayoutParams(MATCH_PARENT, dp(6f)))

        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val epTitle = intent.getStringExtra(EXTRA_EPISODE_TITLE).orEmpty()
        titleText.text = if (epTitle.isNotBlank()) "$title · $epTitle" else title

        val url = buildPlaybackUrl()
        if (url == null) {
            statusText.text = getString(R.string.no_source)
            overlay.addView(Button(this).apply {
                text = "去设置播放源"
                setOnClickListener { finish() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(16f) })
            return
        }
        videoView.setVideoURI(Uri.parse(url))
        videoView.start()
        handler.post(updateProgress)
        scheduleHide()
    }

    private fun buildPlaybackUrl(): String? {
        // 内容源详情已给出真实播放地址时优先使用
        intent.getStringExtra(EXTRA_PLAY_URL)?.takeIf { it.isNotBlank() }?.let { return it }
        val template = SettingsStore.playbackTemplate()
        if (template.isBlank()) return null
        val id = intent.getIntExtra(EXTRA_ID, 0)
        val type = intent.getStringExtra(EXTRA_TYPE) ?: "movie"
        val season = intent.getIntExtra(EXTRA_SEASON, 1).coerceAtLeast(1)
        val episode = intent.getIntExtra(EXTRA_EPISODE, 1).coerceAtLeast(1)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (!template.contains("{")) return template
        return template
            .replace("{id}", id.toString())
            .replace("{type}", type)
            .replace("{season}", season.toString())
            .replace("{episode}", episode.toString())
            .replace("{title}", java.net.URLEncoder.encode(title, "UTF-8"))
    }

    private fun showOverlay() {
        overlay.visibility = View.VISIBLE
        controlsVisible = true
        scheduleHide()
    }

    private fun hideOverlay() {
        overlay.visibility = View.GONE
        controlsVisible = false
    }

    private fun scheduleHide() {
        handler.removeCallbacks(hideControls)
        handler.postDelayed(hideControls, 4500)
    }

    private fun togglePlay() {
        if (videoView.isPlaying) {
            videoView.pause()
            statusText.text = getString(R.string.paused)
        } else {
            videoView.start()
            statusText.text = getString(R.string.playing)
        }
        showOverlay()
    }

    private fun seek(deltaMs: Int) {
        val target = (videoView.currentPosition + deltaMs).coerceIn(0, videoView.duration)
        videoView.seekTo(target)
        statusText.text = "快进/快退到 ${formatTime(target)}"
        showOverlay()
    }

    private fun formatTime(ms: Int): String {
        val total = ms / 1000
        return "%02d:%02d".format(total / 60, total % 60)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { togglePlay(); return true }
            KeyEvent.KEYCODE_DPAD_LEFT -> { seek(-10000); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> { seek(10000); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { seek(60000); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { seek(-60000); return true }
            KeyEvent.KEYCODE_BACK -> {
                if (controlsVisible && videoView.isPlaying) {
                    videoView.pause()
                    finish()
                    return true
                }
                finish()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        handler.removeCallbacks(hideControls)
        handler.removeCallbacks(updateProgress)
        videoView.stopPlayback()
        super.onDestroy()
    }
}
