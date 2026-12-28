package com.koreplay.tv.ui
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.graphics.Color
import android.os.Bundle
import android.graphics.Typeface
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.koreplay.tv.R
import com.koreplay.tv.data.SettingsStore
import com.koreplay.tv.data.TmdbRepository
import com.koreplay.tv.ui.widgets.TvKeyboardView
import com.koreplay.tv.ui.asFocusCard
import com.koreplay.tv.ui.dp

class SettingsActivity : BaseTvActivity() {

    companion object {
        /** 首次启动或 Key 失效时，直接打开 TMDB Key 编辑器，减少遥控器操作 */
        const val EXTRA_OPEN_TMDB = "open_tmdb_editor"
    }

    private lateinit var root: FrameLayout
    private lateinit var rowsBox: LinearLayout
    private lateinit var editor: FrameLayout
    private lateinit var keyboard: TvKeyboardView
    private lateinit var statusView: TextView
    private var editingKey = ""
    private var editorTitle = ""
    private var validating = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this).apply { setBackgroundColor(getColor(R.color.tv_bg)) }
        setContentView(root)

        val scroll = android.widget.ScrollView(this)
        root.addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(56f), dp(28f), dp(56f), dp(60f))
        }
        scroll.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val back = Button(this).apply {
            text = "←  返回首页"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(dp(18f), dp(8f), dp(18f), dp(8f))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(Color.parseColor("#2A3040")); cornerRadius = dp(6f).toFloat()
            }
            asFocusCard(1.06f)
            setOnClickListener { finish() }
        }
        content.addView(back, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { bottomMargin = dp(20f) })

        content.addView(TextView(this).apply {
            text = "设置"
            textSize = 34f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { bottomMargin = dp(24f) })

        rowsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(rowsBox, LinearLayout.LayoutParams(dp(980f), LinearLayout.LayoutParams.WRAP_CONTENT))

        buildRows()
        buildEditor()
        back.requestFocus()

        if (intent.getBooleanExtra(EXTRA_OPEN_TMDB, false)) {
            root.post {
                openEditor("tmdb", getString(R.string.settings_tmdb_title), SettingsStore.userApiKey())
                statusView.text = getString(R.string.tmdb_first_run_hint)
                statusView.setTextColor(getColor(R.color.tv_accent_soft))
            }
        }
    }

    private fun buildRows() {
        rowsBox.removeAllViews()
        addRow(getString(R.string.settings_tmdb_title), getString(R.string.settings_tmdb_desc),
            SettingsStore.apiKeyMasked()) {
            openEditor("tmdb", getString(R.string.settings_tmdb_title), SettingsStore.userApiKey())
        }
        addRow(getString(R.string.settings_source_title), getString(R.string.settings_source_desc),
            if (SettingsStore.playbackTemplate().isBlank()) "未配置" else "已配置") {
            openEditor("source", getString(R.string.settings_source_title), SettingsStore.playbackTemplate())
        }
        addRow(getString(R.string.settings_region_title), "影响热门榜与上映地区", SettingsStore.region()) {
            val regions = listOf("CN", "US", "JP", "KR", "GB", "FR")
            val next = regions[(regions.indexOf(SettingsStore.region()) + 1) % regions.size]
            SettingsStore.setRegion(next)
            buildRows()
            rowsBox.getChildAt(2)?.requestFocus()
        }
        addRow(getString(R.string.settings_lang_title), "TMDB 元数据语言", SettingsStore.language()) {
            val next = if (SettingsStore.language() == "zh-CN") "en-US" else "zh-CN"
            SettingsStore.setLanguage(next)
            buildRows()
            rowsBox.getChildAt(3)?.requestFocus()
        }
        addRow(getString(R.string.settings_quality_title), "海报与剧照画质",
            if (SettingsStore.highQuality()) "原图 (original)" else "高清 (w500 / w1280)") {
            SettingsStore.setHighQuality(!SettingsStore.highQuality())
            buildRows()
            rowsBox.getChildAt(4)?.requestFocus()
        }
        addRow(getString(R.string.settings_about_title), getString(R.string.settings_about_desc), "v1.0.0-tv") {
            toast("基于 Koreplay-site 构建的 Android TV 客户端（32 位兼容）")
        }
    }

    private fun addRow(title: String, desc: String, value: String, onClick: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20f), dp(16f), dp(20f), dp(16f))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(getColor(R.color.tv_surface)); cornerRadius = dp(8f).toFloat()
            }
            isFocusable = true
            asFocusCard(1.02f)
            setOnClickListener { onClick() }
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        row.addView(texts, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))

        texts.addView(TextView(this).apply {
            this.text = title
            textSize = 17f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
        })
        texts.addView(TextView(this).apply {
            this.text = desc
            textSize = 12f
            setTextColor(getColor(R.color.tv_text_secondary))
        })
        row.addView(TextView(this).apply {
            this.text = value
            textSize = 14f
            setTextColor(getColor(R.color.tv_accent_soft))
            setTypeface(Typeface.DEFAULT_BOLD)
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { leftMargin = dp(20f) })

        rowsBox.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(10f) })
    }

    private fun buildEditor() {
        editor = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#E6000000"))
            visibility = View.GONE
        }
        root.addView(editor, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(28f), dp(24f), dp(28f), dp(24f))
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(getColor(R.color.tv_surface)); cornerRadius = dp(12f).toFloat()
            }
        }
        editor.addView(panel, FrameLayout.LayoutParams(dp(980f), WRAP_CONTENT).apply { gravity = Gravity.CENTER })

        val title = TextView(this).apply {
            id = R.id.editor_title
            textSize = 24f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
        }
        panel.addView(title, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(8f) })

        statusView = TextView(this).apply {
            id = R.id.editor_status
            textSize = 13f
            setTextColor(getColor(R.color.tv_text_secondary))
            setPadding(dp(14f), 0, dp(14f), dp(8f))
        }
        panel.addView(statusView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        keyboard = TvKeyboardView(this).apply { onSubmit = { commitEditor() } }
        panel.addView(keyboard, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(16f) })

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        panel.addView(actions, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        actions.addView(Button(this).apply {
            text = "保存"
            asFocusCard(1.06f)
            setOnClickListener { commitEditor() }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(12f) })
        actions.addView(Button(this).apply {
            id = R.id.editor_toggle_mask
            text = "显示/隐藏"
            asFocusCard(1.06f)
            setOnClickListener {
                keyboard.maskInput = !keyboard.maskInput
                keyboard.setText(keyboard.text())
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(12f) })
        actions.addView(Button(this).apply {
            id = R.id.editor_clear
            text = "清除"
            asFocusCard(1.06f)
            setOnClickListener {
                keyboard.setText("")
                statusView.text = "已清空，按保存将清除此项配置"
                statusView.setTextColor(getColor(R.color.tv_text_secondary))
            }
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(12f) })
        actions.addView(Button(this).apply {
            text = "取消"
            asFocusCard(1.06f)
            setOnClickListener { editor.visibility = View.GONE }
        })
    }

    private fun openEditor(key: String, title: String, initial: String) {
        editingKey = key
        editorTitle = title
        editor.findViewById<TextView>(R.id.editor_title).text = title
        statusView.text = if (key == "tmdb") "Key 仅保存在本机，不会上传到任何服务器" else ""
        statusView.setTextColor(getColor(R.color.tv_text_secondary))
        keyboard.maskInput = key == "tmdb"
        keyboard.setText(initial)
        editor.findViewById<View>(R.id.editor_toggle_mask).visibility =
            if (key == "tmdb") View.VISIBLE else View.GONE
        editor.visibility = View.VISIBLE
        keyboard.post { keyboard.requestFocus() }
    }

    private fun commitEditor() {
        if (validating) return
        val value = keyboard.text().trim()
        when (editingKey) {
            "source" -> {
                SettingsStore.setPlaybackTemplate(value)
                finishEditor("$editorTitle 已保存")
            }
            "tmdb" -> commitTmdbKey(value)
        }
    }

    private fun commitTmdbKey(value: String) {
        // 清空 = 清除用户自设 Key（回落到 buildConfig 注入值，通常为空）
        if (value.isBlank()) {
            SettingsStore.clearApiKey()
            finishEditor("已清除 TMDB API Key")
            return
        }
        // TMDB v3 Key 固定为 32 位十六进制字符串
        if (!Regex("[0-9a-fA-F]{32}").matches(value)) {
            statusView.text = "格式不正确：v3 API Key 应为 32 位十六进制字符"
            statusView.setTextColor(Color.parseColor("#FF6B6B"))
            return
        }
        validating = true
        statusView.text = "正在连接 TMDB 验证 Key…"
        statusView.setTextColor(getColor(R.color.tv_accent_soft))
        TmdbRepository.validateApiKey(value) { state, message ->
            validating = false
            when (state) {
                TmdbRepository.KEY_INVALID -> {
                    statusView.text = message
                    statusView.setTextColor(Color.parseColor("#FF6B6B"))
                    toast(message)
                    return@validateApiKey
                }
                else -> {
                    // 有效或网络不可达：都先本地保存，网络恢复后首页会自动重试
                    SettingsStore.setApiKey(value)
                    finishEditor("TMDB API Key：$message")
                }
            }
        }
    }

    private fun finishEditor(message: String) {
        editor.visibility = View.GONE
        toast(message)
        buildRows()
        setResult(RESULT_OK)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (editor.visibility == View.VISIBLE) {
            if (keyCode == KeyEvent.KEYCODE_BACK) { editor.visibility = View.GONE; return true }
            val navKeys = setOf(
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER
            )
            if (keyCode !in navKeys && keyboard.hasFocus()) return keyboard.handlePhysicalKey(keyCode)
        }
        return super.onKeyDown(keyCode, event)
    }
}
