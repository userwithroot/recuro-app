package app.recuro

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Единый монолитный дизайн-код под Android 17: глубокий графит, холодный стальной акцент, без "студенческого" неона.
object RecuroTokens {
    val Canvas = Color(0xFF111318)
    val SurfaceLow = Color(0xFF161920)
    val SurfaceContainer = Color(0xFF1C2029)
    val SurfaceHigh = Color(0xFF232834)
    val Hairline = Color(0xFF2E3442)
    val InkPrimary = Color(0xFFF1F3F7)
    val InkSecondary = Color(0xFF9AA3B2)
    val Accent = Color(0xFFD6DCE8)
    val AccentMuted = Color(0xFF2A303D)
    val Positive = Color(0xFF8EC5B6)
    val Danger = Color(0xFFE08A8A)
}

val RecuroDarkScheme = darkColorScheme(
    primary = RecuroTokens.Accent,
    onPrimary = Color(0xFF12151B),
    primaryContainer = RecuroTokens.AccentMuted,
    onPrimaryContainer = RecuroTokens.InkPrimary,
    secondary = RecuroTokens.Positive,
    onSecondary = Color(0xFF0B2922),
    secondaryContainer = Color(0xFF183831),
    onSecondaryContainer = Color(0xFFC8ECE2),
    background = RecuroTokens.Canvas,
    onBackground = RecuroTokens.InkPrimary,
    surface = RecuroTokens.Canvas,
    onSurface = RecuroTokens.InkPrimary,
    surfaceVariant = RecuroTokens.SurfaceContainer,
    onSurfaceVariant = RecuroTokens.InkSecondary,
    surfaceContainerLowest = RecuroTokens.Canvas,
    surfaceContainerLow = RecuroTokens.SurfaceLow,
    surfaceContainer = RecuroTokens.SurfaceContainer,
    surfaceContainerHigh = RecuroTokens.SurfaceHigh,
    surfaceContainerHighest = Color(0xFF2B313F),
    outline = RecuroTokens.Hairline,
    outlineVariant = Color(0xFF232833),
    error = RecuroTokens.Danger,
    onError = Color(0xFF2D0E0E)
)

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
fun RecuroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RecuroDarkScheme,
        typography = RecuroTypography,
        shapes = RecuroShapes,
        content = content
    )
}
