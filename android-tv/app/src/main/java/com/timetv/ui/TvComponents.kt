@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package com.timetv.ui

import android.content.Context
import android.view.inputmethod.InputMethodManager
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Tab
import androidx.tv.material3.TabRow
import androidx.tv.material3.Text
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import com.timetv.R
import com.timetv.data.ImageResolver
import com.timetv.data.MediaItem
import com.timetv.data.MediaRow
import com.timetv.data.SettingsStore
import com.timetv.data.TmdbRepository

/**
 * 页面最上方的可聚焦控件使用：按上键时不去按几何位置找最近的导航项，
 * 而是直接跳到当前选中的 Tab。
 */
fun Modifier.navUpOnPreview(navUpFocus: FocusRequester?): Modifier {
    if (navUpFocus == null) return this
    return this.onPreviewKeyEvent { ev ->
        if (ev.type == KeyEventType.KeyDown && ev.key == Key.DirectionUp) {
            runCatching { navUpFocus.requestFocus() }
            true
        } else false
    }
}

// ---------------------------------------------------------------------------
// 通用 TV 交互原语：所有可交互元素一律使用 tv-material3 组件 + TvFocus 统一焦点态
// ---------------------------------------------------------------------------

@Composable
fun TvButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    focused: Boolean = false,
    primary: Boolean = false,
    fontSize: Int = 17,
    horizontalPadding: Dp = 26.dp
) {
    val focusEnabled = LocalTvFocusEnabled.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focused) {
        if (focused) runCatching { focusRequester.requestFocus() }
    }
    Button(
        onClick = onClick,
        modifier = modifier
            .then(if (focused) Modifier.focusRequester(focusRequester) else Modifier)
            // 只在首页被覆盖时关闭焦点；激活时不额外写 canFocus，保持原本的焦点链。
            .then(if (focusEnabled) Modifier else Modifier.focusProperties { canFocus = false }),
        enabled = enabled,
        shape = ButtonDefaults.shape(shape = TvFocus.SmallShape),
        colors = if (primary) {
            ButtonDefaults.colors(
                containerColor = TvColors.Accent,
                contentColor = Color.White,
                focusedContainerColor = TvColors.AccentSoft,
                focusedContentColor = Color.White,
                pressedContainerColor = TvColors.AccentSoft,
                pressedContentColor = Color.White,
                disabledContainerColor = TvColors.Surface,
                disabledContentColor = TvColors.TextMuted
            )
        } else TvFocus.buttonColors(),
        scale = TvFocus.buttonScale(),
        border = TvFocus.buttonBorder(),
        glow = TvFocus.buttonGlow(),
        contentPadding = PaddingValues(horizontal = horizontalPadding, vertical = 13.dp)
    ) {
        Text(
            text = text,
            fontSize = fontSize.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TvCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = TvFocus.Shape,
    border: androidx.tv.material3.CardBorder = TvFocus.cardBorder(),
    scale: androidx.tv.material3.CardScale = TvFocus.cardScale(),
    useGlow: Boolean = true,
    content: @Composable ColumnScope.() -> Unit
) {
    val focusEnabled = LocalTvFocusEnabled.current
    Card(
        onClick = onClick,
        modifier = modifier.then(
            if (focusEnabled) Modifier else Modifier.focusProperties { canFocus = false }
        ),
        shape = CardDefaults.shape(shape = shape),
        colors = TvFocus.cardColors(),
        scale = scale,
        border = border,
        glow = if (useGlow) TvFocus.cardGlow() else TvFocus.noGlow()
    ) {
        content()
    }
}

/**
 * 顶部主导航。
 *
 * 不使用 tv-material 的 TabRow：其默认 PillIndicator 在导航获得焦点时会用
 * `colorScheme.onSurface`（近白）铺满选中项，与我们的白色文字叠加成「白底白字」；
 * 且 TabRow 的左右焦点搜索依赖 horizontalScroll/selectableGroup，在部分盒子上会断链。
 *
 * 这里改为自绘 Row，显式声明 left/right 焦点映射：聚焦时为白色边框 + 白色半透明底，
 * 选中时为红色边框 + 红色半透明底；OK 才切页（左右键只移动焦点）。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvTopNav(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    selectedFocusRequester: FocusRequester? = null,
    /** 首页把导航叠在 Hero 上时，下键需要显式回到底层内容 */
    downFocusRequester: FocusRequester? = null
) {
    val focusEnabled = LocalTvFocusEnabled.current
    val requesters = remember(tabs.size, selectedIndex, selectedFocusRequester) {
        List(tabs.size) { index ->
            if (index == selectedIndex && selectedFocusRequester != null) {
                selectedFocusRequester
            } else {
                FocusRequester()
            }
        }
    }
    Row(
        modifier = modifier.fillMaxWidth().height(TvSafe.NavHeight),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .focusGroup()
                .focusProperties {
                    // 从内容区按上键进入导航时，直达当前选中 Tab
                    enter = { requesters.getOrNull(selectedIndex) ?: FocusRequester.Default }
                },
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, label ->
                var focused by remember(index) { mutableStateOf(false) }
                val selected = index == selectedIndex
                val focusColor = Color.White
                val borderColor = when {
                    focused -> focusColor
                    selected -> TvColors.Accent
                    else -> Color.Transparent
                }
                val backgroundColor = when {
                    focused -> focusColor.copy(alpha = 0.16f)
                    selected -> TvColors.Accent.copy(alpha = 0.18f)
                    else -> Color.Transparent
                }
                Box(
                    modifier = Modifier
                        .padding(horizontal = 8.dp)
                        .focusRequester(requesters[index])
                        .focusProperties {
                            // 显式左右映射：任何盒子上都能用左右键切换菜单
                            left = requesters.getOrNull(index - 1) ?: FocusRequester.Default
                            right = requesters.getOrNull(index + 1) ?: FocusRequester.Default
                        }
                        .onFocusChanged { focused = it.isFocused }
                        .then(if (focusEnabled) Modifier else Modifier.focusProperties { canFocus = false })
                        .focusable()
                        .onKeyEvent { ev ->
                            if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when {
                                // 首页导航叠在 Hero 上，必须显式指定下键目标；否则焦点会困在导航栏。
                                ev.key == Key.DirectionDown && downFocusRequester != null -> {
                                    runCatching { downFocusRequester.requestFocus() }
                                    true
                                }
                                ev.key == Key.DirectionCenter || ev.key == Key.Enter ||
                                    ev.key == Key.NumPadEnter -> {
                                    onSelect(index)
                                    true
                                }
                                else -> false
                            }
                        }
                        .clip(TvFocus.SmallShape)
                        .background(backgroundColor, TvFocus.SmallShape)
                        .border(
                            width = if (focused || selected) 2.dp else 0.dp,
                            color = borderColor,
                            shape = TvFocus.SmallShape
                        )
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 20.sp,
                        fontWeight = if (focused || selected) FontWeight.Bold else FontWeight.Medium,
                        color = when {
                            focused -> Color.White
                            selected -> Color.White
                            else -> TvColors.TextSecondary
                        }
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 海报卡片 / 横向行 / Hero 轮播
// ---------------------------------------------------------------------------

/**
 * 带兜底的远程图片：主地址失败时自动切换到备用地址（例如 TMDB 图不可达时改走站源图），
 * 两者都失败才显示占位图。
 */
@Composable
fun TvRemoteImage(
    primaryUrl: String?,
    fallbackUrl: String? = null,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    var fallbackUsed by remember(primaryUrl, fallbackUrl) { mutableStateOf(false) }
    val usingFallback = fallbackUsed || primaryUrl.isNullOrBlank()
    val model = if (usingFallback) fallbackUrl else primaryUrl
    if (model.isNullOrBlank()) {
        Image(
            painter = painterResource(R.drawable.placeholder_poster),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier
        )
    } else {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            placeholder = painterResource(R.drawable.placeholder_poster),
            error = painterResource(R.drawable.placeholder_poster),
            contentScale = contentScale,
            modifier = modifier,
            onError = {
                if (!usingFallback && !fallbackUrl.isNullOrBlank() && fallbackUrl != primaryUrl) {
                    fallbackUsed = true
                }
            }
        )
    }
}

@Composable
fun TvPosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 178.dp,
    showRank: Int? = null,
    cardHeight: Dp = 254.dp,
    showText: Boolean = true,
    borderless: Boolean = false,
    preferSourcePoster: Boolean = false
) {
    val choice = ImageResolver.poster(
        item = item,
        tmdbEnabled = SettingsStore.hasApiKey(),
        preferSource = preferSourcePoster
    )
    val poster = TmdbRepository.posterUrl(choice.primary)
    val fallbackPoster = TmdbRepository.posterUrl(choice.fallback)
    val cardShape = if (borderless) TvFocus.PosterShape else TvFocus.Shape
    TvCard(
        onClick = onClick,
        modifier = modifier.width(width),
        shape = cardShape,
        border = if (borderless) TvFocus.borderlessCardBorder() else TvFocus.cardBorder(),
        scale = if (borderless) TvFocus.borderlessCardScale() else TvFocus.cardScale(),
        useGlow = !borderless
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight)
                .clip(cardShape)
                .background(TvColors.Surface2)
        ) {
            TvRemoteImage(
                primaryUrl = poster,
                fallbackUrl = fallbackPoster,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize()
            )
            if (showText) {
                // 底部信息渐变，保证文字在任意海报上都可读
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .height(96.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xDD07090D))
                            )
                        )
                )
                if (showRank != null) {
                    Text(
                        text = showRank.toString(),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Black,
                        color = TvColors.AccentSoft,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 12.dp, top = 6.dp)
                    )
                }
                if (item.remarks.isNotBlank()) {
                    Text(
                        text = item.remarks,
                        fontSize = 11.sp,
                        color = TvColors.Gold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(Color(0xAA07090D), TvFocus.SmallShape)
                            .padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = item.title,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = TvColors.TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildList {
                        if (item.year.isNotBlank()) add(item.year)
                        if (item.voteAverage > 0) add("★ ${item.rating}")
                    }.joinToString(" · ")
                    if (meta.isNotBlank()) {
                        Text(
                            text = meta,
                            fontSize = 12.sp,
                            color = TvColors.TextSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * 横向内容行：focusRestorer 保证从详情返回时回到该行上次聚焦的卡片。
 * 首项可绑定 focusRequester，用于页面进入时自动给首项焦点。
 */
@Composable
fun TvMediaRow(
    row: MediaRow,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    firstItemFocus: FocusRequester? = null,
    cardWidth: Dp = 178.dp,
    cardHeight: Dp = 254.dp,
    posterOnly: Boolean = false,
    borderless: Boolean = false,
    preferSourcePoster: Boolean = false,
    focusKeyOf: ((Int, MediaItem) -> String)? = null,
    focusRequesters: MutableMap<String, FocusRequester>? = null,
    onFocusKeyChanged: ((String) -> Unit)? = null,
    firstItemNavUpFocus: FocusRequester? = null
) {
    val focusEnabled = LocalTvFocusEnabled.current
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = row.title,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            color = TvColors.TextPrimary,
            modifier = Modifier.padding(start = TvSafe.Horizontal, bottom = 12.dp)
        )
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (focusEnabled) Modifier else Modifier.focusProperties { canFocus = false })
                .focusRestorer(),
            contentPadding = PaddingValues(
                start = TvSafe.Horizontal,
                end = TvSafe.Horizontal,
                // 放大后的可见溢出约为高度的 8%，必须给上下留足空间，避免聚焦时被 LazyRow 裁切
                top = if (borderless) 26.dp else 10.dp,
                bottom = if (borderless) 30.dp else 18.dp
            ),
            horizontalArrangement = Arrangement.spacedBy(TvSafe.CardGap)
        ) {
            itemsIndexed(row.items) { index, item ->
                val cardFocusKey = focusKeyOf?.invoke(index, item)
                val keyRequester = if (cardFocusKey != null) {
                    focusRequesters?.getOrPut(cardFocusKey) { FocusRequester() }
                } else null
                TvPosterCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    showRank = if (row.ranked) index + 1 else null,
                    width = cardWidth,
                    cardHeight = cardHeight,
                    showText = !posterOnly,
                    borderless = borderless,
                    preferSourcePoster = preferSourcePoster,
                    modifier = Modifier
                        .then(
                            if (keyRequester != null) {
                                Modifier
                                    .focusRequester(keyRequester)
                                    .onFocusChanged { state ->
                                        if (state.isFocused && cardFocusKey != null) {
                                            onFocusKeyChanged?.invoke(cardFocusKey)
                                        }
                                    }
                            } else Modifier
                        )
                        .then(
                            if (index == 0 && firstItemFocus != null) {
                                Modifier.focusRequester(firstItemFocus)
                            } else Modifier
                        )
                        .then(
                            if (index == 0) Modifier.navUpOnPreview(firstItemNavUpFocus) else Modifier
                        )
                )
            }
        }
    }
}

