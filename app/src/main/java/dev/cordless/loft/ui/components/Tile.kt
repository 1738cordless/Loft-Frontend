package dev.cordless.loft.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Radius

/** Counts presses of A, so the focused item can dip for a moment. */
val LocalPressCount = compositionLocalOf { 0 }

/** The dip that answers a press: 0.97 for 80 ms, then back. */
@Composable
fun pressScale(focused: Boolean): () -> Float {
    val presses = LocalPressCount.current
    val seen = remember { intArrayOf(presses) }
    val scale = remember { Animatable(1f) }
    val reduced = Loft.reduceMotion
    LaunchedEffect(presses) {
        if (seen[0] == presses) return@LaunchedEffect
        seen[0] = presses
        if (focused && !reduced) {
            scale.animateTo(Motion.PRESS_SCALE, androidx.compose.animation.core.tween(Motion.PRESS))
            scale.animateTo(1f, Motion.focus())
        }
    }
    return { scale.value }
}

/**
 * The one tile shape everything on a shelf or grid is made of. With a [face] it is a coloured pillow
 * and its content turns white; without one it is plain. [hue] is the colour the outline takes.
 */
@Composable
fun LoftTile(
    focused: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    radius: Dp = Radius.md,
    focusScale: Float = Motion.FOCUS_SCALE,
    face: Color? = null,
    hue: Color? = face,
    solid: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val reduced = Loft.reduceMotion
    val colors = Loft.colors
    val showFocus = focused && LocalPadInUse.current
    val scale by animateFloatAsState(
        if (showFocus && !reduced) focusScale else 1f, Motion.focus(reduced), label = "tile scale",
    )
    val press = pressScale(focused)
    val fill by animateColorAsState(face ?: if (colors.isLight) colors.bgRaised else colors.surface, Motion.fast(), label = "tile fill")
    Box(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .focusTarget(focused, radius, focusScale, hue)
            .graphicsLayer {
                val s = scale * press()
                scaleX = s
                scaleY = s
            }
            .then(if (solid) Modifier.lifted(radius).puffy(fill, colors, radius) else Modifier)
            .clip(RoundedCornerShape(radius))
            .onTap(onLongPress, onTap),
    ) {
        if (face == null) content() else OnFace { content() }
    }
}
