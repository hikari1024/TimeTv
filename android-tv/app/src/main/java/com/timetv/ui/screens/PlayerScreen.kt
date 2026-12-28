@file:OptIn(androidx.media3.common.util.UnstableApi::class, androidx.compose.ui.ExperimentalComposeUiApi::class)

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.tv.material3.Text
import com.timetv.ui.AppRouter
import com.timetv.ui.Screen
import com.timetv.ui.TvButton
import com.timetv.ui.TvColors
import com.timetv.ui.TvSafe
import kotlinx.coroutines.delay

@OptIn(ExperimentalComposeUiApi::class)
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun PlayerScreen(router: AppRouter, state: Screen.Player) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var controls by remember { mutableStateOf(true) }
    var playWhenReady by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(true) }
    var ended by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(0L) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var seekNotice by remember { mutableStateOf<String?>(null) }
    var seekNoticeTick by remember { mutableIntStateOf(0) }
    var resumeAfterBackground by remember { mutableStateOf(false) }

    val pauseFocus = remember { FocusRequester() }
    val rootFocus = remember { FocusRequester() }
    val retryFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }

    val playbackHeaders = remember(state.headers) {
        state.headers.filterKeys { !it.equals("User-Agent", ignoreCase = true) }
    }
    val playbackUserAgent = remember(state.headers) {
        state.headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }
            ?.value ?: "okhttp/3.12.1"
    }
    val httpFactory = remember(state.playUrl, playbackHeaders, playbackUserAgent) {
        DefaultHttpDataSource.Factory()
            // 猫源 / 影视仓播放地址普遍按 okhttp UA 放行；有 header 时会被源返回值覆盖。
            .setUserAgent(playbackUserAgent)
            .setDefaultRequestProperties(playbackHeaders)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(20_000)
            .setAllowCrossProtocolRedirects(true)
    }
    val mediaSourceFactory = remember(httpFactory) {
        DefaultMediaSourceFactory(context.applicationContext)
            .setDataSourceFactory(httpFactory)
    }
    val player = remember(state.playUrl, state.headers) {
        ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
    }

    fun showSeekNotice(text: String) {
        seekNotice = text
        seekNoticeTick++
    }

    fun seekBy(deltaMs: Long) {
        val current = player.currentPosition.coerceAtLeast(0L)
        val target = (current + deltaMs).coerceAtLeast(0L).let {
            if (player.duration > 0) it.coerceAtMost(player.duration) else it
        }
        runCatching { player.seekTo(target) }
        positionMs = target
        showSeekNotice(if (deltaMs >= 0) "快进 10 秒" else "快退 10 秒")
    }

    fun togglePlay() {
        if (player.playbackState == Player.STATE_ENDED) {
            runCatching { player.seekTo(0) }
            ended = false
            playWhenReady = true
            player.play()
            return
        }
        playWhenReady = !playWhenReady
        player.playWhenReady = playWhenReady
    }

    fun retry() {
        errorMessage = null
        ended = false
        playWhenReady = true
        buffering = true
        reload++
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) buffering = false
            }

            override fun onPlayWhenReadyChanged(ready: Boolean, reason: Int) {
                playWhenReady = ready
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_BUFFERING -> buffering = true
                    Player.STATE_READY -> {
                        buffering = false
                        ended = false
                    }
                    Player.STATE_ENDED -> {
                        buffering = false
                        ended = true
                        controls = true
                        interactionTick++
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                buffering = false
                ended = false
                errorMessage = playbackErrorMessage(error)
                controls = true
                interactionTick++
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(state.playUrl, state.headers, reload) {
        errorMessage = null
        ended = false
        buffering = true
        playWhenReady = true
        runCatching {
            player.setMediaItem(
                androidx.media3.common.MediaItem.Builder()
                    .setUri(state.playUrl)
                    .build()
            )
            player.prepare()
            player.playWhenReady = true
        }.onFailure { e ->
            errorMessage = "播放器初始化失败：${e.message ?: e.javaClass.simpleName}"
            buffering = false
            controls = true
        }
    }

    // 屏幕关闭 / 应用退到后台时暂停，回到前台再续播，避免熄屏后继续消耗流量。
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (player.playWhenReady) {
                        resumeAfterBackground = true
                        player.pause()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (resumeAfterBackground) {
                        resumeAfterBackground = false
                        player.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(controls, errorMessage, ended, reload) {
        when {
            errorMessage != null -> runCatching { retryFocus.requestFocus() }
            controls -> runCatching { pauseFocus.requestFocus() }
            else -> runCatching { rootFocus.requestFocus() }
        }
    }

    // 控制条几秒无操作后自动收起，避免长期遮挡画面；任何按键会重新计时。
    LaunchedEffect(controls, interactionTick, errorMessage, ended) {
        if (controls && errorMessage == null && !ended) {
            delay(5_000)
            controls = false
        }
    }

    LaunchedEffect(controls, reload) {
        while (controls) {
            positionMs = runCatching { player.currentPosition }.getOrDefault(0L).coerceAtLeast(0L)
            durationMs = runCatching { player.duration }.getOrDefault(0L).coerceAtLeast(0L)
            delay(500)
        }
    }

    LaunchedEffect(seekNoticeTick) {
        if (seekNotice != null) {
            delay(900)
            seekNotice = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusable()
            .focusRequester(rootFocus)
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                interactionTick++
                val keyCode = ev.nativeKeyEvent.keyCode
                // 遥控器上的媒体键在控制条显示 / 隐藏时都可用。
                when (keyCode) {
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                    android.view.KeyEvent.KEYCODE_MEDIA_PLAY,
                    android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> {
                        togglePlay()
                        return@onPreviewKeyEvent true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                        seekBy(10_000)
                        return@onPreviewKeyEvent true
                    }
                    android.view.KeyEvent.KEYCODE_MEDIA_REWIND -> {
                        seekBy(-10_000)
                        return@onPreviewKeyEvent true
                    }
                }
                if (controls || errorMessage != null) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.DirectionCenter, Key.Enter -> {
                        controls = true
                        true
                    }
                    Key.DirectionLeft -> {
                        seekBy(-10_000)
                        true
                    }
                    Key.DirectionRight -> {
                        seekBy(10_000)
                        true
                    }
                    else -> false
                }
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    keepScreenOn = true
                    isFocusable = false
                }
            },
            update = { view ->
                if (view.player !== player) view.player = player
            }
        )

        if (buffering && errorMessage == null) {
            Text(
                text = "缓冲中…",
                fontSize = 18.sp,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0x99000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }

        seekNotice?.let { notice ->
            Text(
                text = notice,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0x99000000), RoundedCornerShape(8.dp))
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            )
        }

        val err = errorMessage
        if (err != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xEE0B0D12), RoundedCornerShape(12.dp))
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("播放失败", fontSize = 26.sp, color = TvColors.TextPrimary)
                Spacer(Modifier.height(10.dp))
                Text(err, fontSize = 15.sp, color = TvColors.TextSecondary)
                Spacer(Modifier.height(8.dp))
                Text(
                    "可尝试重试、返回重新选集，或搜索其他内容源。",
                    fontSize = 13.sp,
                    color = TvColors.TextMuted
                )
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    TvButton(
                        text = "重试",
                        onClick = { retry() },
                        modifier = Modifier.focusRequester(retryFocus),
                        primary = true
                    )
                    TvButton(
                        text = "搜索其他源",
                        onClick = {
                            router.push(
                                Screen.Search(
                                    query = state.item.title,
                                    notice = "播放地址无法播放，可尝试其他内容源"
                                )
                            )
                        },
                        modifier = Modifier.focusRequester(searchFocus)
                    )
                    TvButton(
                        text = "返回",
                        onClick = { router.pop() },
                        modifier = Modifier.focusRequester(backFocus)
                    )
                }
            }
        } else if (controls) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color(0xCC000000),
                                Color(0x33000000),
                                Color(0x44000000),
                                Color(0xDD000000)
                            )
                        )
                    )
                    .padding(horizontal = TvSafe.Horizontal, vertical = 28.dp)
            ) {
                Text(
                    text = state.title,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = TvColors.TextPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "OK 显示/隐藏控制条 · ← → 快退/快进 10 秒 · 返回键退出",
                    fontSize = 13.sp,
                    color = TvColors.TextSecondary
                )
                Spacer(Modifier.weight(1f))
                if (state.headers.isNotEmpty()) {
                    Text(
                        text = "已应用源播放请求头（${state.headers.keys.joinToString(" · ")})",
                        fontSize = 12.sp,
                        color = TvColors.TextMuted
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (durationMs > 0) {
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "${formatTime(positionMs)} / ${formatTime(durationMs)}",
                            fontSize = 13.sp,
                            color = TvColors.TextSecondary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .background(Color(0x55FFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(
                                    (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                                )
                                .height(4.dp)
                                .background(TvColors.Accent)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }
                Row(
                    modifier = Modifier
                        .focusGroup()
                        .focusRestorer { pauseFocus },
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvButton(text = "←  返回", onClick = { router.pop() })
                    TvButton(text = "⏪  -10s", onClick = { seekBy(-10_000) })
                    TvButton(
                        text = when {
                            ended -> "↻  重播"
                            playWhenReady -> "⏸  暂停"
                            else -> "▶  播放"
                        },
                        onClick = {
                            interactionTick++
                            togglePlay()
                        },
                        modifier = Modifier.focusRequester(pauseFocus),
                        primary = true
                    )
                    TvButton(text = "+10s  ⏩", onClick = { seekBy(10_000) })
                    Spacer(Modifier.width(8.dp))
                    TvButton(text = "隐藏控制条", onClick = { controls = false })
                }
            }
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000).toInt()
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds)
    else "%02d:%02d".format(minutes, seconds)
}

private fun playbackErrorMessage(error: PlaybackException): String {
    val detail = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ->
            "无法连接到播放地址，请检查网络。"
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ->
            "播放地址读取超时，源服务器响应较慢。"
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> "播放地址返回了错误状态。"
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> "播放地址不存在或已失效。"
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
            "播放地址格式不受支持或文件已损坏。"
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
            "设备无法解码此视频格式。"
        else -> "播放器错误（${error.errorCodeName}）。"
    }
    return detail
}