/**
 * Hero 轮播：TV 习惯是左右键切换轮播、OK 进入详情、下键离开轮播进入内容行。
 * 焦点始终停留在 Hero 卡片上，并配有点位指示器。
 */
@Composable
fun TvHeroCarousel(
    items: List<MediaItem>,
    onSelect: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    heroFocus: FocusRequester? = null,
    onFocused: (() -> Unit)? = null,
    navUpFocus: FocusRequester? = null
) {
    if (items.isEmpty()) return
    val carouselKey = items.joinToString("|") { "${it.siteKey}:${it.vodId}:${it.key}:${it.title}" }
    // TMDB 异步补图只替换图片字段，不改变影片身份；不能因列表对象变化把轮播重置到第一张。
    var current by remember(carouselKey) { mutableStateOf(0) }
    val item = items[current.coerceIn(0, items.lastIndex)]
    val backdropChoice = ImageResolver.backdrop(item, SettingsStore.hasApiKey())
    val backdrop = TmdbRepository.backdropUrl(backdropChoice.primary, high = true)
    val fallbackBackdrop = TmdbRepository.backdropUrl(backdropChoice.fallback, high = true)
    var focused by remember { mutableStateOf(false) }
    val heroImageScale by animateFloatAsState(
        targetValue = if (focused) 1.035f else 1f,
        animationSpec = tween(220),
        label = "heroImageFocusScale"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(400.dp)
        ) {
            TvCard(
                onClick = { onSelect(item) },
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (heroFocus != null) Modifier.focusRequester(heroFocus) else Modifier)
                    .onFocusChanged {
                        focused = it.isFocused
                        if (it.isFocused) onFocused?.invoke()
                    }
                    .navUpOnPreview(navUpFocus)
                    .onKeyEvent { ev ->
                        if (ev.type != KeyEventType.KeyDown) return@onKeyEvent false
                        if (items.size <= 1) return@onKeyEvent false
                        when (ev.key) {
                            Key.DirectionRight -> {
                                current = (current + 1) % items.size
                                true
                            }
                            Key.DirectionLeft -> {
                                current = (current - 1 + items.size) % items.size
                                true
                            }
                            else -> false
                        }
                    },
                shape = RoundedCornerShape(0.dp),
                border = TvFocus.borderlessCardBorder(),
                scale = CardDefaults.scale(scale = 1f, focusedScale = 1f, pressedScale = 1f),
                useGlow = false
            ) {
                Box(Modifier.fillMaxSize()) {
                    TvRemoteImage(
                        primaryUrl = backdrop,
                        fallbackUrl = fallbackBackdrop,
                        contentDescription = item.title,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = heroImageScale
                                scaleY = heroImageScale
                            }
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color(0xE607090D),
                                        Color(0x9907090D),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    // 底部渐变：让 Hero 的图片自然溶入页面背景，避免在片单上方出现一条硬边。
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.48f to Color.Transparent,
                                    0.78f to Color(0x9907090D),
                                    1f to TvColors.Bg
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth(0.66f)
                            .padding(horizontal = TvSafe.Horizontal, vertical = 30.dp)
                    ) {
                        TvArtworkTitle(
                            logoUrl = TmdbRepository.logoUrl(item.tmdbLogoPath),
                            title = item.title
                        )
                        Spacer(Modifier.height(8.dp))
                        val meta = buildList {
                            if (item.year.isNotBlank()) add(item.year)
                            if (item.tmdbVoteAverage > 0) {
                                add("TMDB ★ ${String.format("%.1f", item.tmdbVoteAverage)}")
                            } else if (item.voteAverage > 0) {
                                add("★ ${item.rating}")
                            }
                        }.joinToString("  ·  ")
                        if (meta.isNotBlank()) {
                            Text(text = meta, fontSize = 15.sp, color = TvColors.Gold)
                        }
                        val heroOverview = item.tmdbOverview.ifBlank { item.overview }
                        if (heroOverview.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = heroOverview,
                                fontSize = 15.sp,
                                color = TvColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (items.size > 1) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(24.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items.indices.forEach { idx ->
                                Box(
                                    Modifier
                                        .size(if (idx == current) 24.dp else 8.dp, 8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (idx == current) TvColors.AccentSoft
                                            else TvColors.TextMuted.copy(alpha = 0.5f)
                                        )
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 首页 Hero / 详情页标题：优先显示 TMDB 艺术字 Logo，无 Key、无 Logo 或加载失败时回退到纯文本 */
@Composable
fun TvArtworkTitle(
    logoUrl: String?,
    title: String,
    modifier: Modifier = Modifier,
    width: Dp = 440.dp,
    height: Dp = 112.dp,
    fontSize: Int = 34
) {
    if (logoUrl == null) {
        ArtworkFallbackTitle(title, fontSize, modifier)
        return
    }
    SubcomposeAsyncImage(
        model = logoUrl,
        contentDescription = title,
        contentScale = ContentScale.Fit,
        alignment = Alignment.BottomStart,
        modifier = modifier.width(width).height(height),
        loading = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                ArtworkFallbackTitle(title, fontSize)
            }
        },
        error = {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomStart) {
                ArtworkFallbackTitle(title, fontSize)
            }
        },
        success = { SubcomposeAsyncImageContent() }
    )
}

@Composable
private fun ArtworkFallbackTitle(title: String, fontSize: Int, modifier: Modifier = Modifier) {
    Text(
        text = title,
        fontSize = fontSize.sp,
        fontWeight = FontWeight.Black,
        color = TvColors.TextPrimary,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

// ---------------------------------------------------------------------------
// TV 弹窗：Compose Dialog 独立窗口天然锁定焦点，返回键关闭并恢复原焦点
// ---------------------------------------------------------------------------

@Composable
fun TvDialogShell(
    onDismiss: () -> Unit,
    width: Dp = 680.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x99000000))
                .padding(40.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.width(width),
                shape = TvFocus.Shape,
                colors = androidx.tv.material3.SurfaceDefaults.colors(
                    containerColor = TvColors.Surface,
                    contentColor = TvColors.TextPrimary
                ),
                border = TvFocus.cardFocusBorder(),
                glow = TvFocus.focusedGlow()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    content = content
                )
            }
        }
    }
}

/** 唤起 TV 系统输入法；TV 必须有 Leanback IME 或第三方输入法 */
private fun showTvIme(context: Context, view: android.view.View) {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
    runCatching { imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT) }
}

