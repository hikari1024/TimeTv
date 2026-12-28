package com.koreplay.tv.ui.widgets
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import com.koreplay.tv.R
import com.koreplay.tv.data.MediaItem
import com.koreplay.tv.data.TmdbRepository
import com.koreplay.tv.ui.dp
import com.koreplay.tv.ui.roundCorners

/** Apple TV 风格全屏 Hero 轮播：高清横幅 + 渐隐遮罩 + 主操作按钮 */
class HeroCarouselView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FrameLayout(context, attrs) {

    private val backdrop: ImageView
    private val titleView: TextView
    private val metaView: TextView
    private val overviewView: TextView
    private val playButton: Button
    private val listButton: Button
    private val dotsRow: LinearLayout
    private val handler = Handler(Looper.getMainLooper())
    private val autoAdvance = Runnable {
        if (items.isNotEmpty() && !hasFocusedChild()) {
            current = (current + 1) % items.size
            render()
            scheduleNext()
        }
    }

    private var items: List<MediaItem> = emptyList()
    private var current = 0
    var onPlay: ((MediaItem) -> Unit)? = null
    var onWatchlist: ((MediaItem) -> Unit)? = null
    var onHeroFocus: ((MediaItem) -> Unit)? = null
    var onCurrentChange: ((Int) -> Unit)? = null

    init {
        isFocusable = true
        descendantFocusability = FOCUS_AFTER_DESCENDANTS

        backdrop = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.parseColor("#161922"))
        }
        addView(backdrop, LayoutParams(MATCH_PARENT, MATCH_PARENT))

        addView(View(context).apply { background = context.getDrawable(R.drawable.scrim_left) },
            LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(View(context).apply { background = context.getDrawable(R.drawable.scrim_bottom) },
            LayoutParams(MATCH_PARENT, MATCH_PARENT))

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(context.dp(56f), 0, context.dp(56f), context.dp(34f))
            gravity = Gravity.BOTTOM or Gravity.START
        }
        addView(content, LayoutParams(MATCH_PARENT, MATCH_PARENT))

        titleView = TextView(context).apply {
            textSize = 46f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
            setShadowLayer(10f, 0f, 2f, Color.parseColor("#99000000"))
        }
        content.addView(titleView, LinearLayout.LayoutParams(MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dp(10f)
        })

        metaView = TextView(context).apply {
            textSize = 15f
            setTextColor(Color.parseColor("#E6E9F0"))
        }
        content.addView(metaView, LinearLayout.LayoutParams(MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dp(12f)
        })

        overviewView = TextView(context).apply {
            textSize = 15f
            setTextColor(Color.parseColor("#C7CDD9"))
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        content.addView(overviewView, LinearLayout.LayoutParams(context.dp(620f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = context.dp(22f)
        })

        val actions = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        content.addView(actions, LinearLayout.LayoutParams(MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        playButton = makeButton("▶  播放", Color.parseColor("#E50914"))
        listButton = makeButton("＋  我的片单", Color.parseColor("#33FFFFFF")).apply {
            id = R.id.hero_watchlist
        }
        actions.addView(playButton, LinearLayout.LayoutParams(WRAP_CONTENT, context.dp(48f)).apply {
            rightMargin = context.dp(14f)
        })
        actions.addView(listButton, LinearLayout.LayoutParams(WRAP_CONTENT, context.dp(48f)).apply {
            rightMargin = context.dp(14f)
        })

        dotsRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(context.dp(56f), 0, 0, 0)
        }
        addView(dotsRow, LayoutParams(WRAP_CONTENT, context.dp(26f)).apply {
            gravity = Gravity.TOP or Gravity.START
            topMargin = context.dp(26f)
        })

        setOnFocusChangeListener { _, hasFocus ->
            if (hasFocus) items.getOrNull(current)?.let { onHeroFocus?.invoke(it) }
            if (hasFocus) scheduleNext() else handler.removeCallbacks(autoAdvance)
        }
        setOnKeyListener { _, keyCode, _ ->
            if (!hasFocus() || items.isEmpty()) return@setOnKeyListener false
            when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { current = (current - 1 + items.size) % items.size; render(); true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { current = (current + 1) % items.size; render(); true }
                else -> false
            }
        }
    }

    private fun makeButton(text: String, color: Int): Button = Button(context).apply {
        this.text = text
        textSize = 15f
        setTextColor(Color.WHITE)
        setTypeface(Typeface.DEFAULT_BOLD)
        setPadding(context.dp(22f), 0, context.dp(22f), 0)
        background = android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = context.dp(6f).toFloat()
        }
        isFocusable = true
        roundCorners(6f)
        setOnFocusChangeListener { _, focused ->
            scaleX = if (focused) 1.06f else 1f
            scaleY = if (focused) 1.06f else 1f
        }
    }

    fun submit(data: List<MediaItem>, savedIndex: Int = 0) {
        items = data
        if (items.isEmpty()) {
            visibility = GONE
            return
        }
        visibility = VISIBLE
        current = savedIndex.coerceIn(0, items.size - 1)
        render()
        scheduleNext()
    }

    fun currentIndex(): Int = current

    fun currentItem(): MediaItem? = items.getOrNull(current)

    fun setWatchlistLabel(text: String) {
        listButton.text = text
    }

    private fun render() {
        val item = items.getOrNull(current) ?: return
        titleView.text = item.title
        val metaParts = mutableListOf<String>()
        if (item.voteAverage > 0) metaParts.add("★ ${item.rating}")
        if (item.year.isNotBlank()) metaParts.add(item.year)
        if (item.mediaType == "tv" && item.seasonCount > 0) metaParts.add("${item.seasonCount} 季")
        metaParts.add(if (item.mediaType == "tv") "剧集" else "电影")
        metaView.text = metaParts.joinToString("    ")
        overviewView.text = item.overview.ifBlank { "暂无简介" }

        TmdbRepository.backdropUrl(item.backdropPath, high = true)?.let { url ->
            backdrop.load(url) {
                placeholder(R.drawable.placeholder_poster)
                error(R.drawable.placeholder_poster)
                crossfade(true)
            }
        } ?: backdrop.setImageResource(R.drawable.placeholder_poster)

        playButton.setOnClickListener { onPlay?.invoke(item) }
        listButton.setOnClickListener { onWatchlist?.invoke(item) }

        dotsRow.removeAllViews()
        items.forEachIndexed { idx, _ ->
            val dot = View(context).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    setColor(if (idx == this@HeroCarouselView.current) Color.WHITE else Color.parseColor("#66FFFFFF"))
                    cornerRadius = context.dp(3f).toFloat()
                }
            }
            dotsRow.addView(dot, LinearLayout.LayoutParams(
                if (idx == this@HeroCarouselView.current) context.dp(22f) else context.dp(8f), context.dp(6f)
            ).apply { rightMargin = context.dp(6f) })
        }
        onCurrentChange?.invoke(current)
    }

    private fun hasFocusedChild(): Boolean {
        if (hasFocus()) return true
        for (i in 0 until childCount) {
            val child = getChildAt(i)
            if (child.findFocus() != null) return true
        }
        return false
    }

    private fun scheduleNext() {
        handler.removeCallbacks(autoAdvance)
        if (items.size > 1) handler.postDelayed(autoAdvance, 14000)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(autoAdvance)
        super.onDetachedFromWindow()
    }
}
