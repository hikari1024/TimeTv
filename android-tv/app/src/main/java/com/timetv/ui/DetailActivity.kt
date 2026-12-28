package com.timetv.ui
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.timetv.R
import com.timetv.data.EpisodeInfo
import com.timetv.data.MediaDetail
import com.timetv.data.MediaItem
import com.timetv.data.MediaRow
import com.timetv.data.PlayGroup
import com.timetv.data.SettingsStore
import com.timetv.data.SourceRepository
import com.timetv.data.SourceStore
import com.timetv.data.TmdbRepository
import com.timetv.data.VodDetail
import com.timetv.ui.widgets.BackdropCardView
import com.timetv.ui.widgets.CastCardView
import com.timetv.ui.widgets.EpisodeCardView
import com.timetv.ui.widgets.MediaRowView
import com.timetv.ui.asFocusCard
import com.timetv.ui.dp
import com.timetv.ui.enableTvFocusScroll
import com.timetv.ui.enableTvScrollContainer
import com.timetv.ui.roundCorners

class DetailActivity : BaseTvActivity() {

    companion object {
        const val EXTRA_TYPE = "type"
        const val EXTRA_ID = "id"
        const val EXTRA_ITEM = "item"
        const val EXTRA_TITLE = "title"
        const val EXTRA_POSTER = "poster"
        const val EXTRA_SITE = "site"
        const val EXTRA_VOD_ID = "vod_id"
    }

    private var type = "movie"
    private var id = -1
    private var sourceKey = ""
    private var vodId = ""
    private var fallbackTitle = ""
    private lateinit var root: FrameLayout
    private lateinit var scrollView: ScrollView
    private lateinit var content: LinearLayout
    private lateinit var backdrop: ImageView
    private lateinit var poster: ImageView
    private lateinit var titleView: TextView
    private lateinit var taglineView: TextView
    private lateinit var metaView: TextView
    private lateinit var overviewView: TextView
    private lateinit var playButton: Button
    private lateinit var listButton: Button
    private lateinit var trailerButton: Button
    private lateinit var loading: ProgressBar
    private lateinit var sections: LinearLayout
    private lateinit var lightbox: FrameLayout
    private lateinit var lightboxImage: ImageView
    private lateinit var lightboxCounter: TextView

    private var detail: MediaDetail? = null
    private var lightboxPaths: List<String> = emptyList()
    private var lightboxIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = intent.getStringExtra(EXTRA_TYPE) ?: "movie"
        id = intent.getIntExtra(EXTRA_ID, -1)
        sourceKey = intent.getStringExtra(EXTRA_SITE).orEmpty()
        vodId = intent.getStringExtra(EXTRA_VOD_ID).orEmpty()
        fallbackTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        if (id < 0) { finish(); return }

        root = FrameLayout(this).apply { setBackgroundColor(getColor(R.color.tv_bg)) }
        setContentView(root)

