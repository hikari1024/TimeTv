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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.timetv.data.HistoryEntry
import com.timetv.data.ImageResolver
import com.timetv.data.SettingsStore
import com.timetv.data.SourceStore
import com.timetv.data.TmdbRepository
import com.timetv.ui.AppRouter
import com.timetv.ui.MainTab
import com.timetv.ui.Screen
import com.timetv.ui.TvButton
import com.timetv.ui.TvCard
import com.timetv.ui.TvColors
import com.timetv.ui.TvFocus
import com.timetv.ui.TvRemoteImage
import com.timetv.ui.TvSafe
import com.timetv.ui.TvStateBox
import com.timetv.ui.TvTopNav
import com.timetv.ui.navUpOnPreview
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 本地播放历史：记录最近打开过的点播内容，再次进入时优先重新拉取详情以刷新播放地址 */
@Composable
fun HistoryScreen(router: AppRouter) {
    var entries by remember { mutableStateOf(SettingsStore.history()) }
    var version by remember { mutableIntStateOf(0) }
    val firstFocus = remember { FocusRequester() }
    val actionFocus = remember { FocusRequester() }
    val topNavFocus = remember { FocusRequester() }

    LaunchedEffect(version) { entries = SettingsStore.history() }
    LaunchedEffect(entries) {
        if (entries.isNotEmpty()) runCatching { firstFocus.requestFocus() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvTopNav(
            tabs = MainTab.entries.map { it.label },
            selectedIndex = 3,
            onSelect = { idx -> router.goMain(MainTab.entries[idx].screen) },
            modifier = Modifier.padding(horizontal = TvSafe.Horizontal),
            selectedFocusRequester = topNavFocus
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = TvSafe.Horizontal, end = TvSafe.Horizontal, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "历史",
                fontSize = 30.sp,
                fontWeight = FontWeight.Black,
                color = TvColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
            if (entries.isNotEmpty()) {
                TvButton(
                    text = "清空历史",
                    onClick = {
                        SettingsStore.clearHistory()
                        version++
                    },
                    fontSize = 14,
                    horizontalPadding = 18.dp,
                    modifier = Modifier.navUpOnPreview(topNavFocus)
                )
            }
        }

        if (entries.isEmpty()) {
            TvStateBox(
                title = "还没有观看记录",
                description = "从首页或搜索打开任意影片并播放后，会在这里保留最近观看记录。",
                actionLabel = "去首页",
                onAction = { router.goMain(Screen.Home) },
                actionFocus = actionFocus,
                actionUpFocus = topNavFocus
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRestorer { firstFocus },
                contentPadding = PaddingValues(
                    start = TvSafe.Horizontal,
                    end = TvSafe.Horizontal,
                    top = 8.dp,
                    bottom = TvSafe.Bottom
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(entries, key = { _, entry -> "${entry.item.key}:${entry.episodeTitle}:${entry.watchedAt}" }) { index, entry ->
                    HistoryCard(
                        entry = entry,
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        onClick = {
                            val site = SourceStore.site(entry.item.siteKey)
                            if (site != null && site.supported && entry.item.vodId.isNotBlank()) {
                                router.push(Screen.Detail(entry.item))
                            } else {
                                router.openPlayer(entry.item, entry.episodeTitle, entry.url, recordHistory = false)
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(
    entry: HistoryEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val choice = ImageResolver.poster(entry.item, SettingsStore.hasApiKey())
    val poster = TmdbRepository.posterUrl(choice.primary)
    val fallback = TmdbRepository.posterUrl(choice.fallback)
    TvCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvRemoteImage(
                primaryUrl = poster,
                fallbackUrl = fallback,
                contentDescription = entry.item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(78.dp)
                    .height(112.dp)
                    .clip(TvFocus.PosterShape)
            )
            Spacer(Modifier.width(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.item.title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = entry.episodeTitle,
                    fontSize = 15.sp,
                    color = TvColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                        .format(Date(entry.watchedAt)),
                    fontSize = 13.sp,
                    color = TvColors.TextMuted
                )
            }
            Text(
                text = "继续观看  ›",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = TvColors.AccentSoft
            )
        }
    }
}
