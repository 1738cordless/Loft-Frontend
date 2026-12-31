package dev.cordless.loft.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import dev.cordless.loft.ui.theme.Size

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
 * The one tile everything on a shelf or grid is made of: a piece with its picture pressed into it. With a
 * [face] the well is glazed in that colour and its content turns white.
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
    /** False for a plain card: the content lies on the piece itself. */
    well: Boolean = true,
    frame: Dp = Size.frame,
    content: @Composable BoxScope.() -> Unit,
) {
    val reduced = Loft.reduceMotion
    val showFocus = focused && LocalPadInUse.current
    val scale by animateFloatAsState(
        if (showFocus && !reduced) focusScale else 1f, Motion.focus(reduced), label = "tile scale",
    )
    val press = pressScale(focused)
    Box(
        modifier
            .zIndex(if (focused) 1f else 0f)
            .focusTarget(focused, radius, focusScale, hue)
            .graphicsLayer {
                val s = scale * press()
                scaleX = s
                scaleY = s
            }
            .then(if (solid) Modifier.piece(radius) else Modifier)
            .onTap(onLongPress, onTap),
    ) {
        if (!solid) content() else if (!well) Box(Modifier.fillMaxSize().padding(frame), content = content) else Well(radius, frame, face, content)
    }
}

/** What a piece holds: pressed into it, with an even frame of porcelain all around. */
@Composable
fun Well(radius: Dp, frame: Dp, face: Color? = null, content: @Composable BoxScope.() -> Unit) {
    val inner = innerRadius(radius, frame)
    val colors = Loft.colors
    Box(Modifier.fillMaxSize().padding(frame).clip(RoundedCornerShape(inner)).then(if (face != null) Modifier.glazed(face, colors) else Modifier).wellEdge(inner)) {
        if (face == null) content() else OnFace { content() }
    }
}
