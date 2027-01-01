package dev.cordless.loft.ui.components

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import kotlinx.coroutines.delay

/**
 * One thing takes another's place: the old one is gone before the new one arrives, so two titles or
 * two pictures are never on top of each other.
 */
fun takeTurns(grow: Float = 1f): ContentTransform = ContentTransform(
    targetContentEnter = arrive() + scaleIn(tween(Motion.SLOW, Motion.LEAVE, Motion.Decelerate), grow),
    initialContentExit = leave(),
    sizeTransform = null,
)

/** The two halves of taking turns, for changes that also move. Never fade one page over another. */
fun arrive(): EnterTransition = fadeIn(tween(Motion.BASE, Motion.LEAVE, Motion.Standard))
fun leave(): ExitTransition = fadeOut(tween(Motion.LEAVE))

@Composable
fun <T> TakeTurns(
    target: T,
    modifier: Modifier = Modifier,
    alignment: Alignment = Alignment.TopStart,
    grow: Float = 1f,
    /** How far the new one comes from. The old one leaves to the other side. */
    way: () -> Offset = { Offset.Zero },
    contentKey: (T) -> Any? = { it },
    content: @Composable (T) -> Unit,
) = PageTurn(target, modifier, over = false, way, grow, alignment, contentKey, content = content)

/** True for the first moments of whatever remembers it, while its things may still make an entrance. */
@Composable
fun rememberEntrance(isWanted: Boolean = true): Boolean {
    var isEntering by remember { mutableStateOf(isWanted) }
    LaunchedEffect(Unit) {
        delay((Motion.DOMINO_LAST + Motion.SLOW).toLong())
        isEntering = false
    }
    return isEntering
}

/**
 * Lets the things on a page arrive one after another, like dominoes. [order] is the place in line;
 * null means it was not there for the opening and simply appears.
 */
@Composable
fun Modifier.domino(order: Int?): Modifier {
    val reduced = Loft.reduceMotion
    val shown = remember { Animatable(if (order == null || reduced) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (order == null || shown.value == 1f) return@LaunchedEffect
        delay((order * Motion.DOMINO).coerceAtMost(Motion.DOMINO_LAST).toLong())
        shown.animateTo(1f, tween(Motion.SLOW, easing = Motion.Decelerate))
    }
    return graphicsLayer {
        val p = shown.value
        if (p < 1f) {
            alpha = p
            translationY = (1 - p) * Motion.DominoRise.toPx()
            val s = Motion.DOMINO_FROM + (1 - Motion.DOMINO_FROM) * p
            scaleX = s
            scaleY = s
        }
    }
}
