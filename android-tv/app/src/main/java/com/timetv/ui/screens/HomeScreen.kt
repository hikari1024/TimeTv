@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.timetv.ui.screens

import androidx.compose.foundation.focusGroup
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.timetv.data.HomeData
import com.timetv.data.SourceRepository
import com.timetv.data.SourceStore
import com.timetv.ui.AppRouter
import com.timetv.ui.Screen
import com.timetv.ui.TvColors
import com.timetv.ui.TvHeroCarousel
import com.timetv.ui.TvLoading
import com.timetv.ui.TvMediaRow
import com.timetv.ui.TvSafe
import com.timetv.ui.TvStateBox
import com.timetv.ui.TvTopNav

private val MAIN_TABS = listOf("首页", "电影", "剧集", "搜索", "我的片单", "设置")

/** 首页 / 电影 / 剧集，共享同一套焦点规则：进入即聚焦首项，返回恢复上次焦点 */
@Composable
fun HomeScreen(
    router: AppRouter,
    tab: Int,
    sourcesVersion: Int,
    keysVersion: Int,
    onTabChange: (Int) -> Unit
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

    LaunchedEffect(tab, site?.key, sourcesVersion, keysVersion, reload) {
        loading = true
        error = null
        data = null
        val currentSite = SourceStore.activeSite()
        if (currentSite == null) {
            loading = false
            return@LaunchedEffect
        }
        val onData: (HomeData) -> Unit = { d ->
            data = d
            loading = false
        }
        val onErr: (Exception) -> Unit = { e ->
            error = friendlyLoadError(e)
            loading = false
        }
        if (tab == 0) SourceRepository.loadHome(currentSite, onData, onErr)
        else SourceRepository.loadCategoryRows(currentSite, tab, onData, onErr)
    }

    // 从详情页返回时恢复离开前的焦点卡片
    val stackSize = router.stack.size
    LaunchedEffect(stackSize) {
        if (stackSize == 1 && data != null) {
            if (!contentFocus.restoreFocusedChild()) {
                runCatching {
                    if (data?.hero?.isNotEmpty() == true) heroFocus.requestFocus()
                    else firstRowFocus.requestFocus()
                }
            }
        }
    }

    // 数据就绪后自动给首个可交互项焦点
    LaunchedEffect(data) {
        val d = data ?: return@LaunchedEffect
        if (d.hero.isNotEmpty()) runCatching { heroFocus.requestFocus() }
        else if (d.rows.isNotEmpty()) runCatching { firstRowFocus.requestFocus() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvTopNav(
            tabs = MAIN_TABS,
            selectedIndex = tab,
            onSelect = onTabChange,
            modifier = Modifier.padding(horizontal = TvSafe.Horizontal)
        )

        when {
            site == null -> TvStateBox(
                title = "尚未配置内容源",
                description = "TimeTv 是空壳影视客户端，所有内容由你配置的源提供。\n进入「设置 → 内容源订阅」添加 TVBox 配置地址或单个 API 地址即可开始观影。",
                actionLabel = "去设置",
                onAction = { router.goMain(Screen.Settings) },
                actionFocus = actionFocus
            )
            loading -> TvLoading("正在加载「${MAIN_TABS[tab]}」…")
            error != null -> TvStateBox(
                title = "加载失败",
                description = error.orEmpty(),
                actionLabel = "重试",
                onAction = { reload++ },
                actionFocus = actionFocus
            )
            data != null -> {
                val d = data!!
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .focusGroup()
                        .focusRequester(contentFocus)
                        .padding(bottom = TvSafe.Bottom)
                ) {
                    if (d.hero.isNotEmpty()) {
                        TvHeroCarousel(
                            items = d.hero,
                            onSelect = { item ->
                                contentFocus.saveFocusedChild()
                                router.push(Screen.Detail(item))
                            },
                            heroFocus = heroFocus
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                    if (d.rows.isEmpty()) {
                        TvStateBox(
                            title = "暂无内容",
                            description = "当前内容源未返回可展示的影片，可尝试切换站点或刷新订阅。",
                            actionLabel = "去设置",
                            onAction = { router.push(Screen.Settings) }
                        )
                    } else {
                        d.rows.forEachIndexed { index, row ->
                            TvMediaRow(
                                row = row,
                                onItemClick = { item ->
                                    contentFocus.saveFocusedChild()
                                    router.push(Screen.Detail(item))
                                },
                                firstItemFocus = if (index == 0 && d.hero.isEmpty()) firstRowFocus else null
                            )
                            Spacer(Modifier.height(TvSafe.RowGap))
                        }
                    }
                    Text(
                        text = "当前站点：${site.name} · 所有内容来自你配置的订阅源",
                        fontSize = 12.sp,
                        color = TvColors.TextMuted,
                        modifier = Modifier.padding(start = TvSafe.Horizontal, top = 12.dp)
                    )
                    Box(Modifier.fillMaxWidth().height(20.dp))
                }
            }
        }
    }
}

fun friendlyLoadError(e: Exception): String = when {
    e.message?.contains("HTTP_401", true) == true -> "TMDB API Key 无效，请在设置中重新填写"
    e.message?.contains("failed to connect", true) == true ||
        e.message?.contains("timeout", true) == true ||
        e.message?.contains("Unable to resolve host", true) == true -> "网络不可达，请检查电视网络或源地址是否可用"
    else -> "加载失败：${e.message ?: "未知错误"}"
}
