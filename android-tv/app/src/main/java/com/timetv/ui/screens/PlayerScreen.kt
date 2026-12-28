package com.timetv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.tv.material3.Text
import com.timetv.ui.AppRouter
import com.timetv.ui.Screen
import com.timetv.ui.TvButton
import com.timetv.ui.TvColors
import com.timetv.ui.TvSafe

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PlayerScreen(router: AppRouter, state: Screen.Player) {
    var controls by remember { mutableStateOf(true) }
    var playing by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var videoView by remember { mutableStateOf<android.widget.VideoView?>(null) }
    val pauseFocus = remember { FocusRequester() }
    val rootFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }

    LaunchedEffect(controls, errorMessage) {
        if (errorMessage != null) runCatching { retryFocus.requestFocus() }
        else if (controls) runCatching { pauseFocus.requestFocus() }
        else runCatching { rootFocus.requestFocus() }
    }

    DisposableEffect(Unit) {
        onDispose { videoView?.stopPlayback() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusable()
            .focusRequester(rootFocus)
            .onKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                if (controls) return@onKeyEvent false
                when (ev.key) {
                    Key.DirectionCenter, Key.Enter -> {
                        controls = true
                        true
                    }
                    Key.DirectionLeft -> {
                        videoView?.seekTo(maxOf(0, (videoView?.currentPosition ?: 0) - 10_000))
                        true
                    }
                    Key.DirectionRight -> {
                        videoView?.let { it.seekTo(minOf(it.duration, it.currentPosition + 10_000)) }
                        true
                    }
                    else -> false
                }
            }
    ) {
        androidx.compose.runtime.key(reload, state.playUrl) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    android.widget.VideoView(ctx).apply {
                        isFocusable = false
                        isFocusableInTouchMode = false
                        setOnErrorListener { _, what, _ ->
                            errorMessage = "播放失败（错误码 $what），请检查播放地址或源是否可用"
                            controls = true
                            true
                        }
                        setOnPreparedListener { start() }
                        setOnCompletionListener { playing = false }
                        videoView = this
                        errorMessage = null
                        playing = true
                        setVideoPath(state.playUrl)
                    }
                },
                update = { vv -> videoView = vv }
            )
        }

        val err = errorMessage
        if (err != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xCC0B0D12))
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("播放失败", fontSize = 24.sp, color = TvColors.TextPrimary)
                Spacer(Modifier.height(10.dp))
                Text(err, fontSize = 15.sp, color = TvColors.TextSecondary)
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TvButton(
                        text = "重试",
                        onClick = { reload++ },
                        modifier = Modifier.focusRequester(retryFocus),
                        primary = true
                    )
                    TvButton(text = "返回", onClick = { router.pop() })
                }
            }
        } else if (controls) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000))
                    .padding(horizontal = TvSafe.Horizontal, vertical = 28.dp)
            ) {
                Text(
                    text = state.title,
                    fontSize = 26.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    color = TvColors.TextPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "OK 隐藏控制条 · 隐藏后 ← → 快退/快进 · 返回键退出",
                    fontSize = 13.sp,
                    color = TvColors.TextSecondary
                )
                Spacer(Modifier.weight(1f))
                Row(
                    modifier = Modifier
                        .focusGroup()
                        .focusRestorer { pauseFocus },
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvButton(text = "←  返回", onClick = { router.pop() })
                    TvButton(text = "⏪  -10s", onClick = {
                        videoView?.seekTo(maxOf(0, (videoView?.currentPosition ?: 0) - 10_000))
                    })
                    TvButton(
                        text = if (playing) "⏸  暂停" else "▶  播放",
                        onClick = {
                            videoView?.let { vv ->
                                if (vv.isPlaying) { vv.pause(); playing = false }
                                else { vv.start(); playing = true }
                            }
                        },
                        modifier = Modifier.focusRequester(pauseFocus),
                        primary = true
                    )
                    TvButton(text = "+10s  ⏩", onClick = {
                        videoView?.let { vv -> vv.seekTo(minOf(vv.duration, vv.currentPosition + 10_000)) }
                    })
                    Spacer(Modifier.width(8.dp))
                    TvButton(text = "隐藏控制条", onClick = { controls = false })
                }
            }
        }
    }
}
