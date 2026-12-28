package com.timetv.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.timetv.data.MediaItem
import com.timetv.data.ScriptRuntime
import com.timetv.data.SettingsStore
import com.timetv.data.SourceRepository
import com.timetv.data.SourceStore
import com.timetv.ui.screens.DetailScreen
import com.timetv.ui.screens.HistoryScreen
import com.timetv.ui.screens.HomeScreen
import com.timetv.ui.screens.LiveScreen
import com.timetv.ui.screens.PlayerScreen
import com.timetv.ui.screens.SearchScreen
import com.timetv.ui.screens.SettingsScreen
import com.timetv.ui.screens.TmdbSettingsScreen
import com.timetv.ui.screens.WatchlistScreen

/** 应用内路由栈：单 Activity 让焦点恢复、返回键与弹窗行为完全统一 */
sealed interface Screen {
    data object Home : Screen
    data object Live : Screen
    data class Search(
        val query: String = "",
        /** 非空时在搜索页顶部提示原因，例如当前内容源没有播放地址 */
        val notice: String = ""
    ) : Screen
    data object History : Screen
    data object Watchlist : Screen
    data object Settings : Screen
    data object TmdbSettings : Screen
    data class Detail(val item: MediaItem, val fromHome: Boolean = false) : Screen
    data class Player(
        val item: MediaItem,
        val title: String,
        val playUrl: String,
        val headers: Map<String, String> = emptyMap()
    ) : Screen
}

/** 顶部六项主导航；顺序即遥控器左右切换顺序 */
enum class MainTab(val label: String, val screen: Screen) {
    HOME("首页", Screen.Home),
    LIVE("直播", Screen.Live),
    SEARCH("搜索", Screen.Search()),
    HISTORY("历史", Screen.History),
    WATCHLIST("收藏", Screen.Watchlist),
    SETTINGS("设置", Screen.Settings)
}