private fun hideTvIme(context: Context, view: android.view.View) {
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager ?: return
    runCatching { imm.hideSoftInputFromWindow(view.windowToken, 0) }
}

/**
 * 单输入框弹窗：聚焦输入框后按 OK 唤起系统输入法；无屏内键盘。
 * 输入框与「保存 / 取消」按钮之间可用遥控器上下键切换，焦点全程可见。
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvInputDialog(
    title: String,
    description: String = "",
    initialValue: String = "",
    hint: String = "",
    confirmLabel: String = "保存",
    cancelLabel: String = "取消",
    password: Boolean = false,
    statusText: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var value by remember { mutableStateOf(initialValue) }
    var focused by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    val inputFocus = remember { FocusRequester() }
    val confirmFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    val context = LocalContext.current
    val view = LocalView.current

    TvDialogShell(onDismiss = {
        hideTvIme(context, view)
        onDismiss()
    }) {
        Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = TvColors.TextPrimary)
        if (description.isNotBlank()) {
            Text(description, fontSize = 15.sp, color = TvColors.TextSecondary)
        }
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            singleLine = true,
            // 默认只读，避免搜狗等 TV 输入法在获焦时自动弹出并抢占方向键。
            // 按 OK 后才进入编辑态并显式唤起输入法。
            readOnly = !editing,
            textStyle = TextStyle(
                fontSize = 18.sp,
                color = TvColors.TextPrimary
            ),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .focusRequester(inputFocus)
                .onFocusChanged { state ->
                    focused = state.isFocused
                    if (!state.isFocused) editing = false
                    // 不在获焦瞬间弹输入法：TV 输入法（如搜狗 TV IME）会抢占方向键/返回键，
                    // 导致遥控器无法在输入框与按钮间移动焦点。改为按 OK 才唤起。
                }
                // 用 onPreviewKeyEvent 在 BasicTextField/IME 之前截获方向键与 OK，
                // 否则输入框内部会先消费按键，导致遥控器无法移到按钮行。
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.Enter, Key.DirectionCenter -> {
                            if (!editing) {
                                editing = true
                                view.postDelayed({ if (editing) showTvIme(context, view) }, 80)
                            } else {
                                showTvIme(context, view)
                            }
                            true
                        }
                        Key.DirectionDown -> {
                            editing = false
                            hideTvIme(context, view)
                            confirmFocus.requestFocus()
                            true
                        }
                        else -> false
                    }
                }
                .background(if (focused) TvColors.Surface2 else TvColors.Bg, TvFocus.SmallShape)
                .border(
                    if (focused) TvFocus.FocusBorderWidth else TvFocus.IdleBorderWidth,
                    if (focused) TvColors.Focus else TvColors.Divider,
                    TvFocus.SmallShape
                )
                .padding(horizontal = 18.dp, vertical = 15.dp),
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth()) {
                    if (value.isEmpty()) {
                        Text(
                            hint,
                            fontSize = 17.sp,
                            color = TvColors.TextMuted,
                            modifier = Modifier.align(Alignment.CenterStart)
                        )
                    }
                    inner()
                }
            }
        )
        if (statusText.isNotBlank()) {
        Text(statusText, fontSize = 14.sp, color = TvColors.TextSecondary)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TvButton(
                text = confirmLabel,
                onClick = {
                    hideTvIme(context, view)
                    onConfirm(value)
                },
                modifier = Modifier.focusRequester(confirmFocus),
                primary = true
            )
            TvButton(
                text = cancelLabel,
                onClick = {
                    hideTvIme(context, view)
                    onDismiss()
                },
                modifier = Modifier.focusRequester(cancelFocus)
            )
            Text(
                text = "OK 输入 · 返回键收起输入法 · ↓ 移到按钮",
                fontSize = 12.sp,
                color = TvColors.TextMuted,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }
        LaunchedEffect(Unit) {
            runCatching { inputFocus.requestFocus() }
        }
    }
}

/** 单选项弹窗：上下键在选项间移动，OK 确认 */
@Composable
fun TvChoiceDialog(
    title: String,
    options: List<Pair<String, String>>,
    selectedValue: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val listFocus = remember { FocusRequester() }
    TvDialogShell(onDismiss = onDismiss, width = 600.dp) {
        Text(title, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = TvColors.TextPrimary)
        LazyColumn(
            modifier = Modifier
                .focusRestorer { listFocus }
                .heightIn(max = 360.dp),
            // 给首尾项放大后的描边与光晕留出空间，否则选中最上 / 最下一项时会被列表视口裁掉。
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(options) { index, (label, value) ->
                val chosen = value == selectedValue
                TvButton(
                    text = if (chosen) "✓  $label" else label,
                    onClick = { onSelect(value) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (index == 0) Modifier.focusRequester(listFocus) else Modifier),
                    primary = chosen
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvButton(text = "返回", onClick = onDismiss)
            Text(
                "↑ ↓ 选择 · OK 确认",
                fontSize = 12.sp,
                color = TvColors.TextMuted,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
        }
        LaunchedEffect(Unit) { runCatching { listFocus.requestFocus() } }
    }
}

@Composable
fun TvMessageDialog(
    title: String,
    message: String,
    confirmLabel: String = "确定",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit = onConfirm
) {
    val confirmFocus = remember { FocusRequester() }
    TvDialogShell(onDismiss = onDismiss, width = 580.dp) {
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = TvColors.TextPrimary)
        Text(message, fontSize = 16.sp, color = TvColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvButton(
                text = confirmLabel,
                onClick = onConfirm,
                modifier = Modifier.focusRequester(confirmFocus),
                primary = true
            )
        }
        LaunchedEffect(Unit) { runCatching { confirmFocus.requestFocus() } }
    }
}

// ---------------------------------------------------------------------------
// 状态视图
// ---------------------------------------------------------------------------

@Composable
fun TvLoading(text: String = "正在加载…") {
    val transition = rememberInfiniteTransition(label = "loading")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "loadingRotation"
    )
    Box(
        Modifier
            .fillMaxSize()
            .background(TvColors.Bg),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Canvas(modifier = Modifier.size(52.dp)) {
                val strokeWidth = 4.5.dp.toPx()
                val inset = strokeWidth / 2f
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val arcTopLeft = Offset(inset, inset)
                drawArc(
                    color = TvColors.Divider.copy(alpha = 0.55f),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth)
                )
                rotate(rotation) {
                    drawArc(
                        color = TvColors.Accent,
                        startAngle = -90f,
                        sweepAngle = 250f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }
            }
            Text(text, fontSize = 20.sp, color = TvColors.TextSecondary)
        }
    }
}

