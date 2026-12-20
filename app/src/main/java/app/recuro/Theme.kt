package app.recuro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

enum class ThemeMode(val code: String, val label: String) {
    DARK("dark", "Тёмная"),
    LIGHT("light", "Светлая"),
    SYSTEM("system", "Как в системе");

    companion object {
        fun fromCode(code: String?): ThemeMode =
            entries.firstOrNull { it.code == code } ?: DARK
    }
}

data class RecuroPalette(
    val isDark: Boolean,
    val canvas: Color,
    val surfaceLow: Color,
    val surfaceContainer: Color,
    val surfaceHigh: Color,
    val hairline: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val accent: Color,
    val accentMuted: Color,
    val positive: Color,
    val danger: Color
)

object RecuroTokens {
    val Dark = RecuroPalette(
        isDark = true,
        canvas = Color(0xFF111318),
        surfaceLow = Color(0xFF161920),
        surfaceContainer = Color(0xFF1C2029),
        surfaceHigh = Color(0xFF232834),
        hairline = Color(0xFF2E3442),
        inkPrimary = Color(0xFFF1F3F7),
        inkSecondary = Color(0xFF9AA3B2),
        accent = Color(0xFFD6DCE8),
        accentMuted = Color(0xFF2A303D),
        positive = Color(0xFF8EC5B6),
        danger = Color(0xFFE08A8A)
    )

    val Light = RecuroPalette(
        isDark = false,
        canvas = Color(0xFFF3F5F8),
        surfaceLow = Color(0xFFECEFF4),
        surfaceContainer = Color(0xFFFFFFFF),
        surfaceHigh = Color(0xFFE3E7EE),
        hairline = Color(0xFFD3D9E3),
        inkPrimary = Color(0xFF12151C),
        inkSecondary = Color(0xFF5D6675),
        accent = Color(0xFF1D2330),
        accentMuted = Color(0xFFE6EAF0),
        positive = Color(0xFF1F7A63),
        danger = Color(0xFFB83B3B)
    )

    // Обратная совместимость с существующими обращениями
    val Canvas get() = Dark.canvas
    val SurfaceLow get() = Dark.surfaceLow
    val SurfaceContainer get() = Dark.surfaceContainer
    val SurfaceHigh get() = Dark.surfaceHigh
    val Hairline get() = Dark.hairline
    val InkPrimary get() = Dark.inkPrimary
    val InkSecondary get() = Dark.inkSecondary
    val Positive get() = Dark.positive
    val Danger get() = Dark.danger
}

val RecuroShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

val RecuroTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp
    )
)

@Composable
fun rememberRecuroPalette(mode: ThemeMode): RecuroPalette {
    val systemDark = isSystemInDarkTheme()
    return when (mode) {
        ThemeMode.DARK -> RecuroTokens.Dark
        ThemeMode.LIGHT -> RecuroTokens.Light
        ThemeMode.SYSTEM -> if (systemDark) RecuroTokens.Dark else RecuroTokens.Light
    }
}

@Composable
fun RecuroTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val palette = rememberRecuroPalette(mode)
    val scheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.canvas,
            primaryContainer = palette.accentMuted,
            onPrimaryContainer = palette.inkPrimary,
            secondary = palette.positive,
            background = palette.canvas,
            onBackground = palette.inkPrimary,
            surface = palette.canvas,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.surfaceContainer,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.surfaceContainer,
            primaryContainer = palette.accentMuted,
            onPrimaryContainer = palette.inkPrimary,
            secondary = palette.positive,
            background = palette.canvas,
            onBackground = palette.inkPrimary,
            surface = palette.canvas,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.surfaceContainer,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline,
            error = palette.danger
        )
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = RecuroTypography,
        shapes = RecuroShapes,
        content = content
    )
}

/** Скроллбар для вертикального ScrollState, видимый только во время прокрутки. */
@Composable
fun Modifier.autoHideVerticalScrollbar(
    state: ScrollState,
    thumbColor: Color,
    width: Dp = 3.dp,
    endPadding: Dp = 3.dp
): Modifier {
    val alpha by animateFloatAsState(
        targetValue = if (state.isScrollInProgress) 0.72f else 0f,
        animationSpec = tween(durationMillis = if (state.isScrollInProgress) 120 else 550),
        label = "scroll_alpha"
    )
    return drawWithContent {
        drawContent()
        val maxScroll = state.maxValue
        if (maxScroll > 0 && alpha > 0.01f) {
            val viewH = size.height
            val totalH = viewH + maxScroll
            val thumbH = (viewH / totalH * viewH).coerceIn(36.dp.toPx(), viewH * 0.65f)
            val trackH = (viewH - thumbH).coerceAtLeast(0f)
            val y = (state.value.toFloat() / maxScroll.toFloat()) * trackH
            val w = width.toPx()
            drawRoundRect(
                color = thumbColor.copy(alpha = alpha),
                topLeft = Offset(size.width - w - endPadding.toPx(), y),
                size = Size(w, thumbH),
                cornerRadius = CornerRadius(w / 2f, w / 2f)
            )
        }
    }
}

/** Скроллбар для LazyListState, видимый только во время прокрутки. */
@Composable
fun Modifier.autoHideLazyScrollbar(
    state: LazyListState,
    thumbColor: Color,
    width: Dp = 3.dp,
    endPadding: Dp = 3.dp
): Modifier {
    val alpha by animateFloatAsState(
        targetValue = if (state.isScrollInProgress) 0.72f else 0f,
        animationSpec = tween(durationMillis = if (state.isScrollInProgress) 120 else 550),
        label = "lazy_scroll_alpha"
    )
    return drawWithContent {
        drawContent()
        val info = state.layoutInfo
        val totalItems = info.totalItemsCount
        val visibleItems = info.visibleItemsInfo.size
        if (totalItems > visibleItems && alpha > 0.01f) {
            val viewH = size.height
            val avgItemH = info.visibleItemsInfo.map { it.size }.average().takeIf { !it.isNaN() && it > 0.0 } ?: 1.0
            val estTotalH = (totalItems * avgItemH).toFloat().coerceAtLeast(viewH + 1f)
            val thumbH = (viewH / estTotalH * viewH).coerceIn(36.dp.toPx(), viewH * 0.65f)
            val firstIdx = state.firstVisibleItemIndex
            val fracInside = (state.firstVisibleItemScrollOffset / avgItemH).toFloat().coerceIn(0f, 1f)
            val maxItemsScroll = (totalItems - visibleItems).coerceAtLeast(1).toFloat()
            val progress = ((firstIdx + fracInside) / maxItemsScroll).coerceIn(0f, 1f)
            val trackH = (viewH - thumbH).coerceAtLeast(0f)
            val y = progress * trackH
            val w = width.toPx()
            drawRoundRect(
                color = thumbColor.copy(alpha = alpha),
                topLeft = Offset(size.width - w - endPadding.toPx(), y),
                size = Size(w, thumbH),
                cornerRadius = CornerRadius(w / 2f, w / 2f)
            )
        }
    }
}
