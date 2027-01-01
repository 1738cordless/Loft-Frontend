package dev.cordless.loft.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Waits until something just put on the screen has been built and drawn once. Building a whole page takes longer
 * than one frame, and an animation that is already running meanwhile skips its beginning, which looks like a jolt.
 */
suspend fun untilDrawn() = repeat(2) { withFrameNanos { } }

/** One page in a [PageTurn], on its way in or out. */
private class Leaf<T>(val id: Any?, page: T, shown: Float) {
    var page by mutableStateOf(page)

    /** How much of it can be seen, and how far it has come. It is clear a little before it stands still. */
    val seen = Animatable(shown)
    val come = Animatable(shown)
    var isStaying by mutableStateOf(true)

    /** Where it comes from, and the way it leaves. */
    var way by mutableStateOf(Offset.Zero)
}

/**
 * One page takes another's place. The new one is built out of sight while the old one stays as it was, and only
 * when it stands does the change begin, so what moves always moves evenly. [way] is how far the new page comes
 * from; the old one leaves to the other side. With [over] the new one comes in on top, for pictures that fill
 * the screen: the light never dips between two of them. Pages with the same [contentKey] are one page that changed.
 */
@Composable
fun <T> PageTurn(
    target: T,
    modifier: Modifier = Modifier.fillMaxSize(),
    over: Boolean = false,
    way: () -> Offset = { Offset.Zero },
    /** The size a new page starts at. */
    grow: Float = 1f,
    alignment: Alignment = Alignment.TopStart,
    contentKey: (T) -> Any? = { it },
    /** True for a page that is one flat picture. It can fade by itself, without a second screen to fade on. */
    flat: (T) -> Boolean = { false },
    content: @Composable (T) -> Unit,
) {
    val reduced = Loft.reduceMotion
    val id = contentKey(target)
    val leaves = remember { mutableStateListOf(Leaf(id, target, 1f)) }
    val known = leaves.firstOrNull { it.id == id }
    if (known == null) leaves.add(Leaf(id, target, 0f)) else if (known.page != target) known.page = target
    Box(modifier, alignment) {
        for (leaf in leaves) key(leaf) {
            val isTarget = leaf.id == id
            LaunchedEffect(isTarget, reduced) {
                leaf.isStaying = isTarget
                val from = if (reduced) Offset.Zero else way()
                val fadeTime = if (reduced) Motion.FAST else Motion.EXIT
                if (isTarget) {
                    if (leaf.seen.value == 1f && leaf.come.value == 1f) return@LaunchedEffect
                    // On reversal the page is already drawn: keep its direction and finish
                    // the slide even if its shorter fade had already ended.
                    if (leaf.seen.value == 0f) {
                        leaf.way = from
                        untilDrawn()
                    }
                    if (reduced) leaf.come.snapTo(1f)
                    else launch { leaf.come.animateTo(1f, Motion.enter()) }
                    leaf.seen.animateTo(1f, tween(if (over && !reduced) Motion.SLOW else fadeTime, easing = Motion.Standard))
                    return@LaunchedEffect
                }
                // Passed by before it was ever seen.
                if (leaf.seen.value == 0f) {
                    leaves.remove(leaf)
                    return@LaunchedEffect
                }
                untilDrawn()
                if (over && leaves.indexOf(leaf) < leaves.indexOfFirst { it.isStaying }) {
                    // It lies under the new one, and leaves once nothing of it can be seen.
                    snapshotFlow { leaves.lastOrNull()?.let { it === leaf || it.seen.value >= 1f } != false }.first { it }
                } else {
                    if (leaf.come.value == 1f) leaf.way = -from
                    if (!reduced) launch { leaf.come.animateTo(0f, Motion.exit()) }
                    leaf.seen.animateTo(0f, tween(if (over && !reduced) Motion.BASE else fadeTime, easing = Motion.Standard))
                }
                leaves.remove(leaf)
            }
            Box(
                Modifier.graphicsLayer {
                    // Never quite nothing: what is not drawn at all would still have to be drawn for the first time later.
                    alpha = leaf.seen.value.coerceAtLeast(BARELY)
                    compositingStrategy = if (flat(leaf.page)) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
                    val left = if (reduced) 0f else 1f - leaf.come.value
                    translationX = leaf.way.x * left
                    translationY = leaf.way.y * left
                    if (!reduced && grow != 1f) {
                        scaleX = 1f - (1f - grow) * left
                        scaleY = scaleX
                    }
                },
            ) {
                FocusArea(active = leaf.isStaying && isTarget) {
                    val behind = LocalSettled.current
                    val settled = remember(leaf, behind) { { behind() && leaf.isStaying && leaf.seen.value == 1f && leaf.come.value == 1f } }
                    CursorLayer(visibility = { leaf.seen.value }) {
                        CompositionLocalProvider(LocalSettled provides settled) { if (!over) content(leaf.page) else {
                            val around = LocalCovered.current
                            val covered = remember(leaf, around) { { maxOf(around(), if (leaf.isStaying) 0f else leaves.maxOf { if (it === leaf) 0f else it.seen.value }) } }
                            CompositionLocalProvider(LocalCovered provides covered) { content(leaf.page) }
                        } }
                    }
                }
            }
        }
    }
}

/**
 * How far something else has come over this page, from 0 to 1. What stands out on a page leaves by it, so that
 * it is never seen through what comes next. To be read while drawing.
 */
internal val LocalCovered = staticCompositionLocalOf { { 0f } }

/** Which way the player is going: 1 to the right, -1 to the left. What comes, comes from there. */
internal val LocalTravel = staticCompositionLocalOf { { 1 } }

/** Too faint to see, and still drawn: a page at this strength is ready before it shows. */
internal const val BARELY = 1 / 250f
