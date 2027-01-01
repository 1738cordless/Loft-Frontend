package dev.cordless.loft.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion

/**
 * Waits until something just put on the screen has been built and drawn once. Building a whole page takes longer
 * than one frame, and an animation that is already running meanwhile skips its beginning, which looks like a jolt.
 */
suspend fun untilDrawn() = repeat(2) { withFrameNanos { } }

/** One page in a [PageTurn], on its way in or out. */
private class Leaf<T>(val page: T, shown: Float) {
    val there = Animatable(shown)
    var isStaying by mutableStateOf(true)
    /** Where it comes from, and the way it leaves. */
    var way by mutableStateOf(Offset.Zero)
}

/**
 * One page takes another's place. The new one is built out of sight while the old one stays as it was, and only
 * when it stands does the change begin, so what moves always moves evenly. [way] is how far the new page comes
 * from; the old one leaves to the other side. With [over] the new one comes in on top, for pictures that fill
 * the screen: the light never dips between two of them.
 */
@Composable
fun <T> PageTurn(
    target: T,
    modifier: Modifier = Modifier,
    over: Boolean = false,
    way: () -> Offset = { Offset.Zero },
    content: @Composable (T) -> Unit,
) {
    val reduced = Loft.reduceMotion
    val leaves = remember { mutableStateListOf(Leaf(target, 1f)) }
    if (leaves.none { it.page == target }) leaves.add(Leaf(target, 0f))
    Box(modifier.fillMaxSize()) {
        for (leaf in leaves) key(leaf) {
            val isTarget = leaf.page == target
            LaunchedEffect(isTarget) {
                leaf.isStaying = isTarget
                val from = if (reduced) Offset.Zero else way()
                if (isTarget) {
                    if (leaf.there.value == 1f) return@LaunchedEffect
                    leaf.way = from
                    untilDrawn()
                    leaf.there.animateTo(1f, tween(if (over) Motion.SLOW else Motion.BASE, if (over) 0 else Motion.LEAVE, if (over) Motion.Standard else Motion.Decelerate))
                } else {
                    leaf.way = -from
                    untilDrawn()
                    leaf.there.animateTo(if (over) 1f else 0f, tween(if (over) Motion.SLOW else Motion.LEAVE, easing = Motion.Standard))
                    leaves.remove(leaf)
                }
            }
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    val p = leaf.there.value
                    // Never quite nothing: what is not drawn at all would still have to be drawn for the first time later.
                    alpha = p.coerceAtLeast(BARELY)
                    translationX = leaf.way.x * (1 - p)
                    translationY = leaf.way.y * (1 - p)
                },
            ) { FocusArea(Modifier.fillMaxSize(), active = leaf.isStaying && isTarget) { content(leaf.page) } }
        }
    }
}

/** Too faint to see, and still drawn: a page at this strength is ready before it shows. */
internal const val BARELY = 1 / 250f
