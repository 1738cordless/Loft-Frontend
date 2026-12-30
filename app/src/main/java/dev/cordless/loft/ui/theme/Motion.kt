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

    /** The stage waits this long after the last move before it changes its art. */
    const val REST = 150L

    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    val Accelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    const val FOCUS_SCALE = 1.06f
    const val PRESS_SCALE = 0.97f
    const val NEIGHBOUR_SCALE = 0.88f
    const val NEIGHBOUR_ALPHA = 0.8f
    const val DISABLED_ALPHA = 0.4f
    const val EDIT_SCALE = 0.96f

    val TabSlide = 24.dp
    val SheetRise = 16.dp

    private const val FOCUS_DAMPING = 0.82f
    private const val FOCUS_STIFFNESS = 500f

    /** The one focus spring; with Reduce motion on, a short plain change instead. */
    fun <T> focus(reduced: Boolean = false): FiniteAnimationSpec<T> =
        if (reduced) tween(FAST, easing = Standard) else spring(FOCUS_DAMPING, FOCUS_STIFFNESS)

    fun <T> fast(): FiniteAnimationSpec<T> = tween(FAST, easing = Standard)
    fun <T> base(): FiniteAnimationSpec<T> = tween(BASE, easing = Standard)
    fun <T> enter(): FiniteAnimationSpec<T> = tween(SLOW, easing = Decelerate)
    fun <T> sheetIn(): FiniteAnimationSpec<T> = tween(BASE, easing = Decelerate)
    fun <T> exit(): FiniteAnimationSpec<T> = tween(EXIT, easing = Accelerate)
    fun <T> back(): FiniteAnimationSpec<T> = tween(BACK, easing = Accelerate)
}
