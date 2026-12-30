package dev.cordless.loft.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.neighbour
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest

/** True while a controller is in use. Touch hides every outline until the next button press. */
val LocalPadInUse = compositionLocalOf { true }

private val LocalOutline = compositionLocalOf<OutlineState?> { null }

@Stable
private class OutlineState {
    var host: LayoutCoordinates? = null
    var owner by mutableStateOf<Any?>(null)
    var target by mutableStateOf(Rect.Zero)
    var radius by mutableStateOf(0f)
    var scale by mutableStateOf(1f)
    var hue by mutableStateOf<Color?>(null)

    /** Where the outline was when focus moved, relative to where it is going. */
    private var fromRect = Rect.Zero
    private var fromRadius = 0f
    val travel = Animatable(0f)
    var direction = Offset.Zero
        private set

    fun report(owner: Any, coords: LayoutCoordinates, radiusPx: Float, itemScale: Float, itemHue: Color?) {
        val host = host?.takeIf { it.isAttached } ?: return
        if (!coords.isAttached) return
        val rect = host.localBoundingBoxOf(coords, clipBounds = false)
        val grown = Rect(
            rect.left - rect.width * (itemScale - 1) / 2,
            rect.top - rect.height * (itemScale - 1) / 2,
            rect.right + rect.width * (itemScale - 1) / 2,
            rect.bottom + rect.height * (itemScale - 1) / 2,
        )
        if (this.owner !== owner) {
            val now = drawnRect()
            val isFirst = this.owner == null || now == Rect.Zero
            fromRect = if (isFirst) Rect.Zero else now minus grown
            fromRadius = if (isFirst) 0f else drawnRadius() - radiusPx
            direction = if (isFirst) Offset.Zero else grown.center - now.center
            this.owner = owner
        }
        target = grown
        radius = radiusPx
        scale = itemScale
        hue = itemHue
    }

    fun release(owner: Any) {
        if (this.owner === owner) this.owner = null
    }

    // The offset fades out while the target itself may be scrolling, so the two never fight.
    fun drawnRect() = target plus (fromRect times travel.value)
    fun drawnRadius() = radius + fromRadius * travel.value
}

private infix fun Rect.minus(o: Rect) = Rect(left - o.left, top - o.top, right - o.right, bottom - o.bottom)
private infix fun Rect.plus(o: Rect) = Rect(left + o.left, top + o.top, right + o.right, bottom + o.bottom)
private infix fun Rect.times(f: Float) = Rect(left * f, top * f, right * f, bottom * f)

/**
 * Draws the one focus outline for everything inside it. The outline glides from item to item and
 * reshapes on the way, and takes the colour of whatever it holds. Its two colours slide along it as it lands.
 */
@Composable
fun FocusOutlineHost(
    modifier: Modifier = Modifier,
    active: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val state = remember { OutlineState() }
    val reduced = Loft.reduceMotion
    val ring by animateColorAsState(Loft.colors.ringFor(state.hue), Motion.base(), label = "outline colour")
    val visible = active && LocalPadInUse.current && state.owner != null
    val alpha by animateFloatAsState(if (visible) 1f else 0f, Motion.fast(), label = "outline alpha")

    LaunchedEffect(state, reduced) {
        snapshotFlow { state.owner }.collectLatest { owner ->
            if (owner == null) return@collectLatest
            state.travel.snapTo(if (reduced) 0f else 1f)
            state.travel.animateTo(0f, Motion.focus(reduced))
        }
    }

    CompositionLocalProvider(LocalOutline provides state) {
        Box(
            modifier
                .onGloballyPositioned { state.host = it }
                .drawWithContent {
                    drawContent()
                    if (alpha > 0f) drawOutline(state, ring, ring.neighbour(), alpha)
                },
            content = content,
        )
    }
}

private fun ContentDrawScope.drawOutline(state: OutlineState, ring: Color, tail: Color, alpha: Float) {
    val rect = state.drawnRect()
    if (rect.width <= 0f || rect.height <= 0f) return
    val stroke = Size.focusStroke.toPx()
    val gap = Size.focusGap.toPx() + stroke / 2
    val outer = rect.inflate(gap)
    val moving = abs(state.travel.value).coerceIn(0f, 1f)
    // Two neighbouring colours meet along the diagonal. On the way they slide across each other.
    val slide = Offset(outer.width, outer.height) * moving
    val brush = Brush.linearGradient(listOf(ring, ring, tail, tail), outer.topLeft + slide, outer.bottomRight + slide)
    drawRoundRect(
        brush = brush,
        topLeft = outer.topLeft,
        size = outer.size,
        cornerRadius = CornerRadius(state.drawnRadius() * state.scale + gap),
        style = Stroke(stroke),
        alpha = alpha,
    )
}

/**
 * Marks an item the outline can land on. Put it before any scaling, so the outline follows the
 * item's place in the layout. [scale] is the size the item grows to when focused.
 */
@Composable
fun Modifier.focusTarget(focused: Boolean, radius: Dp, scale: Float = Motion.FOCUS_SCALE, hue: Color? = null): Modifier {
    val outline = LocalOutline.current ?: return this
    val density = androidx.compose.ui.platform.LocalDensity.current
    val radiusPx = with(density) { radius.toPx() }
    val key = remember { Any() }
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val grow = if (Loft.reduceMotion) 1f else scale

    LaunchedEffect(focused, radiusPx, grow, hue) {
        if (focused) coords[0]?.let { outline.report(key, it, radiusPx, grow, hue) }
    }
    DisposableEffect(outline) { onDispose { outline.release(key) } }

    return onGloballyPositioned {
        coords[0] = it
        if (focused) outline.report(key, it, radiusPx, grow, hue)
    }
}
