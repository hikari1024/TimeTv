package com.timetv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ButtonScale
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.CardScale
import androidx.tv.material3.Glow
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/** 全局色彩，对应 res/values/colors.xml，保证 Compose 与系统主题一致 */
object TvColors {
    val Bg = Color(0xFF07090D)
    val Surface = Color(0xFF11151D)
    val Surface2 = Color(0xFF1C222C)
    val TextPrimary = Color(0xFFF5F7FA)
    val TextSecondary = Color(0xFFA8B0C0)
    val TextMuted = Color(0xFF6E778B)
    val Accent = Color(0xFFE50914)
    val AccentSoft = Color(0xFFFF3B46)
    val Gold = Color(0xFFF5C518)
    val Focus = Color(0xFFFFFFFF)
    val FocusGlow = Color(0x66E50914)
    val Divider = Color(0xFF2A2F3D)
    val Success = Color(0xFF4ADE80)
    val Warning = Color(0xFFFBBF24)
}

/**
 * 从首页打开详情 / 搜索 / 播放时首页组合树会保留在底层。底层控件必须从焦点树中移除，
 * 否则遥控器向上移动可能落到不可见的首页导航或海报上，造成当前页看似无法继续滚动。
 */
val LocalTvFocusEnabled = staticCompositionLocalOf { true }

/** TV 安全区：避免电视过扫描裁切，同时给焦点放大留出空间 */
object TvSafe {
    val Horizontal = 52.dp
    val Top = 28.dp
    val Bottom = 44.dp
    val RowGap = 26.dp
    val CardGap = 16.dp
    val NavHeight = 64.dp
}

/**
 * 全应用统一的焦点视觉规范。
 *
 * 所有 TV 组件（卡片、按钮、导航项、输入框、选集、设置项）都从这里取焦点参数，
 * 确保「聚焦 vs 未聚焦」在任何页面都有一致的强区分：
 *  - 设置项 / 按钮 / 非首页卡片：3dp 纯白描边 + 外发光 + 1.08 倍放大
 *  - 首页海报与 Hero：无描边，仅缩放 + 阴影（borderlessCard*）
 */
object TvFocus {
    val FocusBorderWidth: Dp = 3.dp
    val IdleBorderWidth: Dp = 1.dp
    val FocusedScale = 1.08f
    val PressedScale = 1.02f
    val GlowElevation: Dp = 14.dp
    val Shape = RoundedCornerShape(12.dp)
    val PosterShape = RoundedCornerShape(8.dp)
    val HeroShape = RoundedCornerShape(14.dp)
    val SmallShape = RoundedCornerShape(8.dp)

    @ReadOnlyComposable
    @Composable
    fun cardFocusBorder(): Border = Border(
        border = BorderStroke(FocusBorderWidth, TvColors.Focus),
        inset = 2.dp,
        shape = Shape
    )

    @ReadOnlyComposable
    @Composable
    fun cardIdleBorder(): Border = Border(
        border = BorderStroke(IdleBorderWidth, TvColors.Divider.copy(alpha = 0.45f)),
        shape = Shape
    )

    /** 首页海报 / Hero 使用：无白边，仅保留缩放、阴影与焦点光晕 */
    @ReadOnlyComposable
    @Composable
    fun borderlessCardBorder() = CardDefaults.border(
        border = Border(
            border = BorderStroke(0.dp, Color.Transparent),
            inset = 0.dp,
            shape = PosterShape
        ),
        focusedBorder = Border(
            border = BorderStroke(0.dp, Color.Transparent),
            inset = 0.dp,
            shape = PosterShape
        ),
        pressedBorder = Border(
            border = BorderStroke(0.dp, Color.Transparent),
            inset = 0.dp,
            shape = PosterShape
        )
    )

    @ReadOnlyComposable
    @Composable
    fun buttonFocusBorder(): Border = Border(
        border = BorderStroke(FocusBorderWidth, TvColors.Focus),
        inset = 2.dp,
        shape = SmallShape
    )