        scrollView = ScrollView(this).apply { enableTvScrollContainer() }
        root.addView(scrollView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scrollView.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        buildHero()
        sections = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(56f), dp(18f), dp(56f), dp(60f))
        }
        content.addView(sections, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        loading = ProgressBar(this).apply { visibility = View.VISIBLE }
        root.addView(loading, FrameLayout.LayoutParams(dp(44f), dp(44f)).apply { gravity = Gravity.CENTER })

        buildLightbox()
        load()
    }

    private fun buildHero() {
        val hero = FrameLayout(this).apply { layoutParams = FrameLayout.LayoutParams(MATCH_PARENT, dp(470f)) }
        content.addView(hero, LinearLayout.LayoutParams(MATCH_PARENT, dp(470f)))

        backdrop = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.parseColor("#1A1E28"))
        }
        hero.addView(backdrop, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        hero.addView(View(this).apply { background = getDrawable(R.drawable.scrim_left) },
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        hero.addView(View(this).apply { background = getDrawable(R.drawable.scrim_bottom) },
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        val back = Button(this).apply {
            text = "←  返回"
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(dp(16f), dp(6f), dp(16f), dp(6f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#88000000")); cornerRadius = dp(6f).toFloat()
            }
            asFocusCard(1.06f)
            setOnClickListener { finish() }
        }
        hero.addView(back, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            leftMargin = dp(48f); topMargin = dp(24f)
        })

        poster = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            roundCorners(10f)
            elevation = dp(18f).toFloat()
        }
        hero.addView(poster, FrameLayout.LayoutParams(dp(208f), dp(310f)).apply {
            gravity = Gravity.BOTTOM or Gravity.END
            rightMargin = dp(56f); bottomMargin = dp(32f)
        })

        val info = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(56f), 0, dp(300f), dp(34f))
            gravity = Gravity.BOTTOM or Gravity.START
        }
        hero.addView(info, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        titleView = TextView(this).apply {
            textSize = 42f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
            setShadowLayer(10f, 0f, 2f, Color.parseColor("#99000000"))
        }
        info.addView(titleView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(6f) })

        taglineView = TextView(this).apply {
            textSize = 15f
            setTextColor(Color.parseColor("#D5DAE5"))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        info.addView(taglineView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(10f) })

        metaView = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.parseColor("#F5C518"))
        }
        info.addView(metaView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(16f) })

        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        info.addView(actions, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        playButton = actionButton("▶  播放", Color.parseColor("#E50914"))
        listButton = actionButton("＋  加入片单", Color.parseColor("#33FFFFFF"))
        trailerButton = actionButton("▶  预告片", Color.parseColor("#33FFFFFF"))
        actions.addView(playButton, LinearLayout.LayoutParams(WRAP_CONTENT, dp(48f)).apply { rightMargin = dp(12f) })
        actions.addView(listButton, LinearLayout.LayoutParams(WRAP_CONTENT, dp(48f)).apply { rightMargin = dp(12f) })
        actions.addView(trailerButton, LinearLayout.LayoutParams(WRAP_CONTENT, dp(48f)))
    }

    private fun actionButton(text: String, color: Int): Button = Button(this).apply {
        this.text = text
        textSize = 14f
        setTextColor(Color.WHITE)
        setTypeface(Typeface.DEFAULT_BOLD)
        setPadding(dp(20f), 0, dp(20f), 0)
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(6f).toFloat() }
        asFocusCard(1.06f)
        roundCorners(6f)
    }

    private fun buildLightbox() {
        lightbox = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#F2000000"))
            visibility = View.GONE
            isFocusable = true
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        }
        root.addView(lightbox, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        lightboxImage = ImageView(this).apply { scaleType = ImageView.ScaleType.FIT_CENTER }
        lightbox.addView(lightboxImage, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        lightboxCounter = TextView(this).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setShadowLayer(6f, 0f, 0f, Color.BLACK)
        }
        lightbox.addView(lightboxCounter, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = dp(24f)
        })

        val hint = TextView(this).apply {
            text = "← → 切换剧照    ·    返回键关闭"
            textSize = 13f
            setTextColor(Color.parseColor("#CCCCCC"))
            gravity = Gravity.CENTER
        }
        lightbox.addView(hint, FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(24f)
        })
    }

    private fun load() {
        val site = if (sourceKey.isNotBlank()) SourceStore.site(sourceKey)?.takeIf { it.supported } else null
        if (site != null && vodId.isNotBlank()) {
            SourceRepository.loadDetail(site, vodId,
                onSuccess = { vod ->
                    loading.visibility = View.GONE
                    if (SettingsStore.hasApiKey()) enhanceThenRender(vod) else renderVod(vod)
                },
                onError = { e -> onLoadFailed(e) }
            )
        } else {
            TmdbRepository.loadDetail(type, id,
                onSuccess = { data ->
                    loading.visibility = View.GONE
                    detail = data
                    render(data)
                },
                onError = { e -> onLoadFailed(e) }
            )
        }
    }

    private fun onLoadFailed(e: Exception) {
        loading.visibility = View.GONE
        toast(friendlyError(e))
        titleView.text = fallbackTitle.ifBlank { "加载失败" }
        playButton.setOnClickListener { load() }
    }

    private fun renderVod(vod: VodDetail) {
        val d = MediaDetail(
            item = vod.item,
            tagline = vod.item.remarks,
            playGroups = vod.groups
        )
        detail = d
        render(d)
    }

    /** 若用户填了 TMDB Key，用标题匹配结果补充海报、剧照、演员与评分；失败不阻断观影 */
    private fun enhanceThenRender(vod: VodDetail) {
        TmdbRepository.search(vod.item.title,
            onSuccess = { found ->
                val match = found.firstOrNull()
                if (match == null) { renderVod(vod); return@search }
                TmdbRepository.loadDetail(match.mediaType, match.id,
                    onSuccess = { tmdb ->
                        val d = MediaDetail(
                            item = vod.item.copy(
                                posterPath = vod.item.posterPath ?: tmdb.item.posterPath,
                                backdropPath = vod.item.backdropPath ?: tmdb.item.backdropPath,
                                voteAverage = if (vod.item.voteAverage > 0) vod.item.voteAverage
                                else tmdb.item.voteAverage
                            ),
                            tagline = tmdb.tagline.ifBlank { vod.item.remarks },
                            runtime = tmdb.runtime,
                            genres = tmdb.genres,
                            status = tmdb.status,
                            cast = tmdb.cast,
                            videos = tmdb.videos,
                            backdrops = tmdb.backdrops,
                            seasons = tmdb.seasons,
                            similar = tmdb.similar,
                            playGroups = vod.groups
                        )
                        detail = d
                        render(d)
                    },
                    onError = { renderVod(vod) }
                )
            },
            onError = { renderVod(vod) }
        )
    }

    private fun render(d: MediaDetail) {
        val item = d.item
        titleView.text = item.title
        taglineView.text = d.tagline
        val parts = mutableListOf<String>()
        if (item.voteAverage > 0) parts.add("★ ${item.rating}")
        if (item.year.isNotBlank()) parts.add(item.year)
        if (d.runtime > 0) parts.add("${d.runtime} 分钟")
        if (d.genres.isNotEmpty()) parts.add(d.genres.take(3).joinToString(" / "))
        if (type == "tv" && item.seasonCount > 0) parts.add("${item.seasonCount} 季")
        metaView.text = parts.joinToString("    ")

        overviewView = TextView(this).apply {
            text = item.overview.ifBlank { "暂无简介" }
            textSize = 15f
            setTextColor(Color.parseColor("#D5DAE5"))
            lineHeight = dp(24f)
        }
        sections.addView(overviewView, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            bottomMargin = dp(22f)
        })

        TmdbRepository.backdropUrl(item.backdropPath, high = true)?.let { url ->
            backdrop.load(url) { placeholder(R.drawable.placeholder_poster); crossfade(true) }
        }
        TmdbRepository.posterUrl(item.posterPath)?.let { url ->
            poster.load(url) { placeholder(R.drawable.placeholder_poster); crossfade(true) }
        }

        updateWatchlistLabel(item)
        val firstEpisode = d.playGroups.firstOrNull()?.episodes?.firstOrNull()
        playButton.setOnClickListener {
            if (firstEpisode != null) {
                openPlayer(item, episodeTitle = firstEpisode.name, playUrl = firstEpisode.url)
            } else {
                openPlayer(item, season = 1, episode = 1, episodeTitle = "")
            }
        }
        listButton.setOnClickListener {
            val added = SettingsStore.toggleWatchlist(item)
            toast(if (added) "已加入我的片单" else "已从片单移除")
            updateWatchlistLabel(item)
        }
        trailerButton.setOnClickListener {
            val trailer = d.videos.firstOrNull { it.type.equals("Trailer", true) } ?: d.videos.firstOrNull()
            if (trailer == null) {
                toast("暂无预告片")
            } else {
                val intent = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=${trailer.key}"))
                try { startActivity(intent) } catch (_: Exception) { toast("本机无法打开 YouTube 预告片") }
            }
        }
        trailerButton.visibility = if (d.videos.isEmpty()) View.GONE else View.VISIBLE

        if (d.cast.isNotEmpty()) {
            sections.addView(sectionTitle("主要演员"), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            sections.addView(horizontalRow(d.cast, { CastCardView(this) }, { v, c, _ -> v.bind(c) }),
                LinearLayout.LayoutParams(MATCH_PARENT, dp(180f)).apply { bottomMargin = dp(16f) })
        }

        val backdrops = d.backdrops.ifEmpty { item.backdropPath?.let { listOf(it) } ?: emptyList() }
        if (backdrops.isNotEmpty()) {
            sections.addView(sectionTitle("高清剧照"), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            sections.addView(
                horizontalRow(backdrops, { BackdropCardView(this) }, { v, path, _ -> v.bind(path) }) { _, idx ->
                    showLightbox(backdrops, idx)
                },
                LinearLayout.LayoutParams(MATCH_PARENT, dp(210f)).apply { bottomMargin = dp(16f) }
            )
        }

        if (d.playGroups.isNotEmpty()) {
            renderPlayGroups(d)
        } else if (type == "tv" && d.seasons.isNotEmpty()) {
            renderEpisodes(d)
        }

        if (d.similar.isNotEmpty()) {
            sections.addView(sectionTitle("相似推荐"), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            val similarRow = MediaRowView(this).apply { bind(MediaRow("猜你喜欢", d.similar)) { openDetail(it) } }
            sections.addView(similarRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }

        scrollView.post { playButton.requestFocus() }
    }

    /** 内容源返回的播放线路与选集，点击直接播放真实地址 */
    private fun renderPlayGroups(d: MediaDetail) {
        val groups = d.playGroups
        val total = groups.sumOf { it.episodes.size }
        sections.addView(sectionTitle("选集 · $total 集 · ${groups.size} 条线路"),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val episodesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sections.addView(episodesBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        fun episodeChip(): TextView = TextView(this).apply {
            textSize = 14f
            setTextColor(Color.WHITE)
            setTypeface(Typeface.DEFAULT_BOLD)
            gravity = Gravity.CENTER
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(dp(14f), dp(10f), dp(14f), dp(10f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#232835")); cornerRadius = dp(8f).toFloat()
            }
            asFocusCard(1.08f)
            roundCorners(8f)
            layoutParams = RecyclerView.LayoutParams(dp(160f), dp(64f))
        }

        fun loadGroup(index: Int) {
            episodesBox.removeAllViews()
            val g = groups.getOrNull(index) ?: return
            if (g.episodes.isEmpty()) return
            val row = horizontalRow(
                g.episodes,
                { episodeChip() },
                { v, ep, _ -> v.text = ep.name }
            ) { ep, _ -> openPlayer(d.item, episodeTitle = ep.name, playUrl = ep.url) }
            episodesBox.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, dp(100f)))
        }

        if (groups.size > 1) {
            val chips = horizontalRow(groups, { episodeChip() }, { v, g, _ -> v.text = g.name }) { _, idx ->
                loadGroup(idx)
            }
            chips.setTag(R.id.tv_focus_scroll, 0.2f)
            sections.addView(chips, LinearLayout.LayoutParams(MATCH_PARENT, dp(90f))
                .apply { bottomMargin = dp(10f) })
        }
        loadGroup(0)
    }

    private fun renderEpisodes(d: MediaDetail) {
        sections.addView(sectionTitle("剧集"), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val validSeasons = d.seasons.filter { it.seasonNumber >= 0 }
        val episodesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        sections.addView(episodesBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        fun loadSeason(seasonNumber: Int) {
            episodesBox.removeAllViews()
            TmdbRepository.loadSeason(id, seasonNumber,
                onSuccess = { eps: List<EpisodeInfo> ->
                    if (eps.isNotEmpty()) {
                        episodesBox.addView(
                            horizontalRow(eps, { EpisodeCardView(this) }, { v, ep, _ -> v.bind(ep) }) { ep, _ ->
                                openPlayer(d.item, ep.seasonNumber, ep.episodeNumber, ep.name)
                            },
                            LinearLayout.LayoutParams(MATCH_PARENT, dp(260f))
                        )
                    }
                },
                onError = { toast(friendlyError(it)) }
            )
        }

        val seasonChips = horizontalRow(validSeasons, {
            TextView(this).apply {
                textSize = 14f
                setTextColor(Color.WHITE)
                setTypeface(Typeface.DEFAULT_BOLD)
                setPadding(dp(20f), dp(10f), dp(20f), dp(10f))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#232835")); cornerRadius = dp(8f).toFloat()
                }
                asFocusCard(1.08f)
                roundCorners(8f)
            }
        }, { v, s, _ -> v.text = s.name }) { s, _ -> loadSeason(s.seasonNumber) }

        seasonChips.setTag(R.id.tv_focus_scroll, 0.2f)
        sections.addView(seasonChips, LinearLayout.LayoutParams(MATCH_PARENT, dp(66f)).apply { bottomMargin = dp(10f) })

        // 默认加载第一季（跳过特别篇 season 0 若存在多季）
        val first = validSeasons.firstOrNull { it.seasonNumber > 0 } ?: validSeasons.first()
        loadSeason(first.seasonNumber)
    }

    private fun sectionTitle(text: String): TextView = TextView(this).apply {
        this.text = text
        textSize = 21f
        setTextColor(getColor(R.color.tv_text_primary))
        setTypeface(Typeface.DEFAULT_BOLD)
        setPadding(0, dp(12f), 0, dp(12f))
    }

    private fun <T, V : View> horizontalRow(
        items: List<T>,
        create: () -> V,
        bind: (V, T, Int) -> Unit,
        onClick: ((T, Int) -> Unit)? = null
    ): RecyclerView = RecyclerView(this).apply {
        layoutManager = LinearLayoutManager(this@DetailActivity, LinearLayoutManager.HORIZONTAL, false)
        setPadding(dp(48f), dp(8f), dp(48f), dp(12f))
        clipToPadding = false
        enableTvFocusScroll(0.4f)
        adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
                object : RecyclerView.ViewHolder(create()) {}

            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
                @Suppress("UNCHECKED_CAST")
                val v = holder.itemView as V
                bind(v, items[position], position)
                holder.itemView.setOnClickListener { onClick?.invoke(items[position], position) }
            }

            override fun getItemCount(): Int = items.size
        }
    }

    private fun updateWatchlistLabel(item: MediaItem) {
        listButton.text = if (SettingsStore.isInWatchlist(item.mediaType, item.id)) "✓  已加入片单" else "＋  加入片单"
    }

    private fun showLightbox(paths: List<String>, index: Int) {
        lightboxPaths = paths
        lightboxIndex = index
        lightbox.visibility = View.VISIBLE
        renderLightbox()
    }

    private fun renderLightbox() {
        val path = lightboxPaths.getOrNull(lightboxIndex) ?: return
        lightboxImage.load(TmdbRepository.backdropUrl(path, high = true)) {
            placeholder(R.drawable.placeholder_poster); crossfade(true)
        }
        lightboxCounter.text = "${lightboxIndex + 1} / ${lightboxPaths.size}"
    }

    private fun closeLightbox() {
        lightbox.visibility = View.GONE
        playButton.requestFocus()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (lightbox.visibility == View.VISIBLE) {
            when (keyCode) {
                KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                    closeLightbox(); return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (lightboxPaths.isNotEmpty()) {
                        lightboxIndex = (lightboxIndex - 1 + lightboxPaths.size) % lightboxPaths.size
                        renderLightbox()
                    }
                    return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (lightboxPaths.isNotEmpty()) {
                        lightboxIndex = (lightboxIndex + 1) % lightboxPaths.size
                        renderLightbox()
                    }
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
}
