package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import dev.cordless.loft.ui.components.BARELY
import dev.cordless.loft.ui.components.CursorLayer
import dev.cordless.loft.ui.components.untilDrawn
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius

/**
 * Opens [top] out of a cover in [base], and folds it back into the same cover. One number drives
 * both ways, so changing your mind half way simply turns the motion around. [cover] is asked again
 * on every frame, because the row underneath may still be moving.
 */
@Composable
internal fun ExpandingLayers(
    open: Boolean,
    cover: () -> LayoutCoordinates?,
    modifier: Modifier = Modifier,
    base: @Composable () -> Unit,
    top: @Composable () -> Unit,
) {
    val reduced = Loft.reduceMotion
    val progress = remember { Animatable(if (open) 1f else 0f) }
    val origin = remember { CoverOrigin() }
    LaunchedEffect(open, reduced) {
        val target = if (open) 1f else 0f
        if (progress.value == target) return@LaunchedEffect
        val spec = when {
            reduced -> Motion.fast<Float>()
            open -> Motion.enter()
            else -> Motion.base()
        }
        // On Back the shelf has to be drawn and its cover measured again too. A reversal already has both.
        if ((open && progress.value == 0f) || (!open && progress.value == 1f)) untilDrawn()
        progress.animateTo(target, spec)
    }
    // Both also ask `open`, so on the very first frame of a change neither side is missing.
    val baseShows by remember { derivedStateOf { progress.value < 1f } }
    val topShows by remember { derivedStateOf { progress.value > 0f } }

    Box(modifier.fillMaxSize().onGloballyPositioned { origin.host = it }) {
        if (!open || baseShows) {
            Box(Modifier.fillMaxSize().graphicsLayer {
                // Keep the shelf behind the opening window until the new page can cover it.
                val p = progress.value
                alpha = (1f - if (reduced) p else p * p).coerceAtLeast(BARELY)
            }) {
                CursorLayer(visibility = { 1f - progress.value }, content = base)
            }
        }
        if (open || topShows) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = progress.value
                        if (p < 1f && !reduced) {
                            clip = true
                            shape = Window(lerp(origin.find(cover(), size), Rect(0f, 0f, size.width, size.height), p), Radius.md.toPx())
                        } else {
                            clip = false
                        }
                    },
            ) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val p = progress.value
                        alpha = p.coerceAtLeast(BARELY)
                        if (p < 1f && !reduced) {
                            val from = origin.find(cover(), size)
                            val start = maxOf(from.width / size.width, from.height / size.height).coerceIn(0.1f, 1f)
                            scaleX = lerp(start, 1f, p)
                            scaleY = scaleX
                            translationX = (from.center.x - size.width / 2) * (1 - p)
                            translationY = (from.center.y - size.height / 2) * (1 - p)
                        } else {
                            scaleX = 1f
                            scaleY = 1f
                            translationX = 0f
                            translationY = 0f
                        }
                    },
                ) {
                    // The shared overlay is outside the clip. Bring it up with the expanding
                    // page, not as a full-size outline over the departing cover.
                    CursorLayer(visibility = { progress.value * progress.value }, content = top)
                }
            }
        }
    }
}

/** Finds the cover inside the layers, and remembers the last answer for when it is off screen. */
private class CoverOrigin {
    var host: LayoutCoordinates? = null
    private var last: Rect? = null

    fun find(cover: LayoutCoordinates?, size: Size): Rect {
        val host = host?.takeIf { it.isAttached }
        if (host != null && cover != null && cover.isAttached) {
            val box = host.localBoundingBoxOf(cover, clipBounds = false)
            if (!box.isEmpty) last = box
        }
        return last ?: Rect(size.width * 0.3f, size.height * 0.3f, size.width * 0.7f, size.height * 0.7f)
    }
}

private class Window(private val rect: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rounded(RoundRect(rect, CornerRadius(radius)))
}
