package dev.cordless.loft.ui.screens.home.shelves

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import dev.cordless.loft.ui.theme.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * What the eye sees while the shelves scroll. [HomeState] says where they should be; these glide
 * there, each shelf sideways on its own and all of them up and down together. Read only while
 * placing tiles, so scrolling never recomposes anything.
 */
@Stable
class ShelfScroll(private val state: HomeState) {
    private val sideways = mutableMapOf<String, Animatable<Float, AnimationVector1D>>()

    /** In dp. */
    val down = Animatable(state.scrollY)

    /** In columns. */
    fun along(shelfId: String) = sideways.getOrPut(shelfId) { Animatable(state.scrollOf(shelfId)) }

    suspend fun glide(which: Animatable<Float, AnimationVector1D>, to: Float, reduced: Boolean) {
        if (which.value == to) return
        if (reduced) which.snapTo(to) else which.animateTo(to, Motion.focus())
    }

    /** Lets a finger drag a shelf along, or all of them up and down, and carry on when it lets go. */
    suspend fun PointerInputScope.followFinger(metrics: ShelfMetrics, scope: CoroutineScope, onTouch: () -> Unit) {
        var start = Offset.Zero
        var drag: Drag? = null
        val tracker = VelocityTracker()
        detectDragGestures(
            onDragStart = {
                start = it
                drag = null
                tracker.resetTracking()
                onTouch()
            },
            onDragEnd = {
                val velocity = tracker.calculateVelocity()
                drag?.let { scope.launch { it.fling(velocity.x, velocity.y, density) } }
            },
            onDrag = { change, amount ->
                tracker.addPointerInputChange(change)
                change.consume()
                val current = drag ?: dragFrom(start.y / density, abs(amount.x) > abs(amount.y), metrics)?.also { drag = it }
                current?.let { scope.launch { it.by(amount.x, amount.y, density) } }
            },
        )
    }

    private fun dragFrom(y: Float, isSideways: Boolean, metrics: ShelfMetrics): Drag? {
        if (!isSideways) return Drag(down, { state.lowest }, 1f, isSideways = false, state::scrollDown)
        val at = y + down.value
        val shelf = state.shelves.withIndex().lastOrNull { metrics.shelfTop(state.shelves, it.index) <= at }?.value ?: return null
        return Drag(along(shelf.id), { state.furthest(shelf) }, metrics.step, isSideways = true) { state.scrollSideways(shelf.id, it) }
    }

    /** [unit] is how many dp one step of [scroll] is worth. */
    private class Drag(
        private val scroll: Animatable<Float, AnimationVector1D>,
        private val end: () -> Float,
        private val unit: Float,
        private val isSideways: Boolean,
        private val settle: (Float) -> Unit,
    ) {
        private fun toUnits(x: Float, y: Float, density: Float) = -(if (isSideways) x else y) / density / unit

        suspend fun by(x: Float, y: Float, density: Float) {
            scroll.snapTo((scroll.value + toUnits(x, y, density)).coerceIn(0f, end()))
            settle(scroll.value)
        }

        suspend fun fling(x: Float, y: Float, density: Float) {
            try {
                scroll.updateBounds(0f, end())
                scroll.animateDecay(toUnits(x, y, density), exponentialDecay())
                settle(scroll.value)
            } finally {
                // A button press can take over mid-way; its own target may lie past these.
                scroll.updateBounds(null, null)
            }
        }
    }
}

fun Modifier.dragShelves(scroll: ShelfScroll, metrics: ShelfMetrics, scope: CoroutineScope, onTouch: () -> Unit): Modifier =
    pointerInput(scroll, metrics) { with(scroll) { followFinger(metrics, scope, onTouch) } }
