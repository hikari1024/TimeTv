package com.timetv.ui.screens

import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.timetv.data.MediaItem
import com.timetv.data.MediaRow
import com.timetv.data.SourceRepository
import com.timetv.data.SourceStore
import com.timetv.ui.AppRouter
import com.timetv.ui.Screen
import com.timetv.ui.TvButton
import com.timetv.ui.TvColors
import com.timetv.ui.TvFocus
import com.timetv.ui.TvLoading
import com.timetv.ui.TvMediaRow
import com.timetv.ui.TvPosterCard
import com.timetv.ui.TvSafe
import com.timetv.ui.TvStateBox
import com.timetv.ui.TvTopNav

private val MAIN_TABS = listOf("首页", "电影", "剧集", "搜索", "我的片单", "设置")

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchScreen(router: AppRouter) {
    val context = LocalContext.current
    val view = LocalView.current
    var keyword by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var inputFocused by remember { mutableStateOf(false) }

    val inputFocus = remember { FocusRequester() }
    val submitFocus = remember { FocusRequester() }
    val resultsFocus = remember { FocusRequester() }

    fun hideIme() {
        runCatching {
            (context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                ?.hideSoftInputFromWindow(view.windowToken, 0)
        }
    }

    fun showIme() {
        runCatching {
            (context.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? InputMethodManager)
                ?.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    fun submit(query: String) {
        val q = query.trim()
        val site = SourceStore.activeSite()
        if (q.isBlank() || site == null) return
        hideIme()
        searching = true
        error = null
        SourceRepository.search(site, q,
            onSuccess = { items ->
                results = items
                searched = true
                searching = false
                if (items.isNotEmpty()) runCatching { resultsFocus.requestFocus() }
                else runCatching { submitFocus.requestFocus() }
            },
            onError = { e ->
                searching = false
                error = friendlyLoadError(e)
            }
        )
    }

    LaunchedEffect(Unit) {
        val site = SourceStore.activeSite() ?: return@LaunchedEffect
        SourceRepository.loadHome(site,
            onSuccess = { data -> suggestions = data.rows.flatMap { it.items }.distinctBy { it.title }.take(20) },
            onError = {}
        )
    }

    LaunchedEffect(Unit) { runCatching { inputFocus.requestFocus() } }

    Column(modifier = Modifier.fillMaxSize()) {
        TvTopNav(
            tabs = MAIN_TABS,
            selectedIndex = 3,
            onSelect = { idx ->
                val target = when (idx) {
                    1 -> Screen.Movies
                    2 -> Screen.Tv
                    4 -> Screen.Watchlist
                    5 -> Screen.Settings
                    else -> Screen.Home
                }
                router.goMain(target)
            },
            modifier = Modifier.padding(horizontal = TvSafe.Horizontal)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TvSafe.Horizontal, vertical = 16.dp)
        ) {
            Text("搜索", fontSize = 30.sp, fontWeight = FontWeight.Black, color = TvColors.TextPrimary)
            Spacer(Modifier.height(14.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BasicTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    singleLine = true,
                    textStyle = TextStyle(fontSize = 19.sp, color = TvColors.TextPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .focusRequester(inputFocus)
                        .onFocusChanged { state ->
                            inputFocused = state.isFocused
                            // 获焦不立即弹输入法，避免 TV IME 抢占方向键与返回键；按 OK 才唤起
                        }
                        // 在 BasicTextField/IME 之前截获，保证方向键可移出输入框
                        .onPreviewKeyEvent { ev ->
                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (ev.key) {
                                Key.Enter, Key.DirectionCenter -> {
                                    if (keyword.isNotBlank()) submit(keyword)
                                    else showIme()
                                    true
                                }
                                Key.DirectionDown -> {
                                    hideIme()
                                    submitFocus.requestFocus()
                                    true
                                }
                                else -> false
                            }
                        }
                        .background(if (inputFocused) TvColors.Surface2 else TvColors.Bg, TvFocus.SmallShape)
                        .border(
                            if (inputFocused) TvFocus.FocusBorderWidth else TvFocus.IdleBorderWidth,
                            if (inputFocused) TvColors.Focus else TvColors.Divider,
                            TvFocus.SmallShape
                        )
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth()) {
                            if (keyword.isEmpty()) {
                                Text(
                                    "聚焦后唤起输入法，输入影片名称，按 OK 搜索",
                                    fontSize = 16.sp,
                                    color = TvColors.TextMuted,
                                    modifier = Modifier.align(Alignment.CenterStart)
                                )
                            }
                            inner()
                        }
                    }
                )
                TvButton(
                    text = "搜索",
                    onClick = { submit(keyword) },
                    modifier = Modifier.focusRequester(submitFocus),
                    primary = true
                )
                TvButton(
                    text = "清空",
                    onClick = {
                        keyword = ""
                        results = emptyList()
                        searched = false
                        hideIme()
                        runCatching { inputFocus.requestFocus() }
                    }
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "OK 唤起输入法 / 提交搜索 · ↓ 移到按钮与结果",
                fontSize = 12.sp,
                color = TvColors.TextMuted
            )
        }

        when {
            searching -> TvLoading("正在搜索…")
            error != null -> TvStateBox(
                title = "搜索失败",
                description = error.orEmpty(),
                actionLabel = "重试",
                onAction = { submit(keyword) }
            )
            searched && results.isEmpty() -> TvStateBox(
                title = "没有找到相关内容",
                description = "换个关键词试试，或检查当前内容源是否支持搜索。",
                actionLabel = "返回首页",
                onAction = { router.goMain(Screen.Home) }
            )
            searched -> TvMediaRow(
                row = MediaRow("搜索结果 · ${results.size}", results),
                onItemClick = { router.push(Screen.Detail(it)) },
                firstItemFocus = resultsFocus
            )
            suggestions.isNotEmpty() -> {
                Text(
                    text = "热门内容 · 可直接按遥控器浏览",
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvColors.TextPrimary,
                    modifier = Modifier.padding(start = TvSafe.Horizontal, bottom = 8.dp)
                )
                LazyRow(
                    modifier = Modifier.fillMaxWidth().focusGroup().focusRestorer(),
                    contentPadding = PaddingValues(
                        start = TvSafe.Horizontal,
                        end = TvSafe.Horizontal,
                        top = 8.dp,
                        bottom = 24.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(TvSafe.CardGap)
                ) {
                    items(suggestions) { item ->
                        TvPosterCard(item = item, onClick = { router.push(Screen.Detail(item)) })
                    }
                }
            }
            else -> TvStateBox(
                title = "搜索",
                description = "先在「设置 → 内容源订阅」配置内容源，即可搜索影片。",
                actionLabel = "去设置",
                onAction = { router.push(Screen.Settings) }
            )
        }
    }
}
