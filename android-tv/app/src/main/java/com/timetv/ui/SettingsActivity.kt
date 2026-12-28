package com.timetv.ui
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.timetv.R
import com.timetv.data.SettingsStore
import com.timetv.data.SourceRepository
import com.timetv.data.SourceStore
import com.timetv.data.Subscription
import com.timetv.data.TmdbRepository
import com.timetv.ui.widgets.TvDialogHost

class SettingsActivity : BaseTvActivity() {

    companion object {
        /** 兼容旧入口；现在不再自动打开编辑器，必须由用户主动点击设置项 */
        const val EXTRA_OPEN_TMDB = "open_tmdb_editor"
    }

    private lateinit var root: FrameLayout
    private lateinit var rowsBox: LinearLayout
    private lateinit var dialogs: TvDialogHost
    private var validating = false
    private var importing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN)
        root = FrameLayout(this).apply { setBackgroundColor(getColor(R.color.tv_bg)) }
        setContentView(root)
        dialogs = TvDialogHost(this, root)

        val scroll = android.widget.ScrollView(this)
        root.addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(56f), dp(28f), dp(56f), dp(60f))
        }
        scroll.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val back = android.widget.Button(this).apply {
            text = "←  返回首页"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(dp(18f), dp(8f), dp(18f), dp(8f))
            background = GradientDrawable().apply {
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
        content.addView(rowsBox, LinearLayout.LayoutParams(dp(980f), WRAP_CONTENT))

        buildRows()
        back.requestFocus()
        // 不再根据 EXTRA_OPEN_TMDB 自动唤起任何弹窗：只在用户主动点击设置项时打开
    }

    private fun buildRows() {
        rowsBox.removeAllViews()
        addRow(getString(R.string.settings_active_source_title),
            getString(R.string.settings_active_source_desc),
            SourceStore.activeSite()?.name ?: "未配置") { pickSite() }
        addRow(getString(R.string.settings_subs_title),
            getString(R.string.settings_subs_desc),
            SourceStore.siteSummary()) { manageSubscriptions() }
        addRow(getString(R.string.settings_tmdb_title), getString(R.string.settings_tmdb_desc),
            SettingsStore.apiKeyMasked()) { openTmdbEditor() }
        addRow(getString(R.string.settings_source_title), getString(R.string.settings_source_desc),
            if (SettingsStore.playbackTemplate().isBlank()) "未配置" else "已配置") {
            dialogs.showInput(
                title = getString(R.string.settings_source_title),
                hint = "直链或带 {id} {type} {season} {episode} {title} 的模板",
                initial = SettingsStore.playbackTemplate(),
                status = "源已提供播放地址时此项仅作为回落"
            ) { value ->
                SettingsStore.setPlaybackTemplate(value)
                dialogs.dismiss()
                buildRows()
                toast("播放源模板已保存")
            }
        }
        addRow(getString(R.string.settings_region_title), "影响热门榜与上映地区", SettingsStore.region()) {
            val regions = listOf("CN", "US", "JP", "KR", "GB", "FR")
            val next = regions[(regions.indexOf(SettingsStore.region()) + 1) % regions.size]
            SettingsStore.setRegion(next)
            buildRows(); rowsBox.getChildAt(4)?.requestFocus()
        }
        addRow(getString(R.string.settings_lang_title), "TMDB 元数据语言", SettingsStore.language()) {
            val next = if (SettingsStore.language() == "zh-CN") "en-US" else "zh-CN"
            SettingsStore.setLanguage(next)
            buildRows(); rowsBox.getChildAt(5)?.requestFocus()
        }
        addRow(getString(R.string.settings_quality_title), "海报与剧照画质",
            if (SettingsStore.highQuality()) "原图 (original)" else "高清 (w500 / w1280)") {
            SettingsStore.setHighQuality(!SettingsStore.highQuality())
            buildRows(); rowsBox.getChildAt(6)?.requestFocus()
        }
        addRow(getString(R.string.settings_about_title), getString(R.string.settings_about_desc), "v0.0.1") {
            toast("TimeTv · 空壳影视客户端 v0.0.1（32 位兼容）")
        }
    }

    private fun addRow(title: String, desc: String, value: String, onClick: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(20f), dp(16f), dp(20f), dp(16f))
            background = GradientDrawable().apply {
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

    // ---------- 内容源 ----------

    private fun pickSite() {
        val all = SourceStore.sites()
        if (all.isEmpty()) {
            toast("请先添加内容源订阅")
            showAddSubscription()
            return
        }
        val labels = all.map {
            "${it.name}  ·  ${it.kindLabel}" + if (it.supported) "" else "  [当前版本不可加载]"
        }
        dialogs.showList("选择内容源", labels,
            "当前：${SourceStore.activeSite()?.name ?: "未选择"}") { idx ->
            val s = all.getOrNull(idx) ?: return@showList
            if (!s.supported) {
                toast("该站点是 ${s.kindLabel}，需要脚本运行时，当前版本无法加载")
                return@showList
            }
            SourceStore.setActiveSite(s.key)
            buildRows()
            setResult(RESULT_OK)
            toast("已切换到 ${s.name}")
        }
    }

    private fun manageSubscriptions() {
        val subs = SourceStore.subscriptions()
        val labels = subs.map { "${it.name.ifBlank { "订阅" }}  ·  ${it.url}" } +
            listOf("＋  添加订阅地址", "↻  刷新全部订阅")
        dialogs.showList("内容源订阅", labels,
            "支持 TVBox / 猫影视 / py 源配置；也支持直接填写单个 API 地址") { idx ->
            when {
                idx < subs.size -> subscriptionActions(subs[idx])
                idx == subs.size -> showAddSubscription()
                else -> refreshAll(subs)
            }
        }
    }

    private fun subscriptionActions(sub: Subscription) {
        dialogs.showList(sub.url, listOf("↻  刷新此订阅", "✕  删除此订阅", "返回"), sub.url) { act ->
            when (act) {
                0 -> refreshSubscription(sub.url)
                1 -> {
                    SourceStore.removeSubscription(sub.url)
                    buildRows()
                    setResult(RESULT_OK)
                    toast("已删除订阅")
                }
            }
        }
    }

    private fun showAddSubscription() {
        dialogs.showInput(
            title = "添加内容源订阅",
            hint = "https://... 配置订阅地址，或 api.php/provide/vod 接口地址",
            status = "仅保存在本机。猫源 / py 源配置可导入，脚本类站点会标注为需运行时。"
        ) { value -> addSubscription(value) }
    }

    private fun addSubscription(raw: String) {
        if (importing) return
        val value = raw.trim()
        if (value.isBlank()) {
            dialogs.setStatus("请输入订阅地址", true); return
        }
        if (!value.startsWith("http://", true) && !value.startsWith("https://", true)) {
            dialogs.setStatus("地址需以 http:// 或 https:// 开头", true); return
        }
        if (SourceStore.subscriptions().any { it.url == value }) {
            dialogs.setStatus("该订阅已存在，可在订阅管理里刷新", true); return
        }
        importing = true
        dialogs.setStatus("正在拉取并解析配置…")
        SourceRepository.fetchSubscription(value,
            onSuccess = { sites ->
                importing = false
                SourceStore.addSubscription(value)
                SourceStore.replaceSites(value, sites)
                dialogs.dismiss()
                buildRows()
                setResult(RESULT_OK)
                val usable = sites.count { it.supported }
                toast("已导入 $usable 个可加载站点 / 共 ${sites.size} 个")
            },
            onError = { e ->
                importing = false
                dialogs.setStatus("导入失败：${e.message ?: "未知错误"}", true)
            }
        )
    }

    private fun refreshSubscription(url: String) {
        toast("正在刷新订阅…")
        SourceRepository.fetchSubscription(url,
            onSuccess = { sites ->
                SourceStore.replaceSites(url, sites)
                buildRows()
                setResult(RESULT_OK)
                toast("已刷新：${sites.count { it.supported }} 个可加载站点")
            },
            onError = { e -> toast("刷新失败：${e.message ?: "未知错误"}") }
        )
    }

    private fun refreshAll(subs: List<Subscription>) {
        if (subs.isEmpty()) { toast("暂无订阅"); return }
        toast("正在刷新 ${subs.size} 个订阅…")
        var done = 0
        var ok = 0
        subs.forEach { sub ->
            SourceRepository.fetchSubscription(sub.url,
                onSuccess = { sites ->
                    SourceStore.replaceSites(sub.url, sites)
                    ok += sites.count { it.supported }
                    done++
                    if (done == subs.size) {
                        buildRows(); setResult(RESULT_OK)
                        toast("刷新完成：$ok 个可加载站点")
                    }
                },
                onError = {
                    done++
                    if (done == subs.size) {
                        buildRows(); setResult(RESULT_OK)
                        toast("刷新完成：$ok 个可加载站点（部分订阅失败）")
                    }
                }
            )
        }
    }

    // ---------- TMDB Key ----------

    private fun openTmdbEditor() {
        dialogs.showInput(
            title = getString(R.string.settings_tmdb_title),
            hint = "32 位十六进制 v3 API Key",
            initial = SettingsStore.userApiKey(),
            password = true,
            status = "Key 仅保存在本机，不会上传。留空保存可清除；可选填，用于补充海报与剧照。"
        ) { value -> commitTmdbKey(value) }
    }

    private fun commitTmdbKey(value: String) {
        if (validating) return
        val key = value.trim()
        if (key.isBlank()) {
            SettingsStore.clearApiKey()
            dialogs.dismiss()
            buildRows()
            setResult(RESULT_OK)
            toast("已清除 TMDB API Key")
            return
        }
        if (!Regex("[0-9a-fA-F]{32}").matches(key)) {
            dialogs.setStatus("格式不正确：v3 API Key 应为 32 位十六进制字符", true)
            return
        }
        validating = true
        dialogs.setStatus("正在连接 TMDB 验证 Key…")
        TmdbRepository.validateApiKey(key) { state, message ->
            validating = false
            if (state == TmdbRepository.KEY_INVALID) {
                dialogs.setStatus(message, true)
                return@validateApiKey
            }
            // 有效或网络不可达：都先本地保存，网络恢复后自动生效
            SettingsStore.setApiKey(key)
            dialogs.dismiss()
            buildRows()
            setResult(RESULT_OK)
            toast("TMDB API Key：$message")
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (dialogs.onKeyDown(keyCode, event)) return true
        return super.onKeyDown(keyCode, event)
    }
}
