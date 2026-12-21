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
import androidx.compose.ui.graphics.Brush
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
    val danger: Color,
    val glassHighlight: Color,
    val glowPrimary: Color,
    val glowSecondary: Color
)

object RecuroTokens {
    val Dark = RecuroPalette(
        isDark = true,
        canvas = Color(0xFF0C1018),
        surfaceLow = Color(0xA6141A26),
        surfaceContainer = Color(0xB81B2333),
        surfaceHigh = Color(0xD4253045),
        hairline = Color(0x47DCE6FA),
        inkPrimary = Color(0xFFF3F6FC),
        inkSecondary = Color(0xFFA7B3C7),
        accent = Color(0xFFDCE7FF),
        accentMuted = Color(0x4D4D6899),
        positive = Color(0xFF8ED1BE),
        danger = Color(0xFFEC9292),
        glassHighlight = Color(0x24FFFFFF),
        glowPrimary = Color(0x385978B8),
        glowSecondary = Color(0x243A9D8F)
    )

    val Light = RecuroPalette(
        isDark = false,
        canvas = Color(0xFFEEF2F8),
        surfaceLow = Color(0xB8FFFFFF),
        surfaceContainer = Color(0xCCF8FAFF),
        surfaceHigh = Color(0xE6FFFFFF),
        hairline = Color(0x66FFFFFF),
        inkPrimary = Color(0xFF121824),
        inkSecondary = Color(0xFF5D6A7E),
        accent = Color(0xFF283754),
        accentMuted = Color(0x336C85B5),
        positive = Color(0xFF2B7A67),
        danger = Color(0xFFC44B4B),
        glassHighlight = Color(0x8CFFFFFF),
        glowPrimary = Color(0x337A9AD6),
        glowSecondary = Color(0x2482C4B8)
    )
}

@Composable
fun rememberRecuroPalette(mode: ThemeMode): RecuroPalette {
    val systemDark = isSystemInDarkTheme()
    return when (mode) {
        ThemeMode.DARK -> RecuroTokens.Dark
        ThemeMode.LIGHT -> RecuroTokens.Light
        ThemeMode.SYSTEM -> if (systemDark) RecuroTokens.Dark else RecuroTokens.Light
    }
}

fun glassBorderBrush(palette: RecuroPalette): Brush = Brush.linearGradient(
    colors = listOf(
        palette.glassHighlight,
        palette.hairline,
        palette.glassHighlight.copy(alpha = palette.glassHighlight.alpha * 0.35f)
    ),
    start = Offset(0f, 0f),
    end = Offset(900f, 450f)
)

fun glassBackgroundBrush(palette: RecuroPalette): Brush = Brush.verticalGradient(
    colors = listOf(
        palette.surfaceHigh.copy(alpha = (palette.surfaceHigh.alpha * 0.92f).coerceIn(0f, 1f)),
        palette.surfaceContainer
    )
)

private val RecuroTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.2).sp),
    titleLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.6.sp)
)

private val RecuroShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun RecuroTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val palette = rememberRecuroPalette(mode)
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.canvas,
            secondary = palette.inkSecondary,
            background = palette.canvas,
            onBackground = palette.inkPrimary,
            surface = palette.surfaceContainer,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.surfaceHigh,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            secondary = palette.inkSecondary,
            background = palette.canvas,
            onBackground = palette.inkPrimary,
            surface = palette.surfaceContainer,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.surfaceHigh,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.hairline,
            error = palette.danger
        )
    }
    MaterialTheme(colorScheme = colorScheme, typography = RecuroTypography, shapes = RecuroShapes, content = content)
}

@Composable
fun Modifier.glassScrollbar(
    state: ScrollState,
    palette: RecuroPalette,
    width: Dp = 3.dp
): Modifier {
    val alpha by animateFloatAsState(
        targetValue = if (state.isScrollInProgress) 0.55f else 0f,
        animationSpec = tween(durationMillis = if (state.isScrollInProgress) 120 else 500),
        label = "scroll_alpha"
    )
    return drawWithContent {
        drawContent()
        val viewport = size.height
        val total = state.maxValue + viewport
        if (state.maxValue > 0 && viewport > 0f && alpha > 0.01f) {
            val w = width.toPx()
            val thumbH = (viewport * (viewport / total)).coerceIn(36.dp.toPx(), viewport)
            val y = (state.value.toFloat() / state.maxValue) * (viewport - thumbH)
            drawRoundRect(
                color = palette.inkSecondary.copy(alpha = alpha),
                topLeft = Offset(size.width - w - 2.dp.toPx(), y),
                size = Size(w, thumbH),
                cornerRadius = CornerRadius(w / 2f, w / 2f)
            )
        }
    }
}

@Composable
fun Modifier.glassScrollbar(
    state: LazyListState,
    palette: RecuroPalette,
    width: Dp = 3.dp
): Modifier {
    val alpha by animateFloatAsState(
        targetValue = if (state.isScrollInProgress) 0.55f else 0f,
        animationSpec = tween(durationMillis = if (state.isScrollInProgress) 120 else 500),
        label = "lazy_scroll_alpha"
    )
    return drawWithContent {
        drawContent()
        val info = state.layoutInfo
        val totalItems = info.totalItemsCount
        val visible = info.visibleItemsInfo.size
        if (totalItems > visible && visible > 0 && alpha > 0.01f) {
            val w = width.toPx()
            val viewport = size.height
            val thumbH = (viewport * (visible.toFloat() / totalItems)).coerceIn(36.dp.toPx(), viewport)
            val maxIdx = (totalItems - visible).coerceAtLeast(1)
            val y = (state.firstVisibleItemIndex.toFloat() / maxIdx) * (viewport - thumbH)
            drawRoundRect(
                color = palette.inkSecondary.copy(alpha = alpha),
                topLeft = Offset(size.width - w - 2.dp.toPx(), y),
                size = Size(w, thumbH),
                cornerRadius = CornerRadius(w / 2f, w / 2f)
            )
        }
    }
}
