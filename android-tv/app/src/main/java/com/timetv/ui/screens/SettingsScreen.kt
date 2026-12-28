@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.timetv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.timetv.BuildConfig
import com.timetv.data.SettingsStore
import com.timetv.data.SourceRepository
import com.timetv.data.SourceStore
import com.timetv.data.Subscription
import com.timetv.data.TmdbRepository
import com.timetv.ui.AppRouter
import com.timetv.ui.MainTab
import com.timetv.ui.TvCard
import com.timetv.ui.TvChoiceDialog
import com.timetv.ui.TvColors
import com.timetv.ui.TvInputDialog
import com.timetv.ui.TvMessageDialog
import com.timetv.ui.TvSafe
import com.timetv.ui.TvTopNav
import com.timetv.ui.navUpOnPreview

private sealed interface SettingsDialog {
    data object TmdbKey : SettingsDialog
    data object Subscriptions : SettingsDialog
    data object AddSubscription : SettingsDialog
    data class SubscriptionActions(val sub: Subscription) : SettingsDialog
    data object SitePick : SettingsDialog
    data object Runtimes : SettingsDialog
    data object PlaybackTemplate : SettingsDialog
    data object Region : SettingsDialog
    data object Language : SettingsDialog
    data object Quality : SettingsDialog
    data object About : SettingsDialog
    data class Message(val title: String, val text: String) : SettingsDialog
}

private data class SettingRow(
    val title: String,
    val desc: String,
    val value: String,
    val onClick: () -> Unit
)

