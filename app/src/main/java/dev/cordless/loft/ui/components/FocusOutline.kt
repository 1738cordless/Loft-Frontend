package dev.cordless.loft.ui.components

import android.graphics.Matrix
import android.graphics.SweepGradient
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.CursorKind
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.screens.themes.outlinePair
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.flow.collectLatest

/** True while a controller is in use. Touch hides the cursor until the next button press. */
val LocalPadInUse = compositionLocalOf { true }

private val LocalCursor = staticCompositionLocalOf<Cursor?> { null }

/** Optional content drawn inside the moving outline, not at its destination. */
internal typealias CursorFill = DrawScope.(Rect, Float, Float) -> Unit
internal val LocalCursorFill = staticCompositionLocalOf<CursorFill?> { null }

/** A shelf that moves under a fixed selection supplies the resting centre in shelf coordinates. */
internal class CursorAnchor(val centre: Offset, val field: () -> LayoutCoordinates?)
internal val LocalCursorAnchor = compositionLocalOf<CursorAnchor?> { null }

/** True when the outline wears the colours of what it holds and keeps moving. */
val LocalDynamicOutline = staticCompositionLocalOf { false }

/** False inside anything that does not have focus now, or is on its way out. */
private val LocalMayHold = compositionLocalOf { true }

// A cursor is drawn outside the layers that move its target. Carry their visibility into
// the overlay, and use the layer's identity to separate page changes from ordinary steps.
private val LocalCursorLayer = staticCompositionLocalOf<(() -> Float)?> { null }

@Composable
internal fun CursorLayer(visibility: () -> Float, content: @Composable () -> Unit) {
    val parent = LocalCursorLayer.current
    val latest = rememberUpdatedState(visibility)
    val visible = remember(parent) { { (parent?.invoke() ?: 1f) * latest.value().coerceIn(0f, 1f) } }
    CompositionLocalProvider(LocalCursorLayer provides visible, content = content)
}

/** Travel within a surface. A modal surface never inherits a page's coordinates or momentum. */
private class Cursor {
    var host by mutableStateOf<LayoutCoordinates?>(null)
    var reduced = false
        set(value) {
            if (field == value) return
            field = value
            if (value) {
                motion.stop()
                leaving = null
                breath = 0f
            }
            isAwake = true
        }
    var wanted = false
        set(value) {
            field = value
            isAwake = true
        }

    /** False only when nothing about the cursor can change until something happens. */
    var isAwake by mutableStateOf(false)
        private set

    /** Rises with every change. Only drawing reads it, so a moving cursor recomposes nothing. */
    private var picture by mutableIntStateOf(0)

    private val motion = CursorMotion()
    private var owner: Any? = null
    private var layer: (() -> Float)? = null
    private var follow = 0f
    private var coords: LayoutCoordinates? = null
    private var anchor: CursorAnchor? = null
    private var target = Rect.Zero
    private var radius = 0f
    private var scale = 1f
    private var inset = 0f
    private var ring = Color.Unspecified to Color.Unspecified
    private var wantedRing = ring
    private var fill: CursorFill? = null
    private var lastFilled = false
    private var fromFilled = false
    var glow by mutableStateOf(0f)
    var kind by mutableStateOf(CursorKind.Ring)
    private var alpha = 0f
    private var angle = 0f

    /** Spins the two colours faster for a moment after each move, then lets them drift and rest. */
    private var spin = 0f
    private var drift = 0f

    /** In this way of drawing it, light runs round it for as long as somebody is playing with it, and then rests. */
    var lineScale by mutableStateOf(1f)
    var isDynamic = false
        set(value) {
            if (field == value) return
            field = value
            sweepOf = null
            isAwake = true
        }
    private var breath = 0f

    /** The two colours running round a point. It is made once for a pair of colours and only turned after that. */
    private var sweep = SweepGradient(0f, 0f, intArrayOf(0, 0), null)
    private var brush = brushFor(sweep)
    private var sweepOf: Pair<Color, Color>? = null
    private val turn = Matrix()

    /** Where the cursor was when it changed hands, until its new place has been measured for good. */
    private var leaving: Pair<Rect, Float>? = null