class AppRouter(
    private val activity: ComponentActivity,
    val stack: MutableList<Screen>,
    private val onSourcesChanged: () -> Unit,
    private val onKeyChanged: () -> Unit
) {
    val current: Screen get() = stack.last()

    fun push(screen: Screen) {
        stack.add(screen)
    }

    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun replace(screen: Screen) {
        if (stack.isEmpty()) stack.add(screen) else stack[stack.lastIndex] = screen
    }

    fun goMain(screen: Screen) {
        stack.clear()
        stack.add(screen)
    }

    fun notifySourcesChanged() {
        // 订阅刷新后重建脚本会话，确保同一地址的新脚本也会被重新加载。
        ScriptRuntime.closeAll()
        onSourcesChanged()
    }

    fun notifyKeyChanged() = onKeyChanged()

    fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
    }

    /** 支持外部链接 / 扫码结果直接导入订阅：am start -n com.timetv/.ui.MainActivity -d <订阅地址> */
    fun importSubscriptionUri(uri: String?) {
        if (uri.isNullOrBlank() || !uri.startsWith("http", true)) return
        goMain(Screen.Settings)
        SourceRepository.fetchSubscription(uri,
            onSuccess = { content ->
                SourceStore.addSubscription(uri)
                SourceStore.replaceSites(uri, content.sites)
                SourceStore.replaceLives(uri, content.lives)
                notifySourcesChanged()
                val usable = content.sites.count { it.supported }
                val scripts = content.sites.count { it.usesScript }
                val message = buildString {
                    append("已导入 $usable 个可加载站点 / 共 ${content.sites.size} 个")
                    if (scripts > 0) append("，其中 $scripts 个脚本源由内置运行时直接加载")
                    if (content.lives.isNotEmpty()) append("，直播列表 ${content.lives.size} 个")
                }
                toast(message)
            },
            onError = { e -> toast("订阅导入失败：${e.message}") }
        )
    }

    private fun isDirectPlayable(url: String): Boolean =
        url.startsWith("http://", true) || url.startsWith("https://", true) ||
            url.startsWith("rtmp://", true) || url.startsWith("rtsp://", true)

    private fun startPlayer(
        item: MediaItem,
        title: String,
        url: String,
        recordHistory: Boolean,
        headers: Map<String, String> = emptyMap()
    ) {
        if (url.isBlank()) {
            toast("该内容没有可用播放地址，请检查内容源或设置播放源模板")
            return
        }
        if (recordHistory) SettingsStore.addHistory(item, title, url)
        push(Screen.Player(item, title.ifBlank { item.title }, url, headers))
    }

    /**
     * 打开点播：脚本类源先让 playerContent 把选集 ID 解析成真实地址；
     * 解析失败但选集值本身已是直链时继续尝试直链。CMS 源直接播放。
     */
    fun openPlayer(
        item: MediaItem,
        episodeTitle: String,
        url: String,
        line: String = "",
        recordHistory: Boolean = true
    ) {
        val title = episodeTitle.ifBlank { item.title }
        val site = SourceStore.site(item.siteKey)
        if (site != null && site.scriptKind != com.timetv.data.ScriptKind.NONE && url.isNotBlank()) {
            toast("正在解析播放地址…")
            SourceRepository.resolvePlay(site, line, url,
                onSuccess = { resolved ->
                    startPlayer(item, title, resolved.url, recordHistory, resolved.headers)
                },
                onError = { error ->
                    if (isDirectPlayable(url)) startPlayer(item, title, url, recordHistory)
                    else toast("播放地址解析失败：${error.message ?: "未知错误"}")
                }
            )
            return
        }
        val finalUrl = url.ifBlank { buildTemplateUrl(item) }
        if (finalUrl.isBlank()) {
            toast("该内容没有可用播放地址，请检查内容源或设置播放源模板")
            return
        }
        startPlayer(item, title, finalUrl, recordHistory)
    }

    /** 直播走直链播放，不计入点播历史 */
    fun openLivePlayer(title: String, url: String) {
        if (!isDirectPlayable(url)) {
            toast("该直播频道地址暂不支持")
            return
        }
        startPlayer(MediaItem(id = 0, mediaType = "live", title = title), title, url, recordHistory = false)
    }

    private fun buildTemplateUrl(item: MediaItem): String {
        val template = SettingsStore.playbackTemplate()
        if (template.isBlank()) return ""
        return template
            .replace("{id}", item.vodId.ifBlank { item.id.toString() })
            .replace("{type}", item.mediaType)
            .replace("{season}", "1")
            .replace("{episode}", "1")
            .replace("{title}", item.title)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TimeTvTheme {
                val stack = remember { mutableStateListOf<Screen>(Screen.Home) }
                var sourcesVersion by remember { mutableIntStateOf(0) }
                var keysVersion by remember { mutableIntStateOf(0) }
                val router = remember(this) {
                    AppRouter(this, stack, { sourcesVersion++ }, { keysVersion++ })
                }
                var lastBackAt by remember { mutableLongStateOf(0L) }

                LaunchedEffect(Unit) {
                    router.importSubscriptionUri(intent?.data?.toString())
                }

                BackHandler {
                    if (stack.size > 1) {
                        router.pop()
                    } else if (System.currentTimeMillis() - lastBackAt < 2000L) {
                        finish()
                    } else {
                        lastBackAt = System.currentTimeMillis()
                        router.toast("再按一次返回键退出 TimeTv")
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    // 从首页打开详情/播放器时保留首页组合树：网络数据、横向滚动和卡片焦点都不会被销毁。
                    // 顶层详情/播放器是不透明全屏页面，返回时 HomeScreen 的 restoreFocusedChild 可直接生效。
                    val keepHome = router.stack.firstOrNull() == Screen.Home
                    if (keepHome) {
                        HomeScreen(
                            router = router,
                            sourcesVersion = sourcesVersion,
                            keysVersion = keysVersion,
                            active = router.current == Screen.Home
                        )
                    }
                    when (val screen = router.current) {
                        Screen.Home -> Unit
                        Screen.Live -> LiveScreen(router = router)
                        is Screen.Search -> SearchScreen(
                            router = router,
                            initialQuery = screen.query,
                            notice = screen.notice
                        )
                        Screen.History -> HistoryScreen(router = router)
                        Screen.Watchlist -> WatchlistScreen(router = router)
                        Screen.Settings -> SettingsScreen(router = router, sourcesVersion = sourcesVersion)
                        Screen.TmdbSettings -> TmdbSettingsScreen(router = router)
                        is Screen.Detail -> DetailScreen(
                            router = router,
                            item = screen.item,
                            fromHome = screen.fromHome
                        )
                        is Screen.Player -> PlayerScreen(router = router, state = screen)
                    }
                }
            }
        }
    }
}
