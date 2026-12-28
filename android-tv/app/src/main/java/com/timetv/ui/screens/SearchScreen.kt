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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import com.timetv.data.SourceSite
import com.timetv.data.SourceStore
import com.timetv.ui.AppRouter
import com.timetv.ui.MainTab
import com.timetv.ui.Screen
import com.timetv.ui.TvButton
import com.timetv.ui.TvChoiceDialog
import com.timetv.ui.TvColors
import com.timetv.ui.TvFocus
import com.timetv.ui.TvLoading
import com.timetv.ui.TvMediaRow
import com.timetv.ui.TvPosterCard
import com.timetv.ui.TvSafe
import com.timetv.ui.TvStateBox
import com.timetv.ui.TvTopNav

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchScreen(
    router: AppRouter,
    initialQuery: String = "",
    /** 非空时显示无播放地址 / 播放失败的提示，并优先把焦点放到搜索源按钮 */
    notice: String = ""
) {
    val context = LocalContext.current
    val view = LocalView.current
    var keyword by remember { mutableStateOf(initialQuery) }
    var selectedSiteKey by remember { mutableStateOf(SourceStore.activeSite()?.key.orEmpty()) }
    var results by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var inputFocused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var showSourcePicker by remember { mutableStateOf(false) }
    var pickedAnotherSource by remember { mutableStateOf(false) }
    var requestSerial by remember { mutableIntStateOf(0) }

    val inputFocus = remember { FocusRequester() }
    val submitFocus = remember { FocusRequester() }
    val sourceFocus = remember { FocusRequester() }
    val resultsFocus = remember { FocusRequester() }
    val topNavFocus = remember { FocusRequester() }

    val selectedSite = SourceStore.site(selectedSiteKey)?.takeIf { it.supported }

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

    fun submit(query: String, site: SourceSite?, keepSourceFocus: Boolean = false) {
        val q = query.trim()
        if (q.isBlank() || site == null) return
        hideIme()
        val serial = requestSerial + 1
        requestSerial = serial
        searching = true
        searched = false
        error = null
        results = emptyList()
        SourceRepository.search(site, q,
            onSuccess = { items ->
                if (serial != requestSerial) return@search
                results = items
                searched = true
                searching = false
                if (items.isNotEmpty() && !keepSourceFocus) {
                    runCatching { resultsFocus.requestFocus() }
                } else if (notice.isNotBlank() || items.isEmpty()) {
                    runCatching { sourceFocus.requestFocus() }
                } else {
                    runCatching { submitFocus.requestFocus() }
                }
            },
            onError = { e ->
                if (serial != requestSerial) return@search
                searching = false
                searched = true
                error = friendlyLoadError(e)
                runCatching { sourceFocus.requestFocus() }
            }
        )
    }

    LaunchedEffect(selectedSiteKey) {
        if (initialQuery.isNotBlank()) return@LaunchedEffect
        val site = SourceStore.site(selectedSiteKey) ?: return@LaunchedEffect
        SourceRepository.loadHome(site,
            onSuccess = { data ->
                suggestions = data.rows.flatMap { it.items }.distinctBy { it.title }.take(20)
            },
            onError = {}
        )
    }

    // 从详情 / 播放页的「无播放地址」提示进入时，直接带入片名并先搜当前源；
    // 搜索源选择按钮保留为高亮焦点，用户选中其他源后会立即重新搜索。
    LaunchedEffect(initialQuery, notice) {
        if (initialQuery.isBlank()) return@LaunchedEffect
        keyword = initialQuery
        val site = SourceStore.site(selectedSiteKey)?.takeIf { it.supported }
        submit(initialQuery, site, keepSourceFocus = notice.isNotBlank() && !pickedAnotherSource)
    }

    LaunchedEffect(Unit) {
        if (notice.isNotBlank() && initialQuery.isNotBlank()) {
            runCatching { sourceFocus.requestFocus() }
        } else {
            runCatching { inputFocus.requestFocus() }
        }
    }

    // 从首页详情自动转搜索时首页组合树仍保留在底层，此页必须是不透明全屏，避免透出首页。
    Column(modifier = Modifier.fillMaxSize().background(TvColors.Bg)) {
        TvTopNav(
            tabs = MainTab.entries.map { it.label },
            selectedIndex = 2,
            onSelect = { idx -> router.goMain(MainTab.entries[idx].screen) },
            modifier = Modifier.padding(horizontal = TvSafe.Horizontal),
            selectedFocusRequester = topNavFocus
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TvSafe.Horizontal, vertical = 16.dp)
        ) {
            Text("搜索", fontSize = 30.sp, fontWeight = FontWeight.Black, color = TvColors.TextPrimary)
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                BasicTextField(
                    value = keyword,
                    onValueChange = { keyword = it },
                    singleLine = true,
                    // 只读获焦不会弹出输入法；按 OK 才切换为可编辑并唤起 IME。
                    readOnly = !editing,
                    textStyle = TextStyle(fontSize = 19.sp, color = TvColors.TextPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        editing = false
                        hideIme()
                        submit(keyword, selectedSite)
                    }),
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .focusRequester(inputFocus)
                        .onFocusChanged { state ->
                            inputFocused = state.isFocused
                            if (!state.isFocused) editing = false
                            // 获焦不立即弹输入法，避免 TV IME 抢占方向键与返回键；按 OK 才唤起
                        }
                        // 在 BasicTextField/IME 之前截获，保证方向键可移出输入框
                        .onPreviewKeyEvent { ev ->
                            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when (ev.key) {
                                Key.Enter, Key.DirectionCenter -> {
                                    if (!editing) {
                                        editing = true
                                        view.postDelayed({ if (editing) showIme() }, 80)
                                    } else if (keyword.isNotBlank()) {
                                        editing = false
                                        submit(keyword, selectedSite)
                                    } else {
                                        showIme()
                                    }
                                    true
                                }
                                Key.DirectionDown -> {
                                    editing = false
                                    hideIme()
                                    submitFocus.requestFocus()
                                    true
                                }
                                Key.DirectionUp -> {
                                    editing = false
                                    hideIme()
                                    topNavFocus.requestFocus()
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
                                    "按 OK 唤起输入法，输入影片名称后搜索",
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
                    onClick = { submit(keyword, selectedSite) },
                    modifier = Modifier
                        .focusRequester(submitFocus)
                        .focusProperties { up = inputFocus },
                    primary = true
                )
                TvButton(
                    text = "清空",
                    onClick = {
                        keyword = ""
                        results = emptyList()
                        searched = false
                        error = null
                        hideIme()
                        runCatching { inputFocus.requestFocus() }
                    },
                    modifier = Modifier.focusProperties { up = inputFocus }
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                TvButton(
                    text = "搜索源：${selectedSite?.name ?: "未选择"}  ▾",
                    onClick = { showSourcePicker = true },
                    modifier = Modifier
                        .focusRequester(sourceFocus)
                        .focusProperties { up = inputFocus },
                    fontSize = 15,
                    horizontalPadding = 18.dp
                )
                Text(
                    text = "只切换搜索源，不改变首页当前内容源",
                    fontSize = 13.sp,
                    color = TvColors.TextMuted
                )
            }
            if (notice.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TvColors.Accent.copy(alpha = 0.16f), TvFocus.SmallShape)
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = notice,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = TvColors.TextPrimary
                    )
                    Text(
                        text = "已带入片名「$keyword」。请在下方更换搜索源，再选择搜索结果中可用的线路。",
                        fontSize = 13.sp,
                        color = TvColors.TextSecondary
                    )
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when {
                searching -> TvLoading("正在搜索…")
                error != null -> TvStateBox(
                    title = "搜索失败",
                    description = error.orEmpty(),
                    actionLabel = "重试",
                    onAction = { submit(keyword, selectedSite) },
                    actionUpFocus = sourceFocus
                )
                searched && results.isEmpty() -> TvStateBox(
                    title = "没有找到相关内容",
                    description = "当前搜索源没有返回《$keyword》的结果，可以更换其他内容源再试。",
                    actionLabel = "选择其他内容源",
                    onAction = { showSourcePicker = true },
                    actionUpFocus = sourceFocus
                )
                searched -> TvMediaRow(
                    row = MediaRow("搜索结果 · ${results.size}", results),
                    onItemClick = { router.push(Screen.Detail(it)) },
                    firstItemFocus = resultsFocus
                )
                suggestions.isNotEmpty() -> {
                    Column {
                        Text(
                            text = "热门内容 · 可直接按遥控器浏览 · 当前源：${selectedSite?.name.orEmpty()}",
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
                                TvPosterCard(
                                    item = item,
                                    onClick = { router.push(Screen.Detail(item)) }
                                )
                            }
                        }
                    }
                }
                else -> TvStateBox(
                    title = "搜索",
                    description = "先在「设置 → 内容源订阅」配置内容源，即可搜索影片。",
                    actionLabel = "去设置",
                    onAction = { router.push(Screen.Settings) },
                    actionUpFocus = topNavFocus
                )
            }
        }
    }

    if (showSourcePicker) {
        val activeKey = SourceStore.activeSiteKey()
        val sites = SourceStore.sites()
            .filter { it.supported }
            .sortedWith(
                compareBy<SourceSite>(
                    { if (it.key == selectedSiteKey) 0 else 1 },
                    { if (it.key == activeKey) 1 else 2 },
                    { it.name.lowercase() }
                )
            )
        TvChoiceDialog(
            title = "选择搜索源（不会切换首页源）",
            options = sites.map { site -> "${site.name} · ${site.kindLabel}" to site.key },
            selectedValue = selectedSiteKey,
            onSelect = { key ->
                val site = SourceStore.site(key)?.takeIf { it.supported }
                if (site != null) {
                    selectedSiteKey = key
                    pickedAnotherSource = true
                    showSourcePicker = false
                    if (keyword.isNotBlank()) {
                        submit(keyword, site)
                    } else {
                        runCatching { inputFocus.requestFocus() }
                    }
                }
            },
            onDismiss = { showSourcePicker = false }
        )
    }
}
