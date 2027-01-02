package dev.cordless.loft.ui.screens.systems

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.rememberSplineBasedDecay
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.zIndex
import dev.cordless.loft.ui.components.CursorAnchor
import dev.cordless.loft.ui.components.LocalCursorAnchor
import dev.cordless.loft.ui.components.LocalOnTouch
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.Well
import dev.cordless.loft.ui.components.domino
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.softLift
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import dev.cordless.loft.ui.components.pressScale
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Remembers where covers are on the hands, so menus and the opening animation can grow from the
 * cover itself, and where each field was scrolled to when it was last on screen.
 */
internal class CoverPlaces {
    private val covers = HashMap<String, LayoutCoordinates>()
    val scrolls = HashMap<String, Float>()

    private var isArriving = false
    private val opened = HashSet<String>()

    /** The player has just come to this screen, so each shelf may make its entrance once more. */
    fun arrive() {
        isArriving = true
        opened.clear()
    }

    /** True the first time a shelf is shown after arriving. */
    fun makesEntrance(name: String): Boolean = isArriving && opened.add(name)

    fun put(key: String, coordinates: LayoutCoordinates) {
        covers[key] = coordinates
    }

    /** Forgets a cover that left, unless a newer copy of it has already taken its place. */
    fun remove(key: String, coordinates: LayoutCoordinates?) {
        if (covers[key] === coordinates) covers.remove(key)
    }

    fun find(key: String): LayoutCoordinates? = covers[key]?.takeIf { it.isAttached }

    companion object {
        /** Files the whole hands area. */
        const val AREA = "area"
    }
}

/** A jump further than this many covers skips the ones in between instead of racing past them all. */
private const val FAR = 12f
private const val FLING_LIMIT = 10f

/** From how far a cover that is turned away is looked at. Closer bends it more. */
private const val FAR_EYE = 9f

/** Only these fields centre the fitted artwork in a fixed slot on every step. */
internal fun FieldPlan.cursorAnchor(index: Int): Offset? {
    if (this !is CarouselPlan && this !is CrossPlan || index !in 0 until count) return null
    val at = rest(index, 0f)
    return Offset(left(index, at) + width(index) / 2f, top(index, at) + height(index) / 2f)
}

/**
 * Draws any [FieldPlan]. Only covers in sight, plus a margin, are composed. The scroll position is
 * read while placing, never while composing, so scrolling moves covers without rebuilding them.
 */
@Composable
internal fun CoverField(
    plan: FieldPlan,
    focus: Int,
    name: String,
    places: CoverPlaces,
    keyOf: (Int) -> String,
    onFocus: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Covers that leave at the top are gone by the time they pass this line, so nothing is cut there. */
    fadeLine: Dp? = null,
    cover: @Composable BoxScope.(Int) -> Unit,
) {
    val reduced = Loft.reduceMotion
    val touch = LocalOnTouch.current
    val scope = rememberCoroutineScope()
    val decay = rememberSplineBasedDecay<Float>()
    val position = remember(name) { Animatable(plan.rest(focus, places.scrolls[name] ?: 0f)) }
    val field = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val centre = plan.cursorAnchor(focus)
    val anchor = remember(centre) { centre?.let { CursorAnchor(it) { field[0] } } }
    val currentPlan by rememberUpdatedState(plan)
    val currentFocus by rememberUpdatedState(focus)
    var held by remember { mutableStateOf(false) }
    val landing = remember { arrayOfNulls<Float>(1) }
    var isEntering by remember(name) { mutableStateOf(places.makesEntrance(name)) }
    LaunchedEffect(name) {
        delay((Motion.DOMINO_LAST + Motion.SLOW).toLong())
        isEntering = false
    }

    DisposableEffect(position) { onDispose { places.scrolls[name] = position.targetValue } }

    LaunchedEffect(position, reduced) {
        snapshotFlow { Triple(currentPlan, currentFocus, held) }.collect { (plan, focus, held) ->
            if (held) return@collect
            val padStep = landing[0] == null
            val target = plan.rest(focus, landing[0] ?: position.targetValue)
            landing[0] = null
            // Remeasuring an unchanged row shouldn't restart a slide or animate an idle grid.
            if (!reduced && padStep && position.targetValue == target &&
                (position.isRunning || position.value == target)) return@collect
            // Retarget from the visible position. A reversed pad step must not inherit fling velocity.
            launch {
                if (reduced) {
                    position.snapTo(target)
                } else {
                    val way = target - position.value
                    if (abs(way) > FAR) position.snapTo(target - sign(way) * FAR / 2)
                    if (padStep) position.animateTo(target, Motion.handoff(Motion.EXIT), initialVelocity = 0f)
                    else position.animateTo(target, Motion.focus())
                }
            }
        }
    }

    val drag = rememberDraggableState { by ->
        scope.launch {
            position.snapTo(currentPlan.dragged(position.value, by))
            val under = currentPlan.focusAt(position.value, currentFocus)
            if (under != currentFocus) onFocus(under)
        }
    }
    val window by remember(plan, position) { derivedStateOf { plan.window(position.value) } }
    val density = LocalDensity.current
    Box(
        modifier.fillMaxSize().onGloballyPositioned { field[0] = it }.draggable(
            drag, if (plan.vertical) Orientation.Vertical else Orientation.Horizontal,
            onDragStarted = {
                touch()
                held = true
            },
            onDragStopped = { velocity ->
                val at = position.value
                val thrown = currentPlan.dragged(at, decay.calculateTargetValue(0f, velocity))
                val rest = currentPlan.settle(thrown.coerceIn(at - FLING_LIMIT, at + FLING_LIMIT))
                landing[0] = rest
                val under = currentPlan.focusAt(rest, currentFocus)
                if (under != currentFocus) onFocus(under)
                held = false
            },
        ),
    ) {
        for (index in window) {
            key(keyOf(index)) {
                Box(
                    Modifier
                        .zIndex(if (index == focus) 1f else 0f)
                        .offset {
                            IntOffset(
                                plan.left(index, position.value).roundToInt(),
                                plan.top(index, position.value).roundToInt(),
                            )
                        }
                        .requiredSize(with(density) { plan.width(index).toDp() }, with(density) { plan.height(index).toDp() })
                        .then(if (fadeLine != null) Modifier.fadeAtTop(plan, index, fadeLine) { position.value } else Modifier)
                        .graphicsLayer {
                            val s = plan.scale(index, position.value)
                            scaleX = s
                            scaleY = s
                            rotationY = plan.turn(index, position.value)
                            rotationZ = plan.lean(index, position.value)
                            cameraDistance = FAR_EYE
                        }
                        .domino(if (isEntering) abs(index - focus) * 2 else null),
                ) {
                    CompositionLocalProvider(LocalCursorAnchor provides anchor) { cover(index) }
                }
            }
        }
    }
}

