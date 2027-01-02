package dev.cordless.loft.ui.screens.themes

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.components.LocalDynamicOutline
import dev.cordless.loft.ui.components.PlatformCard
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.cursorShape
import dev.cordless.loft.ui.components.livelyPair
import dev.cordless.loft.ui.theme.Cut
import dev.cordless.loft.ui.theme.LocalOutlineWeight
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.SystemHues
import dev.cordless.loft.ui.theme.contrastOf
import dev.cordless.loft.ui.theme.oklch

/** Shared by the preview and the travelling cursor. An explicit pair never borrows the tile's hue. */
internal fun ThemeRecipe.outlinePair(colors: LoftColors, dynamic: Boolean, hue: Color? = null): Pair<Color, Color> {
    if (hue == colors.danger) return colors.danger to colors.danger
    if (!customOutline) {
        return if (dynamic && hue != null) livelyPair(hue, colors) else colors.outlineNear to colors.outlineFar
    }
    // Contrast is against the actual theme, not a temporary palette tinted with the chosen hues.
    val behind = listOf(colors.skyNear, colors.skyFar, colors.surface, colors.surfaceFocused, colors.pieceTop) +
        if (colors.lives) listOf(colors.livingNear, colors.livingFar) else emptyList()
    fun ink(angle: Int): Color {
        var light = if (colors.isLight) 0.6f else 0.76f
        repeat(24) {
            val color = oklch(light, 0.19f, angle.mod(360).toFloat())
            if (behind.all { contrastOf(color, it) >= 3.1f }) return color
            light += if (colors.isLight) -0.01f else 0.01f
        }
        return colors.textPrimary
    }
    val first = ink(outlineNear)
    return first to if (cursor.hasTwoColours) ink(outlineFar) else first
}

/** Use a real bundled platform tile and the same stroke, shape and global weight as the player sees. */
@Composable
internal fun OutlinePreview(recipe: ThemeRecipe, side: Dp, id: String = "switch2") {
    val console = consoleOf(id) ?: return
    val colors = Loft.colors
    val dynamic = recipe.usesDynamicOutline(LocalDynamicOutline.current)
    val hue = SystemHues.first()
    val pair = remember(recipe, colors, dynamic) { recipe.outlinePair(colors, dynamic, hue) }
    val weight = 1f + (LocalOutlineWeight.current.coerceIn(0, 2) - 1) * 0.2f
    val width = Cut.cursorOf(recipe) * weight * (side / Size.feature).coerceIn(0.55f, 1f)
    val radius = side * (0.065f * recipe.corners.scale)
    Box(Modifier.size(side).drawBehind {
        val stroke = width.toPx()
        val outside = stroke / 2 - Size.focusBite.toPx().coerceAtMost(stroke / 2)
        val ring = Brush.sweepGradient(listOf(pair.first, pair.second, pair.first), center)
        cursorShape(
            recipe.cursor, Rect(Offset.Zero, size).inflate(outside), radius.toPx() + outside, stroke,
            ring, lerp(pair.first, pair.second, 0.5f), light = if (colors.isLight) 0.5f else 0.75f, isDynamic = dynamic,
        )
    }.clip(RoundedCornerShape(radius))) {
        PlatformCard(console, hue, Modifier.fillMaxSize())
    }
}