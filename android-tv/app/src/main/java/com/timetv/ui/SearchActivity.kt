package com.timetv.ui
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.timetv.R
import com.timetv.data.MediaItem
import com.timetv.data.SettingsStore
import com.timetv.data.SourceRepository
import com.timetv.data.SourceStore
import com.timetv.data.TmdbRepository
import com.timetv.ui.widgets.MediaCardView
import com.timetv.ui.asFocusCard
import com.timetv.ui.dp

class SearchActivity : BaseTvActivity() {

    private lateinit var input: EditText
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
            setPadding(dp(48f), dp(12f), dp(48f), dp(12f))
            setBackgroundColor(getColor(R.color.tv_surface))
        }
        root.addView(header, FrameLayout.LayoutParams(MATCH_PARENT, dp(76f)).apply { gravity = Gravity.TOP })

        val back = Button(this).apply {
            text = "←  返回"
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(14f), dp(6f), dp(14f), dp(6f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2A3040")); cornerRadius = dp(6f).toFloat()
            }
            asFocusCard(1.06f)
            setOnClickListener { finish() }
        }
        header.addView(back, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(24f) })

        header.addView(TextView(this).apply {
            text = "搜索影视"
            textSize = 22f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(24f) })

        input = EditText(this).apply {
            id = R.id.editor_input
            hint = getString(R.string.search_hint)
            setHintTextColor(Color.parseColor("#7A8296"))
            textSize = 17f
            setTextColor(Color.WHITE)
            setSingleLine(true)
            isFocusable = true
            isFocusableInTouchMode = true
            imeOptions = EditorInfo.IME_ACTION_DONE
            setPadding(dp(16f), dp(12f), dp(16f), dp(12f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#11151F"))
                cornerRadius = dp(8f).toFloat()
                setStroke(dp(2f), Color.parseColor("#3A4356"))
            }
            setOnFocusChangeListener { _, focused ->
                (background as? GradientDrawable)?.setStroke(
                    dp(2f), Color.parseColor(if (focused) "#E50914" else "#3A4356")
                )
            }
            setOnClickListener { showIme() }
            setOnKeyListener { _, code, ev ->
                if (ev.action == android.view.KeyEvent.ACTION_DOWN &&
                    code == android.view.KeyEvent.KEYCODE_DPAD_DOWN
                ) {
                    // 显式把焦点从输入框下移到结果区，避免被输入框的光标逻辑吞掉
                    val first = results.findViewHolderForAdapterPosition(0)?.itemView
                    if (first != null) { first.requestFocus(); true } else false
                } else false
            }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_GO) {
                    handler.removeCallbacks(debounce)
                    performSearch(text.toString(), focusResults = true)
                    true
                } else false
            }
        }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                statusView.text = ""
                handler.removeCallbacks(debounce)
                debounce = Runnable { performSearch(s?.toString().orEmpty()) }
                handler.postDelayed(debounce, 450)
            }
        })
        header.addView(input, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(body, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { topMargin = dp(76f) })

        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(48f), dp(14f), dp(48f), dp(8f))
            gravity = Gravity.CENTER_VERTICAL
        }
        body.addView(statusRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        statusView = TextView(this).apply {
            textSize = 14f
            setTextColor(getColor(R.color.tv_text_secondary))
        }
        statusRow.addView(statusView, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        progress = ProgressBar(this).apply { visibility = android.view.View.GONE }
        statusRow.addView(progress, LinearLayout.LayoutParams(dp(28f), dp(28f)))

        results = RecyclerView(this).apply {
            layoutManager = GridLayoutManager(this@SearchActivity, 5, GridLayoutManager.VERTICAL, false)
            clipToPadding = false
            setPadding(dp(48f), dp(8f), dp(48f), dp(40f))
        }
        body.addView(results, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))

        results.adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: android.view.ViewGroup, viewType: Int): RecyclerView.ViewHolder =
                object : RecyclerView.ViewHolder(MediaCardView(parent.context)) {}

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                val item = items[position]
                (holder.itemView as MediaCardView).bind(item)
                holder.itemView.setOnClickListener { openDetail(item) }
            }

            override fun getItemCount(): Int = items.size
        }

        intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
            input.setText(it)
            input.setSelection(input.text.length)
        }
        input.post {
            input.requestFocus()
            showIme()
        }
    }

    private fun showIme() {
        input.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun performSearch(query: String, focusResults: Boolean = false) {
        if (query.isBlank()) {
            items = emptyList()
            results.adapter?.notifyDataSetChanged()
            statusView.text = ""
            return
        }
        progress.visibility = android.view.View.VISIBLE
        statusView.text = "搜索中…"
        val onSuccess = { found: List<MediaItem> ->
            progress.visibility = android.view.View.GONE
            items = found
            results.adapter?.notifyDataSetChanged()
            statusView.text = if (found.isEmpty()) "没有找到「$query」相关内容" else "找到 ${found.size} 个结果"
            if (focusResults && found.isNotEmpty()) {
                results.post { results.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
            }
            Unit
        }
        val onError = { e: Exception ->
            progress.visibility = android.view.View.GONE
            statusView.text = friendlyError(e)
            Unit
        }
        val site = SourceStore.activeSite()
        when {
            site != null -> SourceRepository.search(site, query, onSuccess, onError)
            SettingsStore.hasApiKey() -> TmdbRepository.search(query, onSuccess, onError)
            else -> {
                progress.visibility = android.view.View.GONE
                statusView.text = "请先在「设置 → 内容源订阅」配置内容源"
            }
        }
    }
}