private fun Modifier.fadeAtTop(plan: FieldPlan, index: Int, line: Dp, at: () -> Float) = graphicsLayer {
    val over = line.toPx() - plan.top(index, at())
    alpha = (1f - over / (plan.height(index) * 0.7f)).coerceIn(0f, 1f)
}

/** How covers without focus step back. */
internal enum class Resting(val scale: Float, val alpha: Float) {
    /** Beside the one in front, as in a carousel. */
    Carousel(0.84f, Motion.COVER_NEIGHBOUR_ALPHA),
    Behind(Motion.NEIGHBOUR_SCALE, Motion.NEIGHBOUR_ALPHA),

    /** The field itself makes the one in front large. */
    Spotlight(1f, Motion.COVER_NEIGHBOUR_ALPHA),
    /** All equal, as in a grid. */
    Level(1f, 1f),
}

/**
 * The frame every cover sits in. [current] is the cover the field is resting on; [focused] is true
 * when the outline belongs on it as well. They differ in the cross, which has two lines.
 */
@Composable
internal fun CoverTile(
    placeKey: String,
    places: CoverPlaces,
    current: Boolean,
    focused: Boolean,
    resting: Resting,
    radius: Dp,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    hue: Color? = null,
    frame: Dp = Size.frame,
    /** The colour of the frame, for a card that brings its own. */
    rim: Color? = null,
    edgeToEdge: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val reduced = Loft.reduceMotion
    // Under a finger a grid shows no focus, but a carousel keeps the front cover in front.
    val raised = current && (resting != Resting.Level || LocalPadInUse.current && LocalHandsActive.current)
    val scale by animateFloatAsState(
        when {
            reduced -> 1f
            resting == Resting.Spotlight -> 1f
            raised && resting == Resting.Carousel -> FOCUS_GAIN
            raised -> Motion.FOCUS_SCALE
            else -> resting.scale
        },
        if (resting == Resting.Carousel && !reduced) Motion.handoff(Motion.EXIT) else Motion.focus(reduced), label = "cover scale",
    )
    val alpha by animateFloatAsState(
        if (current || reduced) 1f else resting.alpha, Motion.handoff(Motion.EXIT), label = "cover alpha",
    )
    val press = pressScale(focused)
    Box(
        modifier
            .fillMaxSize()
            .filedIn(places, placeKey)
            .focusTarget(focused, radius, scale = when (resting) {
                Resting.Carousel -> FOCUS_GAIN
                Resting.Spotlight -> 1f
                else -> Motion.FOCUS_SCALE
            }, hue = hue)
            .graphicsLayer {
                val s = scale * press()
                scaleX = s
                scaleY = s
                this.alpha = alpha
            }
            .then(if (edgeToEdge) Modifier.softLift(radius).clip(RoundedCornerShape(radius)) else Modifier.piece(radius))
            .then(if (rim != null) Modifier.drawBehind { drawRoundRect(rim, cornerRadius = CornerRadius(radius.toPx().coerceAtMost(size.minDimension / 2))) } else Modifier)
            .onTap(onLongPress, onTap),
    ) { if (edgeToEdge) content() else Well(radius, frame, content = content) }
}

/** Files this cover's position under [key] for as long as it is on screen. */
@Composable
internal fun Modifier.filedIn(places: CoverPlaces, key: String): Modifier {
    val latest = remember(key) { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(places, key) { onDispose { places.remove(key, latest[0]) } }
    return onGloballyPositioned {
        latest[0] = it
        places.put(key, it)
    }
}
