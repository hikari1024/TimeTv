package com.timetv.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.timetv.data.MediaItem
import com.timetv.data.SettingsStore
import com.timetv.data.SourceRepository
import com.timetv.data.SourceStore
import com.timetv.ui.screens.DetailScreen
import com.timetv.ui.screens.HomeScreen
import com.timetv.ui.screens.PlayerScreen
import com.timetv.ui.screens.SearchScreen
import com.timetv.ui.screens.SettingsScreen
import com.timetv.ui.screens.WatchlistScreen

/** 应用内路由栈：单 Activity 让焦点恢复、返回键与弹窗行为完全统一 */
sealed interface Screen {
    data object Home : Screen
    data object Movies : Screen
    data object Tv : Screen
    data object Search : Screen
    data object Watchlist : Screen
    data object Settings : Screen
    data class Detail(val item: MediaItem) : Screen
    data class Player(val item: MediaItem, val title: String, val playUrl: String) : Screen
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

    fun goMain(screen: Screen) {
        stack.clear()
        stack.add(screen)
    }

    fun notifySourcesChanged() = onSourcesChanged()

    fun notifyKeyChanged() = onKeyChanged()

    fun toast(message: String) {
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show()
    }

    /** 支持外部链接 / 扫码结果直接导入订阅：am start -n com.timetv/.ui.MainActivity -d <订阅地址> */
    fun importSubscriptionUri(uri: String?) {
        if (uri.isNullOrBlank() || !uri.startsWith("http", true)) return
        goMain(Screen.Settings)
        SourceRepository.fetchSubscription(uri,
            onSuccess = { sites ->
                SourceStore.addSubscription(uri)
                SourceStore.replaceSites(uri, sites)
                notifySourcesChanged()
                val usable = sites.count { it.supported }
                toast(if (usable > 0) "已导入 $usable 个可加载站点 / 共 ${sites.size} 个"
                else "已导入 ${sites.size} 个脚本类站点，请在「设置 → 脚本运行时」开启后再加载")
            },
            onError = { e -> toast("订阅导入失败：${e.message}") }
        )
    }

    /** 当源返回播放地址失败时，回落到用户配置的播放源模板 */
    fun openPlayer(item: MediaItem, episodeTitle: String, url: String) {
        val finalUrl = url.ifBlank { buildTemplateUrl(item) }
        if (finalUrl.isBlank()) {
            toast("该内容没有可用播放地址，请检查内容源或设置播放源模板")
            return
        }
        push(Screen.Player(item, episodeTitle.ifBlank { item.title }, finalUrl))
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

                when (val screen = router.current) {
                    Screen.Home, Screen.Movies, Screen.Tv -> HomeScreen(
                        router = router,
                        sourcesVersion = sourcesVersion,
                        keysVersion = keysVersion,
                        tab = when (screen) {
                            Screen.Movies -> 1
                            Screen.Tv -> 2
                            else -> 0
                        },
                        onTabChange = { idx ->
                            val target = when (idx) {
                                1 -> Screen.Movies
                                2 -> Screen.Tv
                                3 -> Screen.Search
                                4 -> Screen.Watchlist
                                5 -> Screen.Settings
                                else -> Screen.Home
                            }
                            router.goMain(target)
                        }
                    )
                    Screen.Search -> SearchScreen(router = router)
                    Screen.Watchlist -> WatchlistScreen(router = router)
                    Screen.Settings -> SettingsScreen(router = router, sourcesVersion = sourcesVersion)
                    is Screen.Detail -> DetailScreen(router = router, item = screen.item)
                    is Screen.Player -> PlayerScreen(router = router, state = screen)
                }
            }
        }
    }
}
