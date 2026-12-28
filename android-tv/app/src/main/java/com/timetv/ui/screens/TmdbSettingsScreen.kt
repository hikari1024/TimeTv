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
import androidx.compose.runtime.mutableIntStateOf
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
import com.timetv.data.SettingsStore
import com.timetv.data.TmdbRepository
import com.timetv.ui.AppRouter
import com.timetv.ui.MainTab
import com.timetv.ui.TvButton
import com.timetv.ui.TvCard
import com.timetv.ui.TvChoiceDialog
import com.timetv.ui.TvColors
import com.timetv.ui.TvInputDialog
import com.timetv.ui.TvSafe
import com.timetv.ui.TvTopNav
import com.timetv.ui.navUpOnPreview

private sealed interface TmdbDialog {
    data object ApiKey : TmdbDialog
    data object Region : TmdbDialog
    data object Language : TmdbDialog
    data object Quality : TmdbDialog
}

private data class TmdbSettingRow(
    val title: String,
    val desc: String,
    val value: String,
    val onClick: () -> Unit
)

/** 设置 → TMDB 设置：统一管理 TMDB 相关的 Key、地区、语言与图片清晰度 */
@Composable
fun TmdbSettingsScreen(router: AppRouter) {
    var dialog by remember { mutableStateOf<TmdbDialog?>(null) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val firstFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val topNavFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }

    fun closeDialog() {
        dialog = null
        status = ""
        busy = false
    }

    fun commitApiKey(value: String) {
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
            TmdbSettingRow(
                title = "TMDB API Key",
                desc = "可选：补充海报、背景、艺术字标题、剧照与演员信息（v3 Key 或 v4 Token）",
                value = SettingsStore.apiKeyMasked()
            ) {
                status = "Key 仅保存在本机，不会上传。留空保存可清除；非必填。"
                dialog = TmdbDialog.ApiKey
            },
            TmdbSettingRow(
                title = "地区",
                desc = "影响 TMDB 热门榜与上映地区",
                value = SettingsStore.region()
            ) { dialog = TmdbDialog.Region },
            TmdbSettingRow(
                title = "数据语言",
                desc = "影响 TMDB 标题、简介与艺术字 Logo 的语言",
                value = SettingsStore.language()
            ) { dialog = TmdbDialog.Language },
            TmdbSettingRow(
                title = "图片清晰度",
                desc = "海报、背景、艺术字标题与剧照的画质",
                value = if (SettingsStore.highQuality()) "原图 (original)" else "高清 (w500 / w1280)"
            ) { dialog = TmdbDialog.Quality }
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
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = TvSafe.Horizontal, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "TMDB 设置",
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    color = TvColors.TextPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "统一管理 TMDB 的 API Key、地区、语言与图片清晰度",
                    fontSize = 13.sp,
                    color = TvColors.TextSecondary
                )
            }
            Spacer(Modifier.width(20.dp))
            TvButton(
                text = "←  返回设置",
                onClick = { router.pop() },
                fontSize = 15,
                horizontalPadding = 18.dp,
                modifier = Modifier
                    .focusRequester(backFocus)
                    .navUpOnPreview(topNavFocus)
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .focusRestorer { firstFocus },
            contentPadding = PaddingValues(
                start = TvSafe.Horizontal,
                end = TvSafe.Horizontal,
                top = 6.dp,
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
                        .then(if (index == 0) Modifier.navUpOnPreview(backFocus) else Modifier)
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

    when (dialog) {
        TmdbDialog.ApiKey -> TvInputDialog(
            title = "TMDB API Key",
            description = "非必填，用于补充海报、背景、艺术字标题、剧照与演员信息；v3 Key 与 v4 Token 均可",
            hint = "32 位 v3 API Key 或 v4 Read Access Token",
            initialValue = SettingsStore.userApiKey(),
            password = true,
            statusText = status,
            onConfirm = { commitApiKey(it) },
            onDismiss = { closeDialog() }
        )
        TmdbDialog.Region -> TvChoiceDialog(
            title = "地区",
            options = listOf("CN", "US", "JP", "KR", "GB", "FR").map { it to it },
            selectedValue = SettingsStore.region(),
            onSelect = { value ->
                SettingsStore.setRegion(value)
                router.notifyKeyChanged()
                refreshTick++
                closeDialog()
            },
            onDismiss = { closeDialog() }
        )
        TmdbDialog.Language -> TvChoiceDialog(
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
        TmdbDialog.Quality -> TvChoiceDialog(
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
        null -> Unit
    }
}
