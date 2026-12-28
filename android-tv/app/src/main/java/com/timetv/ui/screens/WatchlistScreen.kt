@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.timetv.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.timetv.data.SettingsStore
import com.timetv.ui.AppRouter
import com.timetv.ui.Screen
import com.timetv.ui.TvColors
import com.timetv.ui.TvPosterCard
import com.timetv.ui.TvSafe
import com.timetv.ui.TvStateBox
import com.timetv.ui.TvTopNav

private val MAIN_TABS = listOf("首页", "电影", "剧集", "搜索", "我的片单", "设置")

@Composable
fun WatchlistScreen(router: AppRouter) {
    var items by remember { mutableStateOf(SettingsStore.watchlist()) }
    val gridFocus = remember { FocusRequester() }
    val actionFocus = remember { FocusRequester() }

    LaunchedEffect(router.stack.size) {
        items = SettingsStore.watchlist()
    }
    LaunchedEffect(items) {
        if (items.isNotEmpty()) runCatching { gridFocus.requestFocus() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvTopNav(
            tabs = MAIN_TABS,
            selectedIndex = 4,
            onSelect = { idx ->
                val target = when (idx) {
                    1 -> Screen.Movies
                    2 -> Screen.Tv
                    3 -> Screen.Search
                    5 -> Screen.Settings
                    else -> Screen.Home
                }
                router.goMain(target)
            },
            modifier = Modifier.padding(horizontal = TvSafe.Horizontal)
        )
        Text(
            text = "我的片单",
            fontSize = 30.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Black,
            color = TvColors.TextPrimary,
            modifier = Modifier.padding(start = TvSafe.Horizontal, bottom = 8.dp)
        )
        Spacer(Modifier.height(8.dp))

        if (items.isEmpty()) {
            TvStateBox(
                title = "片单还是空的",
                description = "在影片详情页按 OK 选中「加入片单」，之后可以随时从这里继续观看。",
                actionLabel = "去首页逛逛",
                onAction = { router.goMain(Screen.Home) },
                actionFocus = actionFocus
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(178.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .focusRestorer { gridFocus },
                contentPadding = PaddingValues(
                    start = TvSafe.Horizontal,
                    end = TvSafe.Horizontal,
                    top = 12.dp,
                    bottom = TvSafe.Bottom
                ),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(TvSafe.CardGap),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(TvSafe.CardGap)
            ) {
                itemsIndexed(items, key = { _, it -> it.key }) { index, item ->
                    TvPosterCard(
                        item = item,
                        onClick = { router.push(Screen.Detail(item)) },
                        modifier = if (index == 0) Modifier.focusRequester(gridFocus) else Modifier
                    )
                }
            }
        }
    }
}
