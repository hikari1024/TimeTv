@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.timetv.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import com.timetv.R
import com.timetv.data.EpisodeInfo
import com.timetv.data.ImageResolver
import com.timetv.data.MediaDetail
import com.timetv.data.MediaItem
import com.timetv.data.MediaRow
import com.timetv.data.SettingsStore
import com.timetv.data.SourceRepository
import com.timetv.data.SourceStore
import com.timetv.data.TmdbRepository
import com.timetv.data.VodDetail
import com.timetv.ui.AppRouter
import com.timetv.ui.Screen
import com.timetv.ui.TvButton
import com.timetv.ui.TvCard
import com.timetv.ui.TvArtworkTitle
import com.timetv.ui.TvColors
import com.timetv.ui.TvFocus
import com.timetv.ui.TvLoading
import com.timetv.ui.TvMediaRow
import com.timetv.ui.TvRemoteImage
import com.timetv.ui.TvSafe
import com.timetv.ui.TvStateBox
import kotlinx.coroutines.delay

@Composable
fun DetailScreen(router: AppRouter, item: MediaItem, fromHome: Boolean = false) {
    val context = LocalContext.current
    var detail by remember { mutableStateOf<MediaDetail?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableIntStateOf(0) }
    var inWatchlist by remember { mutableStateOf(SettingsStore.isInWatchlist(item.mediaType, item.id)) }
    var lightbox by remember { mutableStateOf<List<String>?>(null) }
    var selectedGroup by remember { mutableIntStateOf(0) }
    var selectedSeason by remember { mutableIntStateOf(0) }
    var episodes by remember { mutableStateOf<List<EpisodeInfo>>(emptyList()) }
    var autoFallbackHandled by remember(item.key, retry) { mutableStateOf(false) }

    val playFocus = remember { FocusRequester() }

    LaunchedEffect(item.key, retry) {
        error = null
        detail = null
        val site = SourceStore.site(item.siteKey)?.takeIf { it.supported }
        if (site != null && item.vodId.isNotBlank()) {
            SourceRepository.loadDetail(site, item.vodId, fallback = item,
                onSuccess = { vod ->
                    // 先立刻展示站源详情（含海报/选集），TMDB 增强完成后再原位升级图片与元数据，
                    // 不让 TMDB 网络队列阻塞用户进入详情。
                    detail = vod.toMediaDetail()
                    if (SettingsStore.hasApiKey()) {
                        enhanceWithTmdb(vod,
                            onDone = { detail = it },
                            onError = {}
                        )
                    }
                },
                onError = { e -> error = friendlyLoadError(e) }
            )
        } else if (SettingsStore.hasApiKey()) {
            TmdbRepository.loadDetail(item.mediaType, item.id,
                onSuccess = { detail = it },
                onError = { e -> error = friendlyLoadError(e) }
            )
        } else {
            error = "该内容没有可用的详情页，请检查内容源配置"
        }
    }

    val d = detail
    LaunchedEffect(d?.item?.key, error) {
        if (d != null) runCatching { playFocus.requestFocus() }
    }

    // 首页海报只有站源元数据、没有任何播放线路时，按需求主动进入搜索页换源。
    // 搜索页只更换搜索源，不改写用户当前的首页内容源；返回时直接回到首页而不是回到无地址详情。
    LaunchedEffect(d?.playGroups, fromHome) {
        val current = d ?: return@LaunchedEffect
        if (!fromHome || autoFallbackHandled) return@LaunchedEffect
        if (current.playGroups.isNotEmpty() || SettingsStore.playbackTemplate().isNotBlank()) return@LaunchedEffect
        autoFallbackHandled = true
        delay(1200)
        router.toast("当前内容源中没有播放地址，正在切换搜索源")
        router.replace(Screen.Search(query = current.item.title, notice = "该内容源中没有播放地址"))
    }

    // 季切换时加载 TMDB 分集
    LaunchedEffect(d?.item?.key, selectedSeason) {
        val current = d ?: return@LaunchedEffect
        if (current.playGroups.isNotEmpty() || current.seasons.isEmpty()) return@LaunchedEffect
        val season = current.seasons.getOrNull(selectedSeason)?.seasonNumber ?: return@LaunchedEffect
        TmdbRepository.loadSeason(current.item.id, season,
            onSuccess = { episodes = it },
            onError = { episodes = emptyList() }
        )
    }

    when {
        d == null && error == null -> TvLoading("正在加载详情…")
        d == null -> TvStateBox(
            title = "详情加载失败",
            description = error.orEmpty(),
            actionLabel = "重试",
            onAction = { retry++ },
            actionFocus = playFocus
        )
        else -> {
            val detailData = d!!
            val firstEpisode = detailData.playGroups.firstOrNull()?.episodes?.firstOrNull()
            val noPlayableAddress = detailData.playGroups.isEmpty() &&
                SettingsStore.playbackTemplate().isBlank()
            val backdropChoice = ImageResolver.backdrop(detailData.item, SettingsStore.hasApiKey())
            val backdrop = TmdbRepository.backdropUrl(backdropChoice.primary, high = true)
            val fallbackBackdrop = TmdbRepository.backdropUrl(backdropChoice.fallback, high = true)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .background(TvColors.Bg)
            ) {
                // Hero 区：返回按钮 + 播放/收藏操作 + 标题元信息，构成清晰的纵向焦点路径
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(460.dp)
                ) {
                    TvRemoteImage(
                        primaryUrl = backdrop,
                        fallbackUrl = fallbackBackdrop,
                        contentDescription = detailData.item.title,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color(0x33000000), TvColors.Bg)
                                )
                            )
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(Color(0x99000000), Color(0x26000000), Color.Transparent)
                                )
                            )
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth(0.78f)
                            .align(Alignment.BottomStart)
                            .padding(start = TvSafe.Horizontal, bottom = 28.dp, top = 20.dp)
                    ) {
                        TvArtworkTitle(
                            logoUrl = TmdbRepository.logoUrl(
                                detailData.logoPath ?: detailData.item.tmdbLogoPath
                            ),
                            title = detailData.item.title,
                            width = 520.dp,
                            height = 132.dp,
                            fontSize = 38
                        )
                        if (detailData.tagline.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = detailData.tagline,
                                fontSize = 15.sp,
                                color = TvColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val meta = buildList {
                            if (detailData.item.voteAverage > 0) add("★ ${detailData.item.rating}")
                            if (detailData.item.year.isNotBlank()) add(detailData.item.year)
                            if (detailData.runtime > 0) add("${detailData.runtime} 分钟")
                            if (detailData.genres.isNotEmpty()) add(detailData.genres.take(3).joinToString(" / "))
                            if (detailData.item.remarks.isNotBlank()) add(detailData.item.remarks)
                        }.joinToString("   ·   ")
                        if (meta.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(text = meta, fontSize = 14.sp, color = TvColors.Gold)
                        }
                        if (noPlayableAddress) {
                            Spacer(Modifier.height(12.dp))
                            Column(
                                modifier = Modifier
                                    .background(TvColors.Accent.copy(alpha = 0.16f), TvFocus.SmallShape)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "该内容源中没有播放地址",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TvColors.TextPrimary
                                )
                                Text(
                                    text = "源只返回了影片信息，没有可播放的选集。",
                                    fontSize = 13.sp,
                                    color = TvColors.TextSecondary
                                )
                            }
                        }
                        Spacer(Modifier.height(20.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .focusGroup()
                                .focusRestorer { playFocus }
                        ) {
                            TvButton(
                                text = if (noPlayableAddress) "搜索其他源" else "▶  播放",
                                onClick = {
                                    if (noPlayableAddress) {
                                        router.push(
                                            Screen.Search(
                                                query = detailData.item.title,
                                                notice = "该内容源中没有播放地址"
                                            )
                                        )
                                    } else if (firstEpisode != null) {
                                        router.openPlayer(
                                            detailData.item,
                                            firstEpisode.name,
                                            firstEpisode.url,
                                            line = detailData.playGroups.firstOrNull()?.name.orEmpty()
                                        )
                                    } else {
                                        router.openPlayer(detailData.item, "", "")
                                    }
                                },
                                modifier = Modifier.focusRequester(playFocus),
                                primary = true
                            )
                            TvButton(
                                text = if (inWatchlist) "✓  已加入收藏" else "＋  加入收藏",
                                onClick = {
                                    inWatchlist = SettingsStore.toggleWatchlist(detailData.item)
                                    router.toast(if (inWatchlist) "已加入收藏" else "已从收藏移除")
                                }
                            )
                            if (detailData.videos.isNotEmpty()) {
                                TvButton(
                                    text = "▶  预告片",
                                    onClick = {
                                        val trailer = detailData.videos.firstOrNull { it.type.equals("Trailer", true) }
                                            ?: detailData.videos.first()
                                        try {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://www.youtube.com/watch?v=${trailer.key}")
                                                )
                                            )
                                        } catch (_: Exception) {
                                            router.toast("本机无法打开 YouTube 预告片")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TvSafe.Horizontal)
                        .padding(bottom = TvSafe.Bottom)
                ) {
                    SectionTitle("简介")
                    Text(
                        text = detailData.item.overview.ifBlank { "暂无简介" },
                        fontSize = 16.sp,
                        color = TvColors.TextSecondary,
                        lineHeight = 26.sp
                    )
                    Spacer(Modifier.height(TvSafe.RowGap))

                    if (detailData.cast.isNotEmpty()) {
                        SectionTitle("主要演员")
                        TvChipRow(
                            items = detailData.cast.map { it.name to it.name },
                            onPick = { _, _ -> }
                        )
                        Spacer(Modifier.height(TvSafe.RowGap))
                    }

                    val backdrops = detailData.backdrops.ifEmpty {
                        detailData.item.backdropPath?.let { listOf(it) } ?: emptyList()
                    }
                    if (backdrops.isNotEmpty()) {
                        SectionTitle("高清剧照")
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRestorer(),
                            contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(TvSafe.CardGap)
                        ) {
                            itemsIndexed(backdrops) { idx, path ->
                                val url = TmdbRepository.backdropUrl(path, high = true)
                                TvCard(onClick = { lightbox = backdrops }) {
                                    AsyncImage(
                                        model = url,
                                        contentDescription = "剧照 ${idx + 1}",
                                        placeholder = painterResource(R.drawable.placeholder_poster),
                                        error = painterResource(R.drawable.placeholder_poster),
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.width(320.dp).height(180.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(TvSafe.RowGap))
                    }

                    if (detailData.playGroups.isNotEmpty()) {
                        val groups = detailData.playGroups
                        val total = groups.sumOf { it.episodes.size }
                        SectionTitle("选集 · $total 集 · ${groups.size} 条线路")
                        if (groups.size > 1) {
                            TvChipRow(
                                items = groups.mapIndexed { idx, g -> g.name to idx.toString() },
                                selectedValue = selectedGroup.toString(),
                                onPick = { _, value -> selectedGroup = value.toIntOrNull() ?: 0 }
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                        val eps = groups.getOrNull(selectedGroup)?.episodes.orEmpty()
                        val lineName = groups.getOrNull(selectedGroup)?.name.orEmpty()
                        TvChipRow(
                            items = eps.map { ep -> ep.name to ep.url },
                            onPick = { label, url ->
                                router.openPlayer(detailData.item, label, url, line = lineName)
                            }
                        )
                        Spacer(Modifier.height(TvSafe.RowGap))
                    } else if (detailData.seasons.isNotEmpty()) {
                        SectionTitle("剧集")
                        val validSeasons = detailData.seasons.filter { it.seasonNumber >= 0 }
                        TvChipRow(
                            items = validSeasons.mapIndexed { idx, s -> s.name to idx.toString() },
                            selectedValue = selectedSeason.toString(),
                            onPick = { _, value -> selectedSeason = value.toIntOrNull() ?: 0 }
                        )
                        Spacer(Modifier.height(12.dp))
                        if (episodes.isNotEmpty()) {
                            TvChipRow(
                                items = episodes.map { ep ->
                                    "第 ${ep.episodeNumber} 集 · ${ep.name}" to ep.seasonNumber.toString()
                                },
                                onPick = { label, _ ->
                                    router.openPlayer(detailData.item, label, "")
                                }
                            )
                        }
                        Spacer(Modifier.height(TvSafe.RowGap))
                    }

                    if (detailData.similar.isNotEmpty()) {
                        TvMediaRow(
                            row = MediaRow("相似推荐", detailData.similar),
                            onItemClick = { router.push(Screen.Detail(it)) }
                        )
                    }
                }
            }

            lightbox?.let { paths ->
                TvLightbox(paths = paths, onDismiss = { lightbox = null })
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        color = TvColors.TextPrimary,
        modifier = Modifier.padding(bottom = 10.dp)
    )
}

/** 可聚焦的横向芯片行：线路、选集、季、演员都可以用遥控器左右移动并 OK 确认 */
@Composable
private fun TvChipRow(
    items: List<Pair<String, String>>,
    selectedValue: String? = null,
    onPick: (label: String, value: String) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .focusRestorer(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(items) { (label, value) ->
            val chosen = selectedValue != null && selectedValue == value
            TvButton(
                text = label,
                onClick = { onPick(label, value) },
                primary = chosen,
                fontSize = 15,
                horizontalPadding = 18.dp
            )
        }
    }
}

/** 剧照大图预览：焦点锁在弹窗，左右键切换，OK / 返回键关闭 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TvLightbox(paths: List<String>, onDismiss: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    val closeFocus = remember { FocusRequester() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF2000000))
                .focusable()
                .focusRequester(closeFocus)
                .onKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                    when (ev.key) {
                        Key.DirectionRight -> {
                            index = (index + 1) % paths.size
                            true
                        }
                        Key.DirectionLeft -> {
                            index = (index - 1 + paths.size) % paths.size
                            true
                        }
                        Key.DirectionCenter, Key.Enter -> {
                            onDismiss()
                            true
                        }
                        else -> false
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (paths.isNotEmpty()) {
                AsyncImage(
                    model = TmdbRepository.backdropUrl(paths[index.coerceIn(0, paths.lastIndex)], high = true),
                    contentDescription = "剧照 ${index + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(0.9f)
                )
            }
            Column(
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("${index + 1} / ${paths.size}", fontSize = 18.sp, color = TvColors.TextPrimary)
                Spacer(Modifier.height(10.dp))
                TvButton(text = "关闭", onClick = onDismiss, fontSize = 14)
            }
            Text(
                text = "← → 切换剧照    ·    OK / 返回键关闭",
                fontSize = 14.sp,
                color = TvColors.TextSecondary,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp)
            )
        }
        LaunchedEffect(Unit) { runCatching { closeFocus.requestFocus() } }
    }
}

private fun VodDetail.toMediaDetail(): MediaDetail = MediaDetail(
    item = item,
    tagline = item.remarks,
    logoPath = item.tmdbLogoPath,
    playGroups = groups
)

private fun enhanceWithTmdb(
    vod: VodDetail,
    onDone: (MediaDetail) -> Unit,
    onError: (MediaDetail) -> Unit
) {
    TmdbRepository.findBest(vod.item,
        onSuccess = { match ->
            if (match == null) {
                onDone(vod.toMediaDetail())
                return@findBest
            }
            TmdbRepository.loadDetail(match.mediaType, match.id,
                onSuccess = { tmdb ->
                    onDone(
                        MediaDetail(
                            item = vod.item.copy(
                                overview = vod.item.overview.ifBlank { tmdb.item.overview },
                                posterPath = vod.item.posterPath,
                                backdropPath = vod.item.backdropPath,
                                tmdbPosterPath = tmdb.item.posterPath,
                                tmdbBackdropPath = tmdb.item.backdropPath ?: tmdb.item.posterPath,
                                tmdbLogoPath = tmdb.logoPath,
                                tmdbVoteAverage = tmdb.item.voteAverage,
                                tmdbOverview = tmdb.item.overview,
                                releaseDate = vod.item.releaseDate.ifBlank { tmdb.item.releaseDate },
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
                            logoPath = tmdb.logoPath,
                            seasons = tmdb.seasons,
                            similar = tmdb.similar,
                            playGroups = vod.groups
                        )
                    )
                },
                onError = { onError(vod.toMediaDetail()) }
            )
        },
        onError = { onError(vod.toMediaDetail()) }
    )
}
