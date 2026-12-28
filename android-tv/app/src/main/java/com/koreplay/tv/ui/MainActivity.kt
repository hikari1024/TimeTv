package com.koreplay.tv.ui
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.koreplay.tv.R
import com.koreplay.tv.data.HomeData
import com.koreplay.tv.data.MediaItem
import com.koreplay.tv.data.MediaRow
import com.koreplay.tv.data.SettingsStore
import com.koreplay.tv.data.TmdbRepository
import com.koreplay.tv.ui.widgets.HeroCarouselView
import com.koreplay.tv.ui.widgets.MediaRowView
import com.koreplay.tv.ui.widgets.TopNavBar
import com.koreplay.tv.ui.asFocusCard
import com.koreplay.tv.ui.dp
import com.koreplay.tv.ui.enableTvScrollContainer

class MainActivity : BaseTvActivity() {

    private lateinit var nav: TopNavBar
    private lateinit var scrollView: ScrollView
    private lateinit var content: LinearLayout
    private lateinit var hero: HeroCarouselView
    private lateinit var rowsBox: LinearLayout
    private lateinit var loading: ProgressBar
    private lateinit var errorBox: LinearLayout
    private lateinit var errorMessage: TextView
    private lateinit var retryButton: Button
    private lateinit var root: FrameLayout
    private var currentTab = 0
    private var restoreRow = 0
    private var restoreCol = 0
    /** 记录上次加载时的 Key，用于从设置页返回后自动刷新 */
    private var keySnapshot = ""
    private var autoPromptDone = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentTab = SettingsStore.homeTab()
        restoreRow = SettingsStore.focusRow()
        restoreCol = SettingsStore.focusCol()
        keySnapshot = SettingsStore.apiKey()

        root = FrameLayout(this).apply { setBackgroundColor(getColor(R.color.tv_bg)) }
        setContentView(root)