    fun hold(by: Any, at: LayoutCoordinates, radiusPx: Float, itemScale: Float, insetPx: Float, colors: Pair<Color, Color>, content: CursorFill?, anchor: CursorAnchor?, layer: (() -> Float)?) {
        val place = placeOf(at, itemScale, insetPx, anchor) ?: return
        if (place.isEmpty) return
        this.anchor = anchor
        val changedLayer = this.layer !== layer
        val isNew = owner !== by || changedLayer
        if (isNew) {
            this.layer = layer
            fromFilled = lastFilled && !changedLayer
            if (changedLayer) alpha = 0f
            leaving = if (alpha > SEEN && !reduced) motion.rectFor(target) to motion.radiusFor(radius * scale) else null
            if (leaving == null) motion.stop()
            // Layer transforms don't necessarily trigger onGloballyPositioned. Follow through
            // the last staggered arrival even on a plain outline with no rotating colours.
            follow = (Motion.DOMINO_LAST + Motion.SLOW) / 1000f
            owner = by
            spin = SPIN_KICK
            // Only the kinds that show both colours have something to turn.
            drift = if (isDynamic) DYNAMIC_TIME else if (kind.turns) DRIFT_TIME else 0f
        }
        coords = at
        target = place
        radius = radiusPx
        scale = itemScale
        inset = insetPx
        wantedRing = colors
        fill = content
        lastFilled = content != null
        if (ring.first == Color.Unspecified || alpha <= SEEN || reduced) ring = colors
        if (reduced) alpha = if (wanted) 1f else 0f
        // Both the change of hands and the layout that follows it start from the same picture.
        leaving?.let { (from, corner) -> motion.travel(from, corner, target, radius * scale) }
        isAwake = true
        picture++
    }

    fun letGo(by: Any) {
        if (owner !== by) return
        owner = null
        coords = null
        anchor = null
        fill = null
        isAwake = true
    }

    private fun placeOf(at: LayoutCoordinates, grow: Float, inset: Float, anchor: CursorAnchor?): Rect? {
        val host = host?.takeIf { it.isAttached } ?: return null
        if (!at.isAttached) return null
        val field = anchor?.field?.invoke()
        val box = if (anchor != null && field != null && field.isAttached) {
            // Use the fitted artwork's natural size, not a neighbour's temporary scale.
            val half = Offset(at.size.width / 2f, at.size.height / 2f)
            Rect(host.localPositionOf(field, anchor.centre - half), host.localPositionOf(field, anchor.centre + half))
        } else host.localBoundingBoxOf(at, clipBounds = false)
        val dx = box.width * (grow - 1) / 2 - inset
        val dy = box.height * (grow - 1) / 2 - inset
        return Rect(box.left - dx, box.top - dy, box.right + dx, box.bottom + dy)
    }

    fun step(seconds: Float) {
        leaving = null
        // A page that is still growing or sliding moves its items without telling them.
        coords?.let { at -> placeOf(at, scale, inset, anchor)?.let { if (!it.isEmpty) target = it } }
        follow = (follow - seconds).coerceAtLeast(0f)
        motion.step(seconds)
        val shows = wanted && owner != null
        val fade = if (shows) FADE_IN else FADE_OUT
        alpha = if (reduced) {
            if (shows) 1f else 0f
        } else (alpha + (if (shows) 1 else -1) * seconds / fade).coerceIn(0f, 1f)
        if (ring != wantedRing) {
            val change = 1 - exp(-seconds * COLOUR_SPEED)
            val next = lerp(ring.first, wantedRing.first, change) to lerp(ring.second, wantedRing.second, change)
            ring = if (next == ring) wantedRing else next
        }
        spin *= exp(-seconds * SPIN_FADES)
        drift = (drift - seconds).coerceAtLeast(0f)
        if (!reduced) {
            val pace = (if (isDynamic) DYNAMIC_PACE else DRIFT) * drift.coerceAtMost(1f)
            angle = (angle + (spin * (if (isDynamic) 0.5f else 1f) + pace) * seconds) % 360f
            breath = if (isDynamic) (sin(drift * BREATH) * 0.5f + 0.5f) * drift.coerceAtMost(1f) else 0f
        }
        picture++
        val isResting = !motion.isMoving && (alpha == 0f || alpha == 1f) && (reduced || !shows || drift == 0f && follow == 0f)
        if (isResting) {
            if (owner == null) layer = null
            ring = wantedRing
            isAwake = false
        }
    }