@Composable
fun TvStateBox(
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    actionFocus: FocusRequester? = null,
    actionUpFocus: FocusRequester? = null
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TvColors.Bg)
            .padding(horizontal = TvSafe.Horizontal),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = TvColors.TextPrimary)
            Text(
                description,
                fontSize = 16.sp,
                color = TvColors.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(680.dp)
            )
            if (actionLabel != null) {
                Spacer(Modifier.height(8.dp))
                TvButton(
                    text = actionLabel,
                    onClick = onAction,
                    primary = true,
                    modifier = (if (actionFocus != null) Modifier.focusRequester(actionFocus) else Modifier)
                        .navUpOnPreview(actionUpFocus)
                )
                LaunchedEffect(actionFocus) {
                    actionFocus?.let { runCatching { it.requestFocus() } }
                }
            }
        }
    }
}

/** 焦点提示条：常驻于页面底部或弹窗中，帮助用户理解遥控器操作 */
@Composable
fun TvFocusLegend(vararg items: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = TvSafe.Horizontal, vertical = 8.dp)
    ) {
        items.forEach {
            Text("● $it", fontSize = 12.sp, color = TvColors.TextMuted)
        }
    }
}

/** 通用图标占位（避免引入 material-icons 扩展包） */
@Composable
fun TvDot(color: Color = TvColors.Accent) {
    Box(
        Modifier
            .size(8.dp)
            .clip(CircleShape)
            .background(color)
    )
}
