package dev.cordless.loft.ui.shell

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.coerceAtLeast
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.theme.Cut
import dev.cordless.loft.ui.theme.Motion

/**
 * Changes theme like a light being switched on at the hinge: a photograph of the old look stays put
 * while the new one spreads over both screens from where they meet. Nothing is ever half changed.
 */
@Composable
fun ThemeReveal(theme: ThemeRecipe, reduced: Boolean, hingeBelow: Boolean, content: @Composable (ThemeRecipe) -> Unit) {
    val now = rememberGraphicsLayer()
    var shown by remember { mutableStateOf(theme) }
    var capturing by remember { mutableStateOf(false) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    val spread = remember { Animatable(1f) }
    // A theme that is being changed simply follows; only going from one theme to another is shown like this.
    val current = if (theme.id == shown.id) theme else shown
    SideEffect {
        if (shown != current) shown = current
        Cut.of(current)
    }
    LaunchedEffect(theme.id) {
        if (theme.id == shown.id) return@LaunchedEffect
        capturing = true
        // Record one steady frame into the layer before taking a photograph of the old theme.
        repeat(2) { withFrameNanos { } }
        spread.snapTo(0f)
        before = runCatching { now.toImageBitmap() }.getOrNull()
        capturing = false
        shown = theme
        if (before != null) {
            // The new look gets a frame to draw itself behind the photograph before any of it shows.
            repeat(2) { withFrameNanos { } }
            spread.animateTo(1f, tween(if (reduced) Motion.BASE else Motion.REVEAL, easing = Motion.Standard))
            before = null
        }
    }
    Box(
        Modifier.fillMaxSize().drawWithContent {
            val old = before
            if (!capturing && old == null) {
                drawContent()
                return@drawWithContent
            }
            now.record { this@drawWithContent.drawContent() }
            if (old == null) {
                drawLayer(now)
                return@drawWithContent
            }
            drawImage(old)
            val p = spread.value
            if (p <= 0f) return@drawWithContent
            if (reduced) {
                drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = p }) }
                drawLayer(now)
            } else {
                drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint()) }
                drawLayer(now)
                val hinge = Offset(size.width / 2, if (hingeBelow) size.height else 0f)
                val reach = Offset(size.width / 2, size.height).getDistance() * (1 + SOFT) * p
                drawRect(
                    Brush.radialGradient(
                        0f to Color.Black, 1 - SOFT to Color.Black, 1f to Color.Transparent,
                        center = hinge, radius = reach.coerceAtLeast(1f),
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            drawIntoCanvas { it.restore() }
        },
    ) { content(current) }
}

/** The share of the circle over which old and new melt into each other. */
private const val SOFT = 0.22f