    fun DrawScope.draw(obstacle: DrawScope.() -> Rect?) {
        picture
        val visible = this@Cursor.alpha * (layer?.invoke() ?: 1f)
        if (visible <= 0f || target.isEmpty) return
        val stroke = Size.focusStroke.toPx() * lineScale
        val gap = stroke / 2 - Size.focusBite.toPx()
        val bounds = motion.rectFor(target)
        val dock = obstacle()
        val alpha = if (dock == null) visible else visible * cursorClearance(bounds.inflate(stroke), dock, GLOW.toPx())
        if (alpha <= 0f) return
        val rounding = motion.radiusFor(radius * scale)
        fill?.invoke(this, bounds, rounding, alpha * cursorFillAlpha(bounds, target, fromFilled))
        val rect = bounds.inflate(gap)
        val corner = rounding + gap
        cursorShape(kind, rect, corner, stroke, sweep(rect), lerp(ring.first, ring.second, 0.5f), alpha, if (isDynamic) 0.8f + 0.2f * breath else glow, GLOW.toPx() * if (isDynamic) 1.15f + 0.35f * breath else 1f, isDynamic)
    }

    private fun sweep(rect: Rect): ShaderBrush {
        if (ring != sweepOf) {
            sweepOf = ring
            val near = ring.first.toArgb()
            val far = ring.second.toArgb()
            sweep = if (isDynamic) {
                // One short light with a long tail, and the second colour across from it.
                val light = lerp(ring.first, Color.White, 0.78f).toArgb()
                SweepGradient(0f, 0f, intArrayOf(near, far, far, near, light, near), floatArrayOf(0f, 0.3f, 0.52f, 0.78f, 0.93f, 1f))
            } else SweepGradient(0f, 0f, intArrayOf(near, far, near), null)
            brush = brushFor(sweep)
        }
        val shader = sweep
        turn.setRotate(angle)
        turn.postTranslate(rect.center.x, rect.center.y)
        shader.setLocalMatrix(turn)
        return brush
    }

    private fun brushFor(shader: SweepGradient) = object : ShaderBrush() {
        override fun createShader(size: androidx.compose.ui.geometry.Size) = shader
    }

    private companion object {
        val GLOW = 9.dp
        const val SEEN = 0.05f
        const val FADE_IN = 0.09f
        const val FADE_OUT = 0.12f
        const val COLOUR_SPEED = 14f
        const val SPIN_KICK = 520f
        const val SPIN_FADES = 5f
        const val DRIFT = 46f
        const val DRIFT_TIME = 1.4f

        /** Degrees a second, and after how many seconds without a move it comes to rest. */
        const val DYNAMIC_PACE = 105f
        const val DYNAMIC_TIME = 20f
        const val BREATH = 2.4f
    }
}

