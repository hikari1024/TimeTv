package com.koreplay.tv.ui
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.koreplay.tv.R
import com.koreplay.tv.data.MediaItem
import com.koreplay.tv.data.TmdbRepository
import com.koreplay.tv.ui.widgets.MediaCardView
import com.koreplay.tv.ui.widgets.TvKeyboardView
import com.koreplay.tv.ui.asFocusCard
import com.koreplay.tv.ui.dp

class SearchActivity : BaseTvActivity() {

    private lateinit var keyboard: TvKeyboardView
    private lateinit var results: RecyclerView
    private lateinit var statusView: TextView
    private lateinit var progress: ProgressBar
    private val handler = Handler(Looper.getMainLooper())
    private var debounce = Runnable {}
    private var items: List<MediaItem> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { setBackgroundColor(getColor(R.color.tv_bg)) }
        setContentView(root)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(48f), dp(16f), dp(48f), dp(12f))
            setBackgroundColor(getColor(R.color.tv_surface))
        }
        root.addView(header, FrameLayout.LayoutParams(MATCH_PARENT, dp(64f)).apply { gravity = Gravity.TOP })

        val back = Button(this).apply {
            text = "←  返回"
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#2A3040")); cornerRadius = dp(6f).toFloat()
            }
            asFocusCard(1.06f)
            setOnClickListener { finish() }
        }
        header.addView(back, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(24f) })

        val title = TextView(this).apply {
            text = "搜索影视"
            textSize = 22f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        header.addView(title, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(24f) })

        statusView = TextView(this).apply {
            textSize = 14f
            setTextColor(getColor(R.color.tv_text_secondary))
        }
        header.addView(statusView, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(48f), dp(24f), dp(48f), dp(24f))
        }
        root.addView(body, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { topMargin = dp(64f) })

        keyboard = TvKeyboardView(this).apply {
            onTextChange = { text ->
                statusView.text = ""
                handler.removeCallbacks(debounce)
                debounce = Runnable { performSearch(text) }
                handler.postDelayed(debounce, 350)
            }
            onSubmit = { text ->
                handler.removeCallbacks(debounce)
                performSearch(text, focusResults = true)
            }
        }
        body.addView(keyboard, LinearLayout.LayoutParams(dp(640f), MATCH_PARENT))

        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(right, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { leftMargin = dp(28f) })

        progress = ProgressBar(this).apply { visibility = View.GONE }
        right.addView(progress, LinearLayout.LayoutParams(dp(40f), dp(40f)).apply { gravity = Gravity.CENTER })

        results = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@SearchActivity, 4, GridLayoutManager.VERTICAL, false)
            clipToPadding = false
            setPadding(0, 0, 0, dp(40f))
        }
        right.addView(results, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        results.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
                object : RecyclerView.ViewHolder(MediaCardView(parent.context)) {}

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val item = items[position]
                (holder.itemView as MediaCardView).bind(item)
                holder.itemView.setOnClickListener { openDetail(item) }
            }

            override fun getItemCount(): Int = items.size
        }

        intent.getStringExtra(Intent.EXTRA_TEXT)?.let { keyboard.setText(it) }
        keyboard.post { keyboard.requestFocus() }
    }

    private fun performSearch(query: String, focusResults: Boolean = false) {
        if (query.isBlank()) {
            items = emptyList()
            results.adapter?.notifyDataSetChanged()
            statusView.text = ""
            return
        }
        progress.visibility = View.VISIBLE
        statusView.text = "搜索中…"
        TmdbRepository.search(query,
            onSuccess = { found ->
                progress.visibility = View.GONE
                items = found
                results.adapter?.notifyDataSetChanged()
                statusView.text = if (found.isEmpty()) "没有找到「$query」相关内容" else "找到 ${found.size} 个结果"
                if (focusResults && found.isNotEmpty()) {
                    results.post { results.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
                }
            },
            onError = { e ->
                progress.visibility = View.GONE
                statusView.text = friendlyError(e)
            }
        )
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) return super.onKeyDown(keyCode, event)
        val navKeys = setOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER
        )
        if (keyCode !in navKeys && keyboard.hasFocus()) {
            return keyboard.handlePhysicalKey(keyCode)
        }
        return super.onKeyDown(keyCode, event)
    }
}