        nav = TopNavBar(this).apply {
            setSelected(currentTab)
            onTabClick = { index -> handleTab(index) }
        }
        root.addView(nav, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(64f)).apply {
            gravity = Gravity.TOP
        })

        scrollView = ScrollView(this).apply { enableTvScrollContainer() }
        root.addView(scrollView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ).apply { topMargin = dp(64f) })

        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scrollView.addView(content, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        hero = HeroCarouselView(this).apply {
            onPlay = { item -> openPlayer(item) }
            onWatchlist = { item ->
                val added = SettingsStore.toggleWatchlist(item)
                toast(if (added) "已加入我的片单" else "已从片单移除")
                updateHeroWatchlistButton(item)
            }
        }
        content.addView(hero, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(500f)
        ))

        rowsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        content.addView(rowsBox, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val hint = TextView(this).apply {
            text = getString(R.string.hint_dpad)
            textSize = 13f
            setTextColor(getColor(R.color.tv_text_muted))
            gravity = Gravity.CENTER
            setPadding(0, dp(16f), 0, dp(40f))
        }
        content.addView(hint, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        loading = ProgressBar(this).apply { visibility = View.GONE }
        root.addView(loading, FrameLayout.LayoutParams(dp(44f), dp(44f)).apply { gravity = Gravity.CENTER })

        errorBox = buildErrorBox()
        root.addView(errorBox, FrameLayout.LayoutParams(dp(560f), dp(240f)).apply { gravity = Gravity.CENTER })

        loadTab(currentTab)
        // 首次启动无 Key：直接把用户带到填写界面，少按两次遥控器
        if (!SettingsStore.hasApiKey() && !autoPromptDone) {
            autoPromptDone = true
            root.post { openTmdbSetup() }
        }
    }

    override fun onResume() {
        super.onResume()
        val key = SettingsStore.apiKey()
        if (key != keySnapshot) {
            keySnapshot = key
            loadTab(currentTab)
        }
    }

    private fun openTmdbSetup() {
        startActivity(Intent(this, SettingsActivity::class.java)
            .putExtra(SettingsActivity.EXTRA_OPEN_TMDB, true))
    }

    private fun buildErrorBox(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(28f), dp(24f), dp(28f), dp(24f))
        setBackgroundColor(getColor(R.color.tv_surface))
        visibility = View.GONE
        elevation = dp(12f).toFloat()

        errorMessage = TextView(context).apply {
            textSize = 16f
            setTextColor(getColor(R.color.tv_text_primary))
            gravity = Gravity.CENTER
        }
        addView(errorMessage, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(24f) })

        val buttons = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        addView(buttons, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        retryButton = Button(context).apply {
            text = "重试"
            isFocusable = true
            asFocusCard(1.06f)
            setOnClickListener { loadTab(currentTab) }
        }
        val settings = Button(context).apply {
            text = "填写 Key"
            asFocusCard(1.06f)
            setOnClickListener { openTmdbSetup() }
        }
        buttons.addView(retryButton, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { rightMargin = dp(12f) })
        buttons.addView(settings)
    }

    private fun handleTab(index: Int) {
        nav.setSelected(index)
        if (index == 3) {
            startActivity(Intent(this, SearchActivity::class.java))
            nav.setSelected(currentTab)
            return
        }
        if (index == 4) {
            startActivity(Intent(this, WatchlistActivity::class.java))
            nav.setSelected(currentTab)
            return
        }
        if (index == 5) {
            startActivity(Intent(this, SettingsActivity::class.java))
            nav.setSelected(currentTab)
            return
        }
        currentTab = index
        restoreRow = 0
        restoreCol = 0
        loadTab(index)
    }

    private fun loadTab(tab: Int) {
        errorBox.visibility = View.GONE
        loading.visibility = View.VISIBLE
        rowsBox.removeAllViews()
        if (!SettingsStore.hasApiKey()) {
            loading.visibility = View.GONE
            showError(getString(R.string.tmdb_first_run_hint))
            return
        }
        when (tab) {
            0 -> TmdbRepository.loadHome(
                onSuccess = { data -> loading.visibility = View.GONE; render(data.hero, data.rows) },
                onError = { e -> loading.visibility = View.GONE; showError(friendlyError(e)) }
            )
            else -> {
                val kind = if (tab == 1) "movie" else "tv"
                TmdbRepository.loadCategory(kind,
                    onSuccess = { rows ->
                        loading.visibility = View.GONE
                        val heroItems = rows.flatMap { it.items }.filter { it.backdropPath != null }.distinctBy { it.id }.take(8)
                        render(heroItems, rows)
                    },
                    onError = { e -> loading.visibility = View.GONE; showError(friendlyError(e)) }
                )
            }
        }
    }

    private fun showError(message: String) {
        errorMessage.text = message
        errorBox.visibility = View.VISIBLE
        retryButton.requestFocus()
    }

    private fun render(heroItems: List<MediaItem>, rows: List<MediaRow>) {
        hero.submit(heroItems, 0)
        hero.onCurrentChange = { index ->
            heroItems.getOrNull(index)?.let { updateHeroWatchlistButton(it) }
        }
        heroItems.firstOrNull()?.let { updateHeroWatchlistButton(it) }

        rowsBox.removeAllViews()
        rows.forEach { row ->
            val view = MediaRowView(this).apply {
                bind(row) { item -> openDetail(item) }
            }
            rowsBox.addView(view, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        scrollView.post {
            if (restoreRow == 0 && restoreCol == 0) {
                hero.requestFocus()
            } else {
                val rowView = rowsBox.getChildAt(restoreRow - 1) as? MediaRowView
                val rv = rowView?.findViewById<RecyclerView>(R.id.media_row_recycler)
                rv?.post {
                    (rv.findViewHolderForAdapterPosition(restoreCol)?.itemView
                        ?: rv.findViewHolderForAdapterPosition(0)?.itemView)?.requestFocus()
                } ?: hero.requestFocus()
            }
        }
    }

    private fun updateHeroWatchlistButton(item: MediaItem) {
        val label = if (SettingsStore.isInWatchlist(item.mediaType, item.id)) "✓  已加入片单" else "＋  我的片单"
        hero.setWatchlistLabel(label)
    }

    override fun onPause() {
        super.onPause()
        val focused = currentFocus ?: return
        var rowIndex = 0
        var colIndex = 0
        var v: View? = focused
        while (v != null && v !== content) {
            val parent = v.parent as? View
            if (parent === rowsBox) {
                rowIndex = rowsBox.indexOfChild(v) + 1
                val rv = v.findViewById<RecyclerView>(R.id.media_row_recycler)
                colIndex = rv?.getChildAdapterPosition(focused)?.coerceAtLeast(0) ?: 0
                break
            }
            v = parent
        }
        SettingsStore.saveHomeState(currentTab, rowIndex, colIndex)
    }

    override fun onResume() {
        super.onResume()
        if (::hero.isInitialized) hero.currentItem()?.let { updateHeroWatchlistButton(it) }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) return doubleBackToExit(keyCode, event)
        return super.onKeyDown(keyCode, event)
    }
}
