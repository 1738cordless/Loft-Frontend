package dev.cordless.loft.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.BarKind
import dev.cordless.loft.core.settings.GroundFill
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.asPlate
import dev.cordless.loft.ui.theme.glaze
import kotlin.math.abs

/** Everything drawn large in Loft leans the same way. */
const val SCENE_LEAN = -14f

/** Where the subject of a scene stands, as a share of its width and height. */
private const val SUBJECT_X = 0.73f

/** On a shared screen the clock hangs into the right end of the low stage, so the subject stands beside it. */
private const val SUBJECT_X_SINGLE = 0.6f
private const val SUBJECT_Y = 0.5f
private const val SUBJECT_Y_SINGLE = 0.57f

/** The same as a share of the height: a little lower where the clock hangs into the scene. */
internal val subjectY: Float @Composable @ReadOnlyComposable get() = if (LocalSingleScreen.current) SUBJECT_Y_SINGLE else SUBJECT_Y

/** Where the subject stands on this screen, as a share of the width. */
internal val subjectX: Float @Composable @ReadOnlyComposable get() =
    if (LocalSceneTurned.current) 1f - SUBJECT_X else if (LocalSingleScreen.current) SUBJECT_X_SINGLE else SUBJECT_X

/** True where a scene is seen in a mirror: the console on the left, and the quiet side for words on the right. */
internal val LocalSceneTurned = staticCompositionLocalOf { false }

/** How much of a scene runs on behind the cards of a shared screen. Its subject stands above that. */
internal val LocalSceneFoot = staticCompositionLocalOf { 0.dp }

/**
 * What everything on a screen stands on: the theme's ground with what lives on it and its print, or the player's own
 * picture or film.
 * [isTop] is the screen above the hinge, where the light comes from below.
 */
@Composable
internal fun Ground(isTop: Boolean, modifier: Modifier = Modifier) {
    val colors = Loft.colors
    val recipe = Loft.recipe
    val picture = recipe.pictureOn(isTop)
    Box(
        modifier.fillMaxSize().clipToBounds().drawWithCache {
            val sky = if (isTop) listOf(colors.skyFar, colors.skyNear) else listOf(colors.skyNear, colors.skyFar)
            val base = if (recipe.fill == GroundFill.Calm) Brush.verticalGradient(sky) else Brush.linearGradient(sky, Offset.Zero, Offset(size.width, size.height))
            onDrawBehind { drawRect(base) }
        },
    ) {
        if (picture == null) {
            Living(recipe, isTop)
            return@Box Printed(recipe, colors.dots)
        }
        OwnGround(picture, recipe.pictureFitOn(isTop), recipe.blurOn(isTop), Modifier.fillMaxSize())
        val dim = wallpaperDim(recipe.dimOn(isTop))
        if (dim > 0f) {
            val veil = if (colors.isLight) Color.White else Color.Black
            Box(Modifier.fillMaxSize().drawBehind { drawRect(veil, alpha = dim) })
        }
    }
}

/** No veil at zero. Keep the strongest shade, with finer control close to the original picture. */
internal fun wallpaperDim(step: Int): Float {
    val amount = step.coerceIn(0, ThemeRecipe.STEPS).toFloat() / ThemeRecipe.STEPS
    return 0.88f * amount * amount
}

/** The print of the ground, on a sheet a little larger than the screen so it can move without ever showing an edge. */
@Composable
private fun Printed(recipe: ThemeRecipe, ink: Color) {
    val moves = recipe.drifts && recipe.pattern != GroundPattern.None && LocalDrift.current && !Loft.reduceMotion
    val extra = Print.pitchOf(recipe.pattern, recipe.patternSize)
    val along = drifted(moves, extra.width)
    Box(
        Modifier.fillMaxSize().layout { sheet, room ->
            val placed = sheet.measure(Constraints.fixed(room.maxWidth + extra.width.roundToPx() + 1, room.maxHeight + extra.height.roundToPx() + 1))
            layout(room.maxWidth, room.maxHeight) {
                placed.placeWithLayer(-extra.width.roundToPx() - 1, 0) {
                    translationX = extra.width.toPx() * along()
                    translationY = -extra.height.toPx() * along()
                }
            }
        }.drawWithCache {
            val print = with(Print) { printOf(recipe.pattern, ink, recipe.patternSize) }
            onDrawBehind { print?.let { drawRect(it) } }
        },
    )
}

/**
 * The poster behind anything that has no picture of its own, cut like one of Loft's cards: words stand on the
 * quiet side, and its subject on a [band] in the accent that leans across the other. Without a band there is
 * only the cut corner, for a page that uses its whole width.
 */