    @ReadOnlyComposable
    @Composable
    fun buttonIdleBorder(): Border = Border(
        border = BorderStroke(IdleBorderWidth, TvColors.Divider.copy(alpha = 0.7f)),
        shape = SmallShape
    )

    @ReadOnlyComposable
    @Composable
    fun focusedGlow(): Glow = Glow(TvColors.FocusGlow, GlowElevation)

    @ReadOnlyComposable
    @Composable
    fun cardBorder() = CardDefaults.border(
        border = cardIdleBorder(),
        focusedBorder = cardFocusBorder(),
        pressedBorder = cardFocusBorder()
    )

    fun cardScale(): CardScale = CardDefaults.scale(
        scale = 1f,
        focusedScale = FocusedScale,
        pressedScale = PressedScale
    )

    @ReadOnlyComposable
    @Composable
    fun cardGlow() = CardDefaults.glow(
        glow = Glow.None,
        focusedGlow = focusedGlow(),
        pressedGlow = focusedGlow()
    )

    @ReadOnlyComposable
    @Composable
    fun noGlow() = CardDefaults.glow(
        glow = Glow.None,
        focusedGlow = Glow.None,
        pressedGlow = Glow.None
    )

    fun borderlessCardScale(): CardScale = CardDefaults.scale(
        scale = 1f,
        // 首页海报无边框与光晕，聚焦只靠缩放；放大到 1.16 才有明显的主次反馈。
        focusedScale = 1.16f,
        pressedScale = 1.05f
    )

    @ReadOnlyComposable
    @Composable
    fun cardColors() = CardDefaults.colors(
        containerColor = TvColors.Surface,
        contentColor = TvColors.TextPrimary,
        focusedContainerColor = TvColors.Surface2,
        focusedContentColor = TvColors.TextPrimary,
        pressedContainerColor = TvColors.Surface2,
        pressedContentColor = TvColors.TextPrimary
    )

    @ReadOnlyComposable
    @Composable
    fun buttonColors() = ButtonDefaults.colors(
        containerColor = TvColors.Surface2,
        contentColor = TvColors.TextPrimary,
        focusedContainerColor = TvColors.Accent,
        focusedContentColor = Color.White,
        pressedContainerColor = TvColors.AccentSoft,
        pressedContentColor = Color.White,
        disabledContainerColor = TvColors.Surface,
        disabledContentColor = TvColors.TextMuted
    )

    @ReadOnlyComposable
    @Composable
    fun buttonBorder() = ButtonDefaults.border(
        border = buttonIdleBorder(),
        focusedBorder = buttonFocusBorder(),
        pressedBorder = buttonFocusBorder()
    )

    fun buttonScale() = ButtonDefaults.scale(
        scale = 1f,
        focusedScale = 1.06f,
        pressedScale = 1.02f
    )

    @ReadOnlyComposable
    @Composable
    fun buttonGlow() = ButtonDefaults.glow(
        glow = Glow.None,
        focusedGlow = focusedGlow(),
        pressedGlow = focusedGlow()
    )
}

@Composable
fun TimeTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = TvColors.Accent,
            onPrimary = Color.White,
            primaryContainer = TvColors.AccentSoft,
            onPrimaryContainer = Color.White,
            secondary = TvColors.Surface2,
            onSecondary = TvColors.TextPrimary,
            background = TvColors.Bg,
            onBackground = TvColors.TextPrimary,
            surface = TvColors.Surface,
            onSurface = TvColors.TextPrimary,
            surfaceVariant = TvColors.Surface2,
            onSurfaceVariant = TvColors.TextSecondary,
            border = TvColors.Focus,
            borderVariant = TvColors.Divider,
            error = TvColors.AccentSoft,
            onError = Color.White,
            scrim = Color(0xCC0B0D12)
        ),
        content = content
    )
}
