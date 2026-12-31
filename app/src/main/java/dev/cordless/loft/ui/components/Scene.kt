package dev.cordless.loft.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.asPlate
import dev.cordless.loft.ui.theme.glaze

/** Everything drawn large in Loft leans the same way. */
const val SCENE_LEAN = -14f

/** Where the subject of a scene stands, as a share of its width and height. */
private const val SUBJECT_X = 0.73f

/** On a shared screen the clock hangs into the right end of the low stage, so the subject stands beside it. */
private const val SUBJECT_X_SINGLE = 0.6f
internal const val SUBJECT_Y = 0.5f

/** Where the subject stands on this screen, as a share of the width. */
internal val subjectX: Float @Composable @ReadOnlyComposable get() = if (LocalSingleScreen.current) SUBJECT_X_SINGLE else SUBJECT_X

/**
 * The poster behind anything that has no picture of its own: one colour with a light standing in it, and
 * Loft's crates one inside the other around that light. It is deep on the side where words stand, so white
 * reads on it in both themes.
 */
@Composable
fun Scene(hue: Color, modifier: Modifier = Modifier, at: Float = subjectX, subject: (@Composable () -> Unit)? = null) {
    val dim = !Loft.colors.isLight
    Box(
        modifier.fillMaxSize().clipToBounds().drawWithCache {
            val (pale, deep) = hue.glaze(dim)
            val solid = hue.asPlate()
            val near = if (dim) lerp(deep, Color(0xFF05060B), 0.62f) else lerp(solid, deep, 0.35f)
            val far = if (dim) lerp(deep, Color(0xFF05060B), 0.2f) else lerp(pale, solid, 0.45f)
            val ground = Brush.linearGradient(listOf(near, far), Offset.Zero, Offset(size.width, size.height * 0.4f))
            val middle = Offset(size.width * at, size.height * SUBJECT_Y)
            val light = Brush.radialGradient(
                listOf(pale.copy(alpha = if (dim) 0.75f else 0.95f), pale.copy(alpha = 0f)), middle, size.height * 0.95f,
            )
            val floor = Brush.verticalGradient(listOf(Color.Transparent, near.copy(alpha = 0.55f)), size.height * 0.55f, size.height)
            val line = Size.edge.toPx()
            onDrawBehind {
                drawRect(ground)
                drawRect(light)
                for (ring in CRATES.indices) {
                    val side = size.height * CRATES[ring]
                    rotate(SCENE_LEAN - ring * 5f, middle) {
                        val corner = Offset(middle.x - side / 2, middle.y - side / 2)
                        val round = CornerRadius(side * 0.2f)
                        drawRoundRect(Color.White, corner, DrawSize(side, side), round, alpha = if (dim) 0.03f else 0.065f)
                        drawRoundRect(Color.White, corner, DrawSize(side, side), round, Stroke(line), alpha = if (dim) 0.07f else 0.14f)
                    }
                }
                drawRect(floor)
            }
        },
    ) { subject?.invoke() }
}

private val CRATES = floatArrayOf(2.5f, 1.86f, 1.32f, 0.88f)

/** A console, or the mark of a platform without one, standing in the light of its scene. */
@Composable
fun ConsoleScene(hue: Color, console: Console?, icon: Int, modifier: Modifier = Modifier, at: Float = subjectX) = Scene(hue, modifier, at) {
    val reduced = Loft.reduceMotion
    val come = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { come.animateTo(1f, Motion.settle(reduced)) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On a low strip above the shelf it may run off the edge a little rather than turn into a toy.
        val side = minOf(maxHeight * 1.04f, maxWidth * 0.52f)
        Box(
            Modifier.offset(maxWidth * at - side / 2, maxHeight * SUBJECT_Y - side / 2).requiredSize(side).graphicsLayer {
                val away = 1f - come.value
                translationX = away * Space.x12.toPx() * 1.6f
                rotationZ = away * 9f
                scaleX = 1f - away * 0.12f
                scaleY = scaleX
                alpha = (come.value * 2.2f).coerceIn(0f, 1f)
            },
            Alignment.Center,
        ) {
            if (console != null) Bundled(console.hero, Modifier.fillMaxSize(), isLarge = true)
            else RaisedMark(icon, side * 0.5f, Modifier.graphicsLayer { rotationZ = SCENE_LEAN / 2 })
        }
    }
}

/** A scene behind a page of its own. It flows into the next colour, and everything on it is white. */
@Composable
fun OnScene(hue: Color, modifier: Modifier = Modifier, at: Float = 0.5f, content: @Composable () -> Unit) = Box(modifier) {
    Crossfade(hue, Modifier.fillMaxSize(), Motion.base(), "scene") { Scene(it, at = at) }
    OnFace { content() }
}

/** Several consoles standing together, the first one in front: what a whole library looks like. */
@Composable
fun ConsoleGroup(hue: Color, consoles: List<Console>, modifier: Modifier = Modifier) = Scene(hue, modifier) {
    val reduced = Loft.reduceMotion
    val come = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { come.animateTo(1f, Motion.settle(reduced)) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val shift = subjectX - SUBJECT_X
        consoles.take(Standing.size).withIndex().reversed().forEach { (place, console) ->
            val stand = Standing[place]
            val side = minOf(maxHeight * 1.04f, maxWidth * 0.52f) * stand.size
            Bundled(
                console.hero,
                Modifier.offset(maxWidth * (stand.x + shift) - side / 2, maxHeight * stand.y - side / 2).requiredSize(side).graphicsLayer {
                    val away = 1f - come.value
                    translationX = away * Space.x12.toPx() * (1f + place)
                    rotationZ = stand.lean + away * 9f
                    alpha = (come.value * 2.2f).coerceIn(0f, 1f)
                },
                isLarge = true,
            )
        }
    }
}

private class Stand(val x: Float, val y: Float, val size: Float, val lean: Float)

private val Standing = listOf(Stand(0.71f, 0.66f, 0.64f, 0f), Stand(0.88f, 0.44f, 0.52f, 6f), Stand(0.54f, 0.36f, 0.46f, -8f))
