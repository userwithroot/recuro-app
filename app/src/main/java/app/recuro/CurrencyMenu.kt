package app.recuro

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties


/**
 * Material3 1.2.1's DropdownMenu cannot customize its outer Surface shape/border.
 * Applying a rounded background/border to its inner Column leaves the outer corners
 * visible. Use one rounded Surface and keep its popup alive for the exit animation.
 */
@Composable
internal fun CurrencyMenu(
    expanded: Boolean,
    selected: String,
    palette: RecuroPalette,
    onDismissRequest: () -> Unit,
    onSelect: (String) -> Unit
) {
    RecuroMenu(expanded, palette, onDismissRequest) {
        CURRENCIES.forEach { c ->
            RecuroMenuItem("${c.symbol}  ${c.code} · ${c.name}", c.code == selected,
                expanded, palette) { onSelect(c.code) }
        }
    }
}

@Composable
internal fun RecuroMenu(
    expanded: Boolean,
    palette: RecuroPalette,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = expanded
    @Suppress("DEPRECATION")
    val transition = updateTransition(visibility, label = "currency_menu")
    val menuAlpha by transition.animateFloat(
        transitionSpec = { recuroMotion() },
        label = "currency_menu_alpha"
    ) { if (it) 1f else 0f }
    val menuScale by transition.animateFloat(
        transitionSpec = { recuroMotion() },
        label = "currency_menu_scale"
    ) { if (it) 1f else 0.94f }

    if (visibility.currentState || visibility.targetState || !visibility.isIdle) {
        var origin by remember { mutableStateOf(TransformOrigin.Center) }
        val margin = with(LocalDensity.current) { 12.dp.roundToPx() }
        val positionProvider = remember(margin) {
            CurrencyMenuPositionProvider(margin) { origin = it }
        }
        val maxHeight = (LocalConfiguration.current.screenHeightDp.dp - 24.dp).coerceAtLeast(48.dp)
        Popup(
            popupPositionProvider = positionProvider,
            onDismissRequest = onDismissRequest,
            properties = PopupProperties(focusable = true)
        ) {
            Surface(
                modifier = Modifier.graphicsLayer {
                    alpha = menuAlpha
                    scaleX = menuScale
                    scaleY = menuScale
                    transformOrigin = origin
                }.heightIn(max = maxHeight),
                shape = RecuroDesign.Control,
                color = palette.modal,
                border = BorderStroke(1.dp, glassBorderBrush(palette))
            ) {
                Column(
                    Modifier.width(IntrinsicSize.Max)
                        .padding(vertical = 8.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
internal fun RecuroMenuItem(label: String, selected: Boolean, enabled: Boolean, palette: RecuroPalette, onClick: () -> Unit) {
    DropdownMenuItem(
        modifier = Modifier.padding(horizontal = 6.dp).clip(RecuroDesign.Small)
            .background(if (selected) palette.accentMuted else androidx.compose.ui.graphics.Color.Transparent),
        text = { Text(label, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            color = if (selected) palette.accent else palette.inkPrimary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        enabled = enabled,
        onClick = onClick
    )
}

/** Prefer an anchored position below/above the currency button, then fit within the window. */
internal class CurrencyMenuPositionProvider(
    private val margin: Int,
    private val onTransformOrigin: (TransformOrigin) -> Unit = {}
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val width = popupContentSize.width
        val height = popupContentSize.height
        val maxX = (windowSize.width - width).coerceAtLeast(0)
        val maxY = (windowSize.height - height).coerceAtLeast(0)
        val minX = margin.coerceAtMost(maxX / 2)
        val minY = margin.coerceAtMost(maxY / 2)
        val endX = maxX - minX
        val endY = maxY - minY
        val leftAligned = anchorBounds.left
        val rightAligned = anchorBounds.right - width
        val xCandidates = if (layoutDirection == LayoutDirection.Ltr)
            listOf(leftAligned, rightAligned) else listOf(rightAligned, leftAligned)
        val x = xCandidates.firstOrNull { it in minX..endX }
            ?: xCandidates.first().coerceIn(minX, endX)
        val y = listOf(anchorBounds.bottom, anchorBounds.top - height)
            .firstOrNull { it in minY..endY }
            ?: (anchorBounds.center.y - height / 2).coerceIn(minY, endY)
        // Scale away from/toward the button, regardless of which side has room.
        onTransformOrigin(
            TransformOrigin(
                if (width > 0) ((anchorBounds.center.x - x).toFloat() / width).coerceIn(0f, 1f) else 0.5f,
                if (height > 0) ((anchorBounds.center.y - y).toFloat() / height).coerceIn(0f, 1f) else 0.5f
            )
        )
        return IntOffset(x, y)
    }
}
