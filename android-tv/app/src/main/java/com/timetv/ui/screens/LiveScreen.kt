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
import com.timetv.data.LiveGroup
import com.timetv.data.LiveRepository
import com.timetv.ui.AppRouter
import com.timetv.ui.MainTab
import com.timetv.ui.TvCard
import com.timetv.ui.TvColors
import com.timetv.ui.TvLoading
import com.timetv.ui.navUpOnPreview
import com.timetv.ui.TvSafe
import com.timetv.ui.TvStateBox
import com.timetv.ui.TvTopNav

/** 直播：读取当前订阅 lives[] 中的 M3U / TXT 列表，直接交给播放器播放 */
@Composable
fun LiveScreen(router: AppRouter) {
    var groups by remember { mutableStateOf<List<LiveGroup>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    val firstFocus = remember { FocusRequester() }
    val actionFocus = remember { FocusRequester() }
    val topNavFocus = remember { FocusRequester() }

    LaunchedEffect(reload) {
        loading = true
        error = null
        groups = null
        LiveRepository.load(
            onSuccess = {
                groups = it
                loading = false
            },
            onError = {
                error = it.message ?: "直播列表加载失败"
                loading = false
            }
        )
    }

    LaunchedEffect(groups) {
        if (!groups.isNullOrEmpty()) runCatching { firstFocus.requestFocus() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TvTopNav(
            tabs = MainTab.entries.map { it.label },
            selectedIndex = 1,
            onSelect = { idx -> router.goMain(MainTab.entries[idx].screen) },
            modifier = Modifier.padding(horizontal = TvSafe.Horizontal),
            selectedFocusRequester = topNavFocus
        )
        Text(
            text = "直播",
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            color = TvColors.TextPrimary,
            modifier = Modifier.padding(start = TvSafe.Horizontal, bottom = 10.dp)
        )

        when {
            loading -> TvLoading("正在加载直播列表…")
            error != null -> TvStateBox(
                title = "直播暂不可用",
                description = error.orEmpty() + "\n可在订阅配置的 lives[] 中添加 M3U / TXT 直播列表后刷新订阅。",
                actionLabel = "重试",
                onAction = { reload++ },
                actionFocus = actionFocus,
                actionUpFocus = topNavFocus
            )
            groups.isNullOrEmpty() -> TvStateBox(
                title = "暂无直播频道",
                description = "当前订阅的直播列表为空，可刷新订阅或切换包含直播的内容源。",
                actionLabel = "重试",
                onAction = { reload++ },
                actionFocus = actionFocus,
                actionUpFocus = topNavFocus
            )
            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .focusRestorer { firstFocus },
                contentPadding = PaddingValues(
                    start = TvSafe.Horizontal,
                    end = TvSafe.Horizontal,
                    bottom = TvSafe.Bottom
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                groups!!.forEachIndexed { groupIndex, group ->
                    item(key = "group:$groupIndex:${group.name}") {
                        Text(
                            text = "${group.name}  ·  ${group.channels.size}",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = TvColors.TextSecondary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                        )
                    }
                    itemsIndexed(
                        group.channels,
                        key = { index, channel -> "$groupIndex:$index:${channel.name}:${channel.url}" }
                    ) { index, channel ->
                        TvCard(
                            onClick = { router.openLivePlayer(channel.name, channel.url) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (groupIndex == 0 && index == 0) Modifier.focusRequester(firstFocus)
                                    else Modifier
                                )
                                .then(
                                    if (groupIndex == 0 && index == 0) Modifier.navUpOnPreview(topNavFocus)
                                    else Modifier
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "●",
                                    fontSize = 14.sp,
                                    color = TvColors.AccentSoft
                                )
                                Spacer(Modifier.width(14.dp))
                                Text(
                                    text = channel.name,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TvColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "LIVE",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = TvColors.TextMuted
                                )
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(8.dp)) }
            }
        }
    }
}
