@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.timetv.ui.screens

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.timetv.data.HomeData
import com.timetv.data.MediaItem
import com.timetv.data.MediaRow
import com.timetv.data.SettingsStore
import com.timetv.data.SourceRepository
import com.timetv.data.SourceStore
import com.timetv.data.TmdbRepository
import com.timetv.ui.AppRouter
import com.timetv.ui.LocalTvFocusEnabled
import com.timetv.ui.MainTab
import com.timetv.ui.Screen
import com.timetv.ui.TvColors
import com.timetv.ui.TvHeroCarousel
import com.timetv.ui.TvLoading
import com.timetv.ui.TvMediaRow
import com.timetv.ui.TvSafe
import com.timetv.ui.TvStateBox
import com.timetv.ui.TvTopNav

/** 首页：Hero + 站源/内置脚本源的内容行，海报行只展示海报，不叠加片名和角标 */
@Composable
fun HomeScreen(
    router: AppRouter,
    sourcesVersion: Int,
    keysVersion: Int,
    /** 首页被详情 / 搜索 / 播放器覆盖时为 false：保留内容与滚动状态，但从焦点树中移除 */
    active: Boolean = true
) {
    val site = SourceStore.activeSite()
    var data by remember { mutableStateOf<HomeData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }

    val contentFocus = remember { FocusRequester() }
    val heroFocus = remember { FocusRequester() }
    val firstRowFocus = remember { FocusRequester() }
    val actionFocus = remember { FocusRequester() }
    val topNavFocus = remember { FocusRequester() }
    val rowFocusRequesters = remember { mutableMapOf<String, FocusRequester>() }
    var lastFocusedKey by remember { mutableStateOf<String?>(null) }
    val homeScroll = rememberScrollState()
    // 首屏时导航透明地浮在 Hero 上；开始向下滚动后改为实底，避免 Hero 文字从导航后透出。
    val navOpaque by remember { derivedStateOf { homeScroll.value > 8 } }
    val navDownFocus: FocusRequester? = when {
        loading -> null
        site == null || error != null -> actionFocus
        data?.hero?.isNotEmpty() == true -> heroFocus
        data?.rows?.isNotEmpty() == true -> firstRowFocus
        else -> null
    }

    LaunchedEffect(site?.key, sourcesVersion, keysVersion, reload) {
        loading = true
        error = null
        data = null
        lastFocusedKey = null
        val currentSite = SourceStore.activeSite()
        if (currentSite == null) {
            loading = false
            return@LaunchedEffect
        }
        val onData: (HomeData) -> Unit = { loaded ->
            data = loaded
            loading = false
            // 首页先立即渲染站源，再异步补 TMDB 图片路径；站源图失败/缺失时由 TMDB 兜底。
            if (SettingsStore.hasApiKey()) {
                TmdbRepository.enrichHomeImages(loaded) { updated ->
                    if (SourceStore.activeSite()?.key == currentSite.key) {
                        data = data?.replaceTmdbItem(updated)
                    }
                }
            }
        }
        val onErr: (Exception) -> Unit = { e ->
            error = friendlyLoadError(e)
            loading = false
        }
        SourceRepository.loadHome(currentSite, onData, onErr)
    }

    // 从详情页返回时恢复离开前的焦点卡片
    val stackSize = router.stack.size
    LaunchedEffect(stackSize) {
        if (stackSize == 1 && data != null) {
            val targetKey = lastFocusedKey
            val restored = when {
                targetKey == "hero" -> runCatching { heroFocus.requestFocus() }.isSuccess
                targetKey != null -> rowFocusRequesters[targetKey]?.let {
                    runCatching { it.requestFocus() }.isSuccess
                } == true
                else -> false
            }
            if (!restored && !contentFocus.restoreFocusedChild()) {
                runCatching {
                    if (data?.hero?.isNotEmpty() == true) heroFocus.requestFocus()
                    else data?.rows?.firstOrNull()?.let { first ->
                        val key = rowFocusKey(
                            0,
                            first.title,
                            "${first.items.firstOrNull()?.key.orEmpty()}:0"
                        )
                        rowFocusRequesters[key]?.requestFocus() ?: firstRowFocus.requestFocus()
                    }
                }
            }
        }
    }

    // 数据就绪后自动给首个可交互项焦点
    LaunchedEffect(data?.hero?.size, data?.rows?.size) {
        if (!active) return@LaunchedEffect
        val current = data ?: return@LaunchedEffect
        if (current.hero.isNotEmpty()) runCatching { heroFocus.requestFocus() }
        else if (current.rows.isNotEmpty()) runCatching {
            val first = current.rows.first()
            val key = rowFocusKey(
                0,
                first.title,
                "${first.items.firstOrNull()?.key.orEmpty()}:0"
            )
            rowFocusRequesters[key]?.requestFocus() ?: firstRowFocus.requestFocus()
        }
    }

    CompositionLocalProvider(LocalTvFocusEnabled provides active) {
    Box(modifier = Modifier.fillMaxSize()) {
        when {
            site == null -> TvStateBox(
                title = "尚未配置内容源",
                description = "TimeTv 是空壳影视客户端，所有内容由你配置的源提供。\n进入「设置 → 内容源订阅」添加 TVBox 配置地址或单个 API 地址即可开始观影。",
                actionLabel = "去设置",
                onAction = { router.goMain(Screen.Settings) },
                actionFocus = actionFocus,
                actionUpFocus = topNavFocus
            )
            loading -> TvLoading("正在加载内容…")
            error != null -> TvStateBox(
                title = "加载失败",
                description = error.orEmpty(),
                actionLabel = "重试",
                onAction = { reload++ },
                actionFocus = actionFocus,
                actionUpFocus = topNavFocus
            )
            data != null -> {
                val loaded = data!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(homeScroll)
                        .focusGroup()
                        .focusRequester(contentFocus)
                        .then(if (active) Modifier else Modifier.focusProperties { canFocus = false })
                        .padding(bottom = TvSafe.Bottom)
                ) {
                    if (loaded.hero.isNotEmpty()) {
                        TvHeroCarousel(
                            items = loaded.hero,
                            onSelect = { item ->
                                contentFocus.saveFocusedChild()
                                router.push(Screen.Detail(item, fromHome = true))
                            },
                            heroFocus = heroFocus,
                            onFocused = { lastFocusedKey = "hero" },
                            navUpFocus = topNavFocus
                        )
                        Spacer(Modifier.height(14.dp))
                    } else {
                        // 没有 Hero 时，内容从悬浮导航下方开始，避免第一排被导航遮住。
                        Spacer(Modifier.height(TvSafe.NavHeight + 12.dp))
                    }
                    if (loaded.rows.isEmpty()) {
                        TvStateBox(
                            title = "暂无内容",
                            description = "当前内容源未返回可展示的影片，可尝试切换站点或刷新订阅。",
                            actionLabel = "去设置",
                            onAction = { router.push(Screen.Settings) },
                            actionUpFocus = topNavFocus
                        )
                    } else {
                        loaded.rows.forEachIndexed { index, row ->
                            TvMediaRow(
                                row = row,
                                onItemClick = { item ->
                                    contentFocus.saveFocusedChild()
                                    router.push(Screen.Detail(item, fromHome = true))
                                },
                                firstItemFocus = if (index == 0 && loaded.hero.isEmpty()) firstRowFocus else null,
                                posterOnly = true,
                                borderless = true,
                                preferSourcePoster = true,
                                focusKeyOf = { itemIndex, item ->
                                    rowFocusKey(index, row.title, "${item.key}:$itemIndex")
                                },
                                focusRequesters = rowFocusRequesters,
                                onFocusKeyChanged = { lastFocusedKey = it }
                            )
                            Spacer(Modifier.height(TvSafe.RowGap))
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(10.dp))
                }
            }
        }
        // 导航叠在大海报之上而不是占用布局高度：首页首屏更沉浸，返回首页时焦点路径不变。
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .then(
                    if (navOpaque) Modifier.background(TvColors.Bg)
                    else Modifier.background(
                        Brush.verticalGradient(
                            0f to Color(0xE607090D),
                            0.58f to Color(0x8007090D),
                            1f to Color.Transparent
                        )
                    )
                )
                .padding(horizontal = TvSafe.Horizontal)
        ) {
            TvTopNav(
                tabs = MainTab.entries.map { it.label },
                selectedIndex = 0,
                onSelect = { idx -> router.goMain(MainTab.entries[idx].screen) },
                selectedFocusRequester = topNavFocus,
                downFocusRequester = navDownFocus
            )
        }
    }
    }
}

/** TMDB 异步补图完成时，只替换对应的首页卡片，避免覆盖新加载的站源数据 */
private fun HomeData.replaceTmdbItem(updated: MediaItem): HomeData {
    fun replace(list: List<MediaItem>): List<MediaItem> = list.map { item ->
        if (item.siteKey == updated.siteKey && item.vodId == updated.vodId && item.key == updated.key) {
            updated
        } else item
    }
    return copy(
        hero = replace(hero),
        rows = rows.map { row: MediaRow -> row.copy(items = replace(row.items)) }
    )
}

private fun rowFocusKey(rowIndex: Int, rowTitle: String, itemToken: String): String =
    "$rowIndex|$rowTitle|$itemToken"

fun friendlyLoadError(e: Exception): String = when {
    e.message?.contains("HTTP_401", true) == true -> "TMDB API Key 无效，请在设置中重新填写"
    e.message?.contains("failed to connect", true) == true ||
        e.message?.contains("timeout", true) == true ||
        e.message?.contains("Unable to resolve host", true) == true -> "网络不可达，请检查电视网络或源地址是否可用"
    else -> "加载失败：${e.message ?: "未知错误"}"
}