/** Paint only over this surface; the dock, bars and the next surface are siblings above it. */
@Composable
fun CursorHost(
    modifier: Modifier = Modifier,
    active: Boolean = true,
    obstacle: DrawScope.() -> Rect? = { null },
    content: @Composable BoxScope.() -> Unit,
) {
    val cursor = remember { Cursor() }
    val reduced = Loft.reduceMotion
    val padInUse = active && LocalPadInUse.current
    val kind = Loft.recipe.cursor
    val glow = if (Loft.colors.isLight) 0.5f else 0.75f
    val lineScale = 1f + (dev.cordless.loft.ui.theme.LocalOutlineWeight.current.coerceIn(0, 2) - 1) * 0.2f
    val isDynamic = Loft.recipe.usesDynamicOutline(LocalDynamicOutline.current)
    SideEffect {
        cursor.reduced = reduced
        cursor.lineScale = lineScale
        cursor.glow = glow
        cursor.kind = kind
        cursor.isDynamic = isDynamic
    }
    LaunchedEffect(padInUse) { cursor.wanted = padInUse }
    LaunchedEffect(cursor) {
        snapshotFlow { cursor.isAwake }.collectLatest { awake ->
            var last = 0L
            while (awake) {
                withFrameNanos { now ->
                    cursor.step(if (last == 0L) FIRST_FRAME else (now - last) / 1e9f)
                    last = now
                }
            }
        }
    }
    Box(modifier) {
        // An outer swap already fades this entire host, including its overlay.
        CompositionLocalProvider(LocalCursor provides cursor, LocalCursorLayer provides null, LocalMayHold provides (active && LocalMayHold.current)) { content() }
        Box(
            Modifier.fillMaxSize()
                .onGloballyPositioned { cursor.host = it }
                .graphicsLayer {}
                .drawBehind { if (active) with(cursor) { draw(obstacle) } },
        )
    }
}

private const val FIRST_FRAME = 1 / 60f

/** Whether both colours can be seen running round it. */
private val CursorKind.turns get() = this == CursorKind.Ring || this == CursorKind.Corners

/** A part of the screen. The cursor can only be inside it while it is [active]. */
@Composable
fun FocusArea(modifier: Modifier = Modifier, active: Boolean = true, content: @Composable BoxScope.() -> Unit) {
    CompositionLocalProvider(LocalMayHold provides (LocalMayHold.current && active)) { Box(modifier, content = content) }
}

/** Wrap what an AnimatedContent shows: a page that is leaving lets go of the cursor at once. */
@Composable
fun AnimatedVisibilityScope.CursorFollows(content: @Composable () -> Unit) {
    val stays = transition.targetState == EnterExitState.Visible
    val seen = transition.animateFloat(transitionSpec = { Motion.fast() }, label = "cursor visibility") {
        if (it == EnterExitState.Visible) 1f else 0f
    }
    CompositionLocalProvider(LocalMayHold provides (LocalMayHold.current && stays)) {
        CursorLayer(visibility = { seen.value }, content = content)
    }
}

/**
 * Marks an item the cursor can land on. Put it before any scaling of the item itself. [scale] is the
 * size the item grows to when focused. The outline looks the same everywhere, except that something
 * which cannot be undone turns it to the warning colour. A [snug] cursor lies on the edge of the item instead of around
 * it, for rows that stand close together.
 */
@Composable
fun Modifier.focusTarget(focused: Boolean, radius: Dp, scale: Float = Motion.FOCUS_SCALE, hue: Color? = null, snug: Boolean = false): Modifier {
    val cursor = LocalCursor.current ?: return this
    val holds = focused && LocalMayHold.current
    // Unfocused neighbours do not need colour conversion, layout callbacks or an effect.
    if (!holds) return this
    val insetPx = if (snug) with(LocalDensity.current) { Size.focusReach.toPx() } else 0f
    val radiusPx = with(LocalDensity.current) { radius.toPx() } - insetPx
    val colors = Loft.colors
    val recipe = Loft.recipe
    val isDynamic = recipe.usesDynamicOutline(LocalDynamicOutline.current)
    val color = remember(recipe, colors, isDynamic, hue) {
        recipe.outlinePair(colors, isDynamic, hue)
    }
    val grow = if (Loft.reduceMotion) 1f else scale
    val fill = LocalCursorFill.current
    val anchor = LocalCursorAnchor.current
    val layer = LocalCursorLayer.current
    val key = remember { Any() }
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }

    DisposableEffect(cursor) { onDispose { cursor.letGo(key) } }
    // A static first tile can be positioned before the overlay. Claim it once the host exists.
    DisposableEffect(cursor, radiusPx, grow, insetPx, color, fill, anchor, layer, cursor.host != null) {
        coords[0]?.let { cursor.hold(key, it, radiusPx, grow, insetPx, color, fill, anchor, layer) }
        onDispose { }
    }
    return onGloballyPositioned {
        coords[0] = it
        cursor.hold(key, it, radiusPx, grow, insetPx, color, fill, anchor, layer)
    }
}
