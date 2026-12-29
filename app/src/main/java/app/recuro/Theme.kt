package app.recuro

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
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
    val onAccent: Color,
    val modal: Color,
    val warning: Color,
    val warningOnAccent: Color,
    val positive: Color,
    val danger: Color,
    val glassHighlight: Color,
    val glowPrimary: Color,
    val glowSecondary: Color
)

/** One visual vocabulary: lavender brand, neutral glass surfaces and semantic status colors. */
object RecuroDesign {
    val Brand = Color(0xFF7057C2)
    val Small = RoundedCornerShape(12.dp)
    val Control = RoundedCornerShape(16.dp)
    val Card = RoundedCornerShape(20.dp)
    val Panel = RoundedCornerShape(24.dp)
    val ScreenPadding = 16.dp
    val Gap = 12.dp
    val Touch = 48.dp
    const val MotionMillis = 180
    const val PressMillis = 120
}

fun <T> recuroMotion(duration: Int = RecuroDesign.MotionMillis): TweenSpec<T> =
    tween(durationMillis = duration, easing = FastOutSlowInEasing)

object RecuroTokens {
    val Dark = RecuroPalette(
        isDark = true,
        canvas = Color(0xFF101019),
        surfaceLow = Color(0xC7191825),
        surfaceContainer = Color(0xE0201E2D),
        surfaceHigh = Color(0xE92B273D),
        hairline = Color(0x556E628D),
        inkPrimary = Color(0xFFF7F4FE),
        inkSecondary = Color(0xFFBDB5D0),
        accent = Color(0xFFC9B9FF),
        accentMuted = Color(0x334D387D),
        onAccent = Color(0xFF241642),
        modal = Color(0xFF282438),
        warning = Color(0xFFFFB465),
        warningOnAccent = Color(0xFF813A00),
        positive = Color(0xFF97D9C2),
        danger = Color(0xFFFF9DA7),
        glassHighlight = Color(0x26E8DCFF),
        glowPrimary = Color(0x387057C2),
        glowSecondary = Color(0x244D387D)
    )
    val Light = RecuroPalette(
        isDark = false,
        canvas = Color(0xFFF5F2FC),
        surfaceLow = Color(0xD9FFFFFF),
        surfaceContainer = Color(0xEDFFFFFF),
        surfaceHigh = Color(0xFFF0EBFA),
        hairline = Color(0x667B6A9E),
        inkPrimary = Color(0xFF241D32),
        inkSecondary = Color(0xFF62576F),
        accent = RecuroDesign.Brand,
        accentMuted = Color(0xFFF0E9FC),
        onAccent = Color(0xFFFFFFFF),
        modal = Color(0xFFFEFCFF),
        warning = Color(0xFF9B4100),
        warningOnAccent = Color(0xFFFFE0AB),
        positive = Color(0xFF216D55),
        danger = Color(0xFFB52F46),
        glassHighlight = Color(0xCCFFFFFF),
        glowPrimary = Color(0x2F8F75E4),
        glowSecondary = Color(0x1C8F75E4)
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
    extraSmall = RecuroDesign.Small,
    small = RecuroDesign.Small,
    medium = RecuroDesign.Control,
    large = RecuroDesign.Card,
    extraLarge = RecuroDesign.Panel
)

@Composable
fun RecuroTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val palette = rememberRecuroPalette(mode)
    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentMuted,
            onPrimaryContainer = palette.accent,
            secondaryContainer = palette.accentMuted,
            onSecondaryContainer = palette.accent,
            tertiary = palette.accent,
            onTertiary = palette.onAccent,
            surfaceTint = Color.Transparent,
            secondary = palette.inkSecondary,
            background = palette.canvas,
            onBackground = palette.inkPrimary,
            surface = palette.modal,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.surfaceHigh,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.inkSecondary,
            outlineVariant = palette.hairline,
            error = palette.danger,
            onError = palette.canvas
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = palette.onAccent,
            primaryContainer = palette.accentMuted,
            onPrimaryContainer = palette.accent,
            secondaryContainer = palette.accentMuted,
            onSecondaryContainer = palette.accent,
            tertiary = palette.accent,
            onTertiary = palette.onAccent,
            surfaceTint = Color.Transparent,
            secondary = palette.inkSecondary,
            background = palette.canvas,
            onBackground = palette.inkPrimary,
            surface = palette.modal,
            onSurface = palette.inkPrimary,
            surfaceVariant = palette.surfaceHigh,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.inkSecondary,
            outlineVariant = palette.hairline,
            error = palette.danger,
            onError = palette.canvas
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
        animationSpec = recuroMotion(if (state.isScrollInProgress) RecuroDesign.PressMillis else 360),
        label = "scroll_alpha"
    )
    return drawWithContent {
        drawContent()
        val viewport = size.height
        val total = state.maxValue + viewport
        if (state.maxValue > 0 && viewport > 0f && alpha > 0.01f) {
            val w = width.toPx()
            val thumbH = (viewport * (viewport / total)).coerceIn(36.dp.toPx().coerceAtMost(viewport), viewport)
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
        animationSpec = recuroMotion(if (state.isScrollInProgress) RecuroDesign.PressMillis else 360),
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
            val thumbH = (viewport * (visible.toFloat() / totalItems)).coerceIn(36.dp.toPx().coerceAtMost(viewport), viewport)
            val maxIdx = (totalItems - visible).coerceAtLeast(1)
            val y = (state.firstVisibleItemIndex.toFloat() / maxIdx).coerceIn(0f, 1f) * (viewport - thumbH)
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
fun recuroFieldColors(palette: RecuroPalette) = OutlinedTextFieldDefaults.colors(
    focusedTextColor = palette.inkPrimary,
    unfocusedTextColor = palette.inkPrimary,
    focusedContainerColor = palette.surfaceContainer,
    unfocusedContainerColor = palette.surfaceContainer,
    focusedBorderColor = palette.accent,
    unfocusedBorderColor = palette.hairline,
    focusedLabelColor = palette.accent,
    unfocusedLabelColor = palette.inkSecondary,
    cursorColor = palette.accent
)

/** Rounded ripple is owned by Surface; all actionable cards use the same press motion. */
@Composable
fun RecuroClickableCard(
    palette: RecuroPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = palette.surfaceContainer,
    content: @Composable () -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.985f else 1f,
        animationSpec = recuroMotion(RecuroDesign.PressMillis), label = "card_press")
    Surface(onClick = onClick, interactionSource = interaction,
        modifier = modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        shape = RecuroDesign.Card, color = color,
        border = BorderStroke(1.dp, glassBorderBrush(palette)), content = content)
}

/** The entire rounded row is one accessible switch and has one click target. */
@Composable
fun RecuroToggleCard(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    palette: RecuroPalette,
    modifier: Modifier = Modifier
) {
    Surface(shape = RecuroDesign.Card, color = palette.surfaceContainer,
        border = BorderStroke(1.dp, glassBorderBrush(palette))) {
        Row(modifier = modifier.fillMaxWidth().clip(RecuroDesign.Card).toggleable(checked, role = Role.Switch,
            onValueChange = onCheckedChange).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = palette.inkPrimary)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = palette.inkSecondary)
            }
            Switch(checked = checked, onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedThumbColor = palette.onAccent,
                    checkedTrackColor = palette.accent, uncheckedThumbColor = palette.inkSecondary,
                    uncheckedTrackColor = palette.surfaceHigh, uncheckedBorderColor = palette.hairline))
        }
    }
}
