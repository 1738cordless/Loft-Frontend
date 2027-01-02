package dev.cordless.loft.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.dp

/** Every duration, curve and spring in Loft. Screens never write their own numbers. */
object Motion {
    const val PRESS = 80
    const val FAST = 120
    const val EXIT = 160
    const val BASE = 200
    const val BACK = 240
    const val SLOW = 320
    const val SHIMMER = 1200

    /** How long something takes to step aside before the next thing arrives. */
    const val LEAVE = 90

    /** A new theme flows over the screens this slowly. */
    const val REVEAL = 620

    /** The first look at Loft: boxes slide in and the wordmark lands. */
    const val INTRO = 1050

    /** From one domino to the next, and the longest any of them waits. */
    const val DOMINO = 8
    const val DOMINO_LAST = 48
    const val DOMINO_FROM = 0.99f
    const val SHEET_FROM = 0.98f

    /** A new tile hangs over the stage this long before it reaches the shelf below. */
    const val DROP = 420

    /** The stage waits this long after the last move before it changes its art. */
    const val REST = 150L

    /** How long a picture has to stay before the ground behind it is left out. Longer than a step, so leafing never switches it. */
    const val GROUND_RESTS = 700L

    /** The bar with the places stays this long after L or R. */
    const val DOCK_STAYS = 1_600L

    /** Screens at rest: how long one picture stays, and how slowly it gives way to the next. */
    const val REST_EACH = 14_000L
    const val REST_IN = 900

    /** The moving ground: this long for each dp, slow enough to notice only when nothing else happens. */
    const val DRIFT = 170

    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val Accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val FOCUS_SCALE = 1.06f
    const val PRESS_SCALE = 0.97f
    const val NEIGHBOUR_SCALE = 0.88f
    const val NEIGHBOUR_ALPHA = 1f
    const val DISABLED_ALPHA = 0.4f
    const val EDIT_SCALE = 0.94f

    /** A box in a menu, which has close neighbours. */
    const val BOX_SCALE = 1.02f

    /** What is being carried stands this much larger than the rest. */
    const val HELD_SCALE = 1.1f

    val TabSlide = 20.dp

    /** How far a marquee travels when the next platform or game takes its place. */
    val MarqueeSlide = 12.dp
    const val COVER_NEIGHBOUR_ALPHA = 0.86f

    /** How far the two halves of Loft travel while they trade screens. */
    val SwapRise = 72.dp
    val SheetRise = 12.dp
    val DominoRise = 4.dp

    private const val FOCUS_DAMPING = 0.82f
    private const val FOCUS_STIFFNESS = 500f

    /** The one focus spring; with Reduce motion on, a short plain change instead. */
    fun <T> focus(reduced: Boolean = false): FiniteAnimationSpec<T> =
        if (reduced) tween(FAST, easing = Standard) else spring(FOCUS_DAMPING, FOCUS_STIFFNESS)

    /** For things with some weight: a page that opens, a tile that lands. */
    fun <T> settle(reduced: Boolean = false): FiniteAnimationSpec<T> =
        if (reduced) tween(FAST, easing = Standard) else spring(0.74f, 330f)

    /** Something dropped: it bounces once and is still. */
    fun <T> land(): FiniteAnimationSpec<T> = spring(0.7f, 260f)

    fun <T> fast(): FiniteAnimationSpec<T> = tween(FAST, easing = Standard)
    private val Handoff = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
    fun <T> handoff(duration: Int = BASE): FiniteAnimationSpec<T> = tween(duration, easing = Handoff)
    fun <T> base(): FiniteAnimationSpec<T> = tween(BASE, easing = Standard)
    fun <T> enter(): FiniteAnimationSpec<T> = tween(SLOW, easing = Decelerate)
    fun <T> exit(): FiniteAnimationSpec<T> = tween(EXIT, easing = Accelerate)
    fun <T> back(): FiniteAnimationSpec<T> = tween(BACK, easing = Accelerate)
}