@Composable
fun Scene(hue: Color, modifier: Modifier = Modifier, band: Boolean = true, subject: (@Composable () -> Unit)? = null) {
    val colors = Loft.colors
    val kind = Loft.recipe.scene
    val isBare = Loft.recipe.bars == BarKind.Bare
    val isTurned = LocalSceneTurned.current
    val x = if (isTurned) 1f - subjectX else subjectX
    val subjectShare = subjectY
    val foot = LocalSceneFoot.current
    Box(modifier.fillMaxSize().clipToBounds()) {
        if (LocalIsLowest.current) HidesGround()
        Ground(isTop = true)
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val (near, far) = colors.sceneOf(hue)
                val tall = size.height - foot.toPx()
                val y = subjectShare * tall / size.height
                val cut = sceneCut(kind, size, x, y, band, LINE.toPx())
                val middle = Offset(size.width * x, size.height * y)
                val face = cut?.face?.getBounds()?.intersect(Rect(Offset.Zero, size))
                val fill = Brush.linearGradient(listOf(near, far), face?.bottomLeft ?: Offset.Zero, face?.topRight ?: Offset(size.width, 0f))
                val print = with(Print) { printOf(GroundPattern.Stripes, Color.White.copy(alpha = 0.09f)) }
                val light = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.26f), Color.Transparent), middle, tall * 0.7f)
                // Without a face of its own the subject still stands in the light of its colour.
                val glow = Brush.radialGradient(listOf(far.copy(alpha = if (colors.isLight) 0.3f else 0.5f), far.copy(alpha = 0f)), middle, tall * 0.62f)
                // Words without a bar need quiet ground, so there the face ends before the lines they stand on.
                val quiet = if (isBare && band) QUIET.toPx() else 0f
                onDrawBehind { scale(if (isTurned) -1f else 1f, 1f) {
                    if (cut == null) {
                        if (band) drawRect(glow)
                        return@scale
                    }
                    clipRect(top = quiet, bottom = size.height - quiet) {
                        drawPath(cut.face, fill)
                        print?.let { drawPath(cut.face, it) }
                        if (band) drawPath(cut.face, light)
                        for ((line, width) in cut.lines) drawPath(line, fill, style = Stroke(width))
                    }
                } }
            },
        ) { Box(Modifier.fillMaxSize().padding(bottom = foot)) { subject?.invoke() } }
    }
}

/** How much of the width words may take beside the subject before they would run onto its band. */
internal val calmWidth: Float @Composable @ReadOnlyComposable get() {
    if (LocalSingleScreen.current) return 0.3f
    // After swapping, the stage is on the squarer screen, where the leaning band reaches further under the words.
    val screen = LocalWindowInfo.current.containerSize
    return if (screen.width < screen.height * 1.5f) 0.35f else 0.43f
}

private val LINE = 4.dp

/** The strip of quiet ground along both edges when the bars have no panel. */
private val QUIET = 60.dp

/** A console, or the mark of a platform without one, standing in the light of its scene. */
@Composable
fun ConsoleScene(hue: Color, console: Console?, icon: Int, modifier: Modifier = Modifier) = Scene(hue, modifier) {
    val at = subjectX
    val down = subjectY
    val reduced = Loft.reduceMotion
    val come = remember { Animatable(if (reduced) 1f else 0f) }
    val covered = LocalCovered.current
    val travel = LocalTravel.current
    // It may turn round before the next one comes, so each way in is remembered on its own.
    val from = remember { travel() }
    LaunchedEffect(Unit) { come.animateTo(1f, Motion.settle(reduced)) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // On a low strip above the shelf it may run off the edge a little rather than turn into a toy.
        val side = minOf(maxHeight * 1.04f, maxWidth * 0.52f)
        // The clock hangs into such a strip, so the console stands beside it.
        val clear = if (maxWidth > maxHeight * LOW_STRIP && at > 0.5f) at - 0.05f else at
        Box(
            Modifier.offset(maxWidth * clear - side / 2, maxHeight * down - side / 2).requiredSize(side).graphicsLayer {
                // It makes way for the next one before that can be seen, and goes on in the same direction.
                val gone = (covered() * 4f).coerceIn(0f, 1f)
                val away = (1f - come.value) * from - if (reduced) 0f else gone * travel()
                translationX = away * Space.x12.toPx() * 1.6f
                rotationZ = away * 9f
                scaleX = 1f - abs(away) * 0.12f
                scaleY = scaleX
                alpha = (come.value * 2.2f).coerceIn(0f, 1f) * (1f - gone)
            },
            Alignment.Center,
        ) {
            if (console != null) StageConsole(console, hue, Modifier.fillMaxSize())
            else StageMark(icon, hue, side * 0.5f, Modifier.graphicsLayer { rotationZ = SCENE_LEAN / 2 })
        }
    }
}

/** How many times wider than high a stage is when it counts as a strip. */
private const val LOW_STRIP = 3f

/** A scene behind a page of its own. It flows into the next colour. */
@Composable
fun OnScene(hue: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) = Box(modifier) {
    Crossfade(hue.takeIf { Loft.colors.icons == IconKind.Colour } ?: Loft.colors.accent, Modifier.fillMaxSize(), Motion.base(), "scene") { Scene(it, band = false) }
    content()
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
            StageConsole(
                console, hue,
                Modifier.offset(maxWidth * (stand.x + shift) - side / 2, maxHeight * stand.y - side / 2).requiredSize(side).graphicsLayer {
                    val away = 1f - come.value
                    translationX = away * Space.x12.toPx() * (1f + place)
                    rotationZ = stand.lean + away * 9f
                    alpha = (come.value * 2.2f).coerceIn(0f, 1f)
                },
            )
        }
    }
}

private class Stand(val x: Float, val y: Float, val size: Float, val lean: Float)

private val Standing = listOf(Stand(0.71f, 0.66f, 0.64f, 0f), Stand(0.88f, 0.44f, 0.52f, 6f), Stand(0.54f, 0.36f, 0.46f, -8f))