@Composable
fun SettingsScreen(router: AppRouter, sourcesVersion: Int = 0) {
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableStateOf(0) }
    val firstFocus = remember { FocusRequester() }
    val topNavFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    LaunchedEffect(sourcesVersion) { if (sourcesVersion > 0) refreshTick++ }

    fun closeDialog() {
        dialog = null
        status = ""
        busy = false
    }

    fun addSubscription(raw: String) {
        val value = raw.trim()
        if (busy) return
        if (value.isBlank()) {
            status = "请输入订阅地址"
            return
        }
        if (!value.startsWith("http://", true) && !value.startsWith("https://", true)) {
            status = "地址需以 http:// 或 https:// 开头"
            return
        }
        if (SourceStore.subscriptions().any { it.url == value }) {
            status = "该订阅已存在，可在订阅管理中刷新"
            return
        }
        busy = true
        status = "正在拉取并解析配置（含中文域名与加密订阅）…"
        SourceRepository.fetchSubscription(value,
            onSuccess = { content ->
                busy = false
                SourceStore.addSubscription(value)
                SourceStore.replaceSites(value, content.sites)
                SourceStore.replaceLives(value, content.lives)
                router.notifySourcesChanged()
                refreshTick++
                closeDialog()
                val usable = content.sites.count { it.supported }
                val message = buildString {
                    append("已导入 $usable 个可加载站点 / 共 ${content.sites.size} 个")
                    val scripts = content.sites.count { it.usesScript }
                    if (scripts > 0) append("，$scripts 个脚本源将自动使用内置运行时")
                    if (content.lives.isNotEmpty()) append("，直播列表 ${content.lives.size} 个")
                }
                router.toast(message)
            },
            onError = { e ->
                busy = false
                status = "导入失败：${e.message ?: "未知错误"}"
            }
        )
    }

    fun refreshSubscription(url: String) {
        busy = true
        status = "正在刷新订阅…"
        SourceRepository.fetchSubscription(url,
            onSuccess = { content ->
                busy = false
                SourceStore.replaceSites(url, content.sites)
                SourceStore.replaceLives(url, content.lives)
                router.notifySourcesChanged()
                refreshTick++
                closeDialog()
                router.toast("已刷新：${content.sites.count { it.supported }} 个可加载站点")
            },
            onError = { e ->
                busy = false
                status = "刷新失败：${e.message ?: "未知错误"}"
            }
        )
    }

    fun refreshAll() {
        val subs = SourceStore.subscriptions()
        if (subs.isEmpty()) {
            router.toast("暂无订阅")
            return
        }
        busy = true
        dialog = SettingsDialog.Message("刷新订阅", "正在刷新 ${subs.size} 个订阅，请稍候…")
        var done = 0
        var ok = 0
        subs.forEach { sub ->
            SourceRepository.fetchSubscription(sub.url,
                onSuccess = { content ->
                    SourceStore.replaceSites(sub.url, content.sites)
                    SourceStore.replaceLives(sub.url, content.lives)
                    ok += content.sites.count { it.supported }
                    done++
                    if (done == subs.size) {
                        busy = false
                        router.notifySourcesChanged()
                        refreshTick++
                        dialog = SettingsDialog.Message("刷新完成", "共 $ok 个可加载站点")
                    }
                },
                onError = {
                    done++
                    if (done == subs.size) {
                        busy = false
                        router.notifySourcesChanged()
                        refreshTick++
                        dialog = SettingsDialog.Message("刷新完成", "共 $ok 个可加载站点（部分订阅失败）")
                    }
                }
            )
        }
    }

    fun commitTmdbKey(value: String) {
        if (busy) return
        val key = value.trim()
        if (key.isBlank()) {
            SettingsStore.clearApiKey()
            router.notifyKeyChanged()
            refreshTick++
            closeDialog()
            router.toast("已清除 TMDB API Key")
            return
        }
        if (!TmdbRepository.isValidKeyFormat(key)) {
            status = "格式不正确：请输入 32 位 v3 API Key，或 v4 Read Access Token"
            return
        }
        busy = true
        status = "正在连接 TMDB 验证 Key…"
        TmdbRepository.validateApiKey(key) { state, message ->
            busy = false
            if (state == TmdbRepository.KEY_INVALID) {
                status = message
                return@validateApiKey
            }
            SettingsStore.setApiKey(key)
            router.notifyKeyChanged()
            refreshTick++
            closeDialog()
            router.toast("TMDB API Key：$message")
        }
    }

    val rows = remember(refreshTick) {
        listOf(
            SettingRow(
                title = "当前内容源",
                desc = "切换已导入站点，首页与详情页内容全部来自该站点",
                value = SourceStore.activeSite()?.name ?: "未配置"
            ) { dialog = SettingsDialog.SitePick },
            SettingRow(
                title = "内容源订阅",
                desc = "添加 / 刷新 TVBox / 猫影视 / py 源配置，或直接填单个 API 地址",
                value = SourceStore.siteSummary()
            ) { dialog = SettingsDialog.Subscriptions },
            SettingRow(
                title = "内置运行时",
                desc = "Dex/JAR、QuickJS、Python 3.8 已随应用打包，脚本源自动加载，无需手动下载模块",
                value = "已内置"
            ) {
                dialog = SettingsDialog.Runtimes
            },
            SettingRow(
                title = "TMDB API Key",
                desc = "可选：补充影片元数据、高清海报与剧照（v3 Key 或 v4 Read Access Token）",
                value = SettingsStore.apiKeyMasked()
            ) {
                status = "Key 仅保存在本机，不会上传。留空保存可清除；非必填。"
                dialog = SettingsDialog.TmdbKey
            },
            SettingRow(
                title = "播放源模板",
                desc = "源未返回播放地址时的回落模板：{id} {type} {season} {episode} {title}",
                value = if (SettingsStore.playbackTemplate().isBlank()) "未配置" else "已配置"
            ) {
                status = "支持直链或带占位符的 URL"
                dialog = SettingsDialog.PlaybackTemplate
            },
            SettingRow(
                title = "地区",
                desc = "影响 TMDB 热门榜与上映地区",
                value = SettingsStore.region()
            ) { dialog = SettingsDialog.Region },
            SettingRow(
                title = "数据语言",
                desc = "TMDB 元数据语言",
                value = SettingsStore.language()
            ) { dialog = SettingsDialog.Language },
            SettingRow(
                title = "图片清晰度",
                desc = "海报与剧照画质",
                value = if (SettingsStore.highQuality()) "原图 (original)" else "高清 (w500 / w1280)"
            ) { dialog = SettingsDialog.Quality },
            SettingRow(
                title = "关于 TimeTv",
                desc = "TimeTv · 空壳影视客户端 · Compose for TV · 32 位兼容",
                value = "v${BuildConfig.VERSION_NAME}"
            ) { dialog = SettingsDialog.About }
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvTopNav(
            tabs = MainTab.entries.map { it.label },
            selectedIndex = 5,
            onSelect = { idx -> router.goMain(MainTab.entries[idx].screen) },
            modifier = Modifier.padding(horizontal = TvSafe.Horizontal),
            selectedFocusRequester = topNavFocus
        )
        Text(
            text = "设置",
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            color = TvColors.TextPrimary,
            modifier = Modifier.padding(start = TvSafe.Horizontal, bottom = 8.dp)
        )
        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .focusRestorer { firstFocus },
            contentPadding = PaddingValues(
                start = TvSafe.Horizontal,
                end = TvSafe.Horizontal,
                bottom = TvSafe.Bottom
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(rows, key = { _, row -> row.title }) { index, row ->
                TvCard(
                    onClick = row.onClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                        .then(if (index == 0) Modifier.navUpOnPreview(topNavFocus) else Modifier)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TvColors.TextPrimary)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                row.desc,
                                fontSize = 13.sp,
                                color = TvColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(20.dp))
                        Text(
                            row.value,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TvColors.AccentSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }

    when (val d = dialog) {
        SettingsDialog.Runtimes -> TvMessageDialog(
            title = "内置运行时",
            message = "Dex / JAR 猫源：DexClassLoader 自动加载订阅 spider 包\n" +
                "JavaScript 源：QuickJS（同步宿主接口）\n" +
                "Python 源：CPython 3.8 + lxml / requests / bs4 + base.spider 兼容层\n\n" +
                "三种运行时均已打包进 APK，不需要手动下载或开启。脚本由你配置的订阅提供，首次使用时自动下载到应用缓存。",
            onConfirm = { closeDialog() },
            onDismiss = { closeDialog() }
        )
        SettingsDialog.TmdbKey -> TvInputDialog(
            title = "TMDB API Key",
            description = "非必填，用于补充高清海报、剧照与演员信息；v3 Key 与 v4 Token 均可",
            hint = "32 位 v3 API Key 或 v4 Read Access Token",
            initialValue = SettingsStore.userApiKey(),
            password = true,
            statusText = status,
            onConfirm = { commitTmdbKey(it) },
            onDismiss = { closeDialog() }
        )
        SettingsDialog.PlaybackTemplate -> TvInputDialog(
            title = "播放源模板",
            description = "源已提供播放地址时此项仅作为回落",
            hint = "直链或带 {id} {type} {season} {episode} {title} 的模板",
            initialValue = SettingsStore.playbackTemplate(),
            statusText = status,
            onConfirm = { value ->
                SettingsStore.setPlaybackTemplate(value)
                refreshTick++
                closeDialog()
                router.toast("播放源模板已保存")
            },
            onDismiss = { closeDialog() }
        )
        SettingsDialog.AddSubscription -> TvInputDialog(
            title = "添加内容源订阅",
            description = "支持 TVBox 配置、base64、加密订阅、中文域名或单个 API 地址",
            hint = "https://... 配置订阅地址",
            statusText = status,
            onConfirm = { addSubscription(it) },
            onDismiss = { closeDialog() }
        )
        SettingsDialog.Subscriptions -> {
            val subs = SourceStore.subscriptions()
            val options = subs.map { "${it.name.ifBlank { "订阅" }} · ${it.url}" to it.url } +
                listOf("＋  添加订阅地址" to "__add__", "↻  刷新全部订阅" to "__refresh__")
            TvChoiceDialog(
                title = "内容源订阅",
                options = options,
                selectedValue = "",
                onSelect = { value ->
                    when (value) {
                        "__add__" -> {
                            status = "仅保存在本机。TVBox / 猫源 / py 源均可导入，脚本由内置运行时自动加载。"
                            dialog = SettingsDialog.AddSubscription
                        }
                        "__refresh__" -> refreshAll()
                        else -> subs.firstOrNull { it.url == value }
                            ?.let { dialog = SettingsDialog.SubscriptionActions(it) }
                    }
                },
                onDismiss = { closeDialog() }
            )
        }
        is SettingsDialog.SubscriptionActions -> {
            val sub = d.sub
            TvChoiceDialog(
                title = sub.url,
                options = listOf(
                    "↻  刷新此订阅" to "refresh",
                    "✕  删除此订阅" to "delete",
                    "返回" to "back"
                ),
                selectedValue = "",
                onSelect = { value ->
                    when (value) {
                        "refresh" -> refreshSubscription(sub.url)
                        "delete" -> {
                            SourceStore.removeSubscription(sub.url)
                            router.notifySourcesChanged()
                            refreshTick++
                            closeDialog()
                            router.toast("已删除订阅")
                        }
                        else -> dialog = SettingsDialog.Subscriptions
                    }
                },
                onDismiss = { closeDialog() }
            )
        }
        SettingsDialog.SitePick -> {
            val all = SourceStore.sites()
            val options = all.map { site ->
                val label = "${site.name} · ${site.kindLabel}" +
                    if (site.isSpider) " [脚本]" else if (!site.supported) " [不可用]" else ""
                label to site.key
            }
            TvChoiceDialog(
                title = "选择内容源",
                options = options,
                selectedValue = SourceStore.activeSiteKey(),
                onSelect = { key ->
                    val site = SourceStore.site(key)
                    if (site == null || !site.supported) {
                        dialog = SettingsDialog.Message(
                            "暂不可用",
                            "该站点缺少可用的 API 地址或 spider 包，无法加载。请刷新订阅或改用其他站点。"
                        )
                    } else {
                        SourceStore.setActiveSite(key)
                        router.notifySourcesChanged()
                        refreshTick++
                        closeDialog()
                        router.toast(
                            if (site.usesScript) "已切换到 ${site.name} · ${site.kindLabel}，将自动使用内置运行时"
                            else "已切换到 ${site.name}"
                        )
                    }
                },
                onDismiss = { closeDialog() }
            )
        }
        SettingsDialog.Region -> TvChoiceDialog(
            title = "地区",
            options = listOf("CN", "US", "JP", "KR", "GB", "FR").map { it to it },
            selectedValue = SettingsStore.region(),
            onSelect = { value ->
                SettingsStore.setRegion(value)
                refreshTick++
                closeDialog()
            },
            onDismiss = { closeDialog() }
        )
        SettingsDialog.Language -> TvChoiceDialog(
            title = "数据语言",
            options = listOf("简体中文" to "zh-CN", "English" to "en-US"),
            selectedValue = SettingsStore.language(),
            onSelect = { value ->
                SettingsStore.setLanguage(value)
                router.notifyKeyChanged()
                refreshTick++
                closeDialog()
            },
            onDismiss = { closeDialog() }
        )
        SettingsDialog.Quality -> TvChoiceDialog(
            title = "图片清晰度",
            options = listOf("高清 (w500 / w1280)" to "high", "原图 (original)" to "original"),
            selectedValue = if (SettingsStore.highQuality()) "original" else "high",
            onSelect = { value ->
                SettingsStore.setHighQuality(value == "original")
                router.notifyKeyChanged()
                refreshTick++
                closeDialog()
            },
            onDismiss = { closeDialog() }
        )
        SettingsDialog.About -> TvMessageDialog(
            title = "关于 TimeTv",
            message = "TimeTv v${BuildConfig.VERSION_NAME} · Compose for TV 架构\n" +
                "空壳影视客户端 · 32 位兼容\n" +
                "内置 Dex/JAR、QuickJS 与 Python 3.8 运行时\n" +
                "内容全部来自用户配置的订阅源",
            onConfirm = { closeDialog() },
            onDismiss = { closeDialog() }
        )
        is SettingsDialog.Message -> TvMessageDialog(
            title = d.title,
            message = d.text,
            onConfirm = { closeDialog() },
            onDismiss = { closeDialog() }
        )
        null -> Unit
    }
}
