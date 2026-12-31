package dev.cordless.loft.ui.screens.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/** One box of the backdrop that takes on a colour. [row] and [column] count from the middle of the screen. */
private class Crate(val row: Int, val column: Int, val hue: Int)

private val Crates = listOf(
    Crate(-2, -1, 3), Crate(-1, 1, 0), Crate(0, -3, 0), Crate(-1, -3, 5), Crate(1, 1, 4), Crate(0, 2, 1), Crate(1, -2, 2),
)

/** The four strokes of the wordmark, letter by letter: the same drawing as drawable/loft_wordmark. */
private val Letters = listOf(
    "M58,46 L58,196",
    "M101,152 a45,45 0 1,0 90,0 a45,45 0 1,0 -90,0",
    "M260,196 L260,84 A36,36 0 0,1 296,48 L298,48 M214,116 L392,116",
    "M346,66 L346,158 A38,38 0 0,0 384,196 L388,196",
)
private const val CRATE_TURN = -14f
private val CrateSize = 128.dp
private val CrateGap = 20.dp
private const val WORD_WIDTH = 372f
private const val WORD_HEIGHT = 195f
private const val WORD_LEFT = 39f
private const val WORD_TOP = 24f
private const val WORD_STROKE = 38f
private const val LONGEST_FRAME = 34L

/**
 * The first thing anyone sees of Loft. Boxes of the backdrop slide along their rows into place, then the
 * wordmark lands in front of them letter by letter. Nothing waits for it: any press simply goes on.
 */
@Composable
internal fun WelcomeStage(plays: Boolean, onPlayed: () -> Unit) {
    val reduced = Loft.reduceMotion
    val single = LocalSingleScreen.current
    var time by remember { mutableFloatStateOf(if (plays) 0f else 1f) }
    LaunchedEffect(Unit) {
        val lasts = if (reduced) Motion.BASE else Motion.INTRO
        var before = withFrameMillis { it }
        while (time < 1f) {
            // The app is still starting up. A slow frame makes this wait instead of skipping a letter.
            withFrameMillis { now ->
                time = (time + (now - before).coerceAtMost(LONGEST_FRAME).toFloat() / lasts).coerceAtMost(1f)
                before = now
            }
        }
        onPlayed()
    }
    // How far a part of the show has come. With Reduce motion everything simply fades in together.
    fun part(from: Float, to: Float) = if (reduced) 1f else Motion.Decelerate.transform(((time - from) / (to - from)).coerceIn(0f, 1f))
    val fade = Modifier.graphicsLayer { alpha = if (reduced) time else 1f }

    Box(Modifier.fillMaxSize().then(fade)) {
        if (!single) Crates { place -> part(place * 0.045f, 0.52f + place * 0.045f) }
        Column(
            Modifier.fillMaxSize().padding(LocalStageInsets.current),
            Arrangement.spacedBy(if (single) Space.x2 else Space.x6, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            Wordmark(single) { letter -> part(0.34f + letter * 0.09f, 0.7f + letter * 0.09f) }
            LoftText(
                stringResource(R.string.setup_welcome_line), if (single) Loft.type.headline else Loft.type.title,
                Modifier.graphicsLayer { alpha = part(0.72f, 1f) }, Loft.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun Crates(shown: (Int) -> Float) {
    val colors = Loft.colors
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val box = CrateSize.toPx()
            val pitch = box + CrateGap.toPx()
            val corner = CornerRadius(Radius.lg.toPx())
            val line = Size.frame.toPx()
            val middle = Offset(size.width / 2, size.height / 2)
            onDrawBehind {
                rotate(CRATE_TURN) {
                    Crates.forEachIndexed { order, crate ->
                        val hue = SystemHues[crate.hue]
                        val p = shown(order)
                        if (p <= 0f) return@forEachIndexed
                        val shift = if (crate.row % 2 == 0) 0f else pitch / 2
                        val side = if (crate.column < 0) -1 else 1
                        val at = Offset(middle.x + crate.column * pitch + shift + side * (1f - p) * size.width * 0.7f, middle.y + crate.row * pitch)
                        val (top, low) = colors.plateOf(hue)
                        drawRoundRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(top, low), at.y, at.y + box), at, androidx.compose.ui.geometry.Size(box, box), corner)
                        drawRoundRect(
                            colors.pieceTop, Offset(at.x + line / 2, at.y + line / 2), androidx.compose.ui.geometry.Size(box - line, box - line),
                            corner, style = Stroke(line),
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun Wordmark(single: Boolean, landed: (Int) -> Float) {
    val ink = Loft.colors.textPrimary
    val letters = remember { Letters.map { PathParser().parsePathString(it).toPath() } }
    val wide = if (single) 120.dp else 348.dp
    Box(
        Modifier.size(wide, wide * (WORD_HEIGHT / WORD_WIDTH)).drawWithCache {
            val grow = size.width / WORD_WIDTH
            val stroke = Stroke(WORD_STROKE, cap = StrokeCap.Round, join = StrokeJoin.Round)
            onDrawBehind {
                scale(grow, grow, Offset.Zero) {
                    letters.forEachIndexed { place, letter ->
                        val p = landed(place)
                        if (p > 0f) {
                            translate(-WORD_LEFT, -WORD_TOP - (1f - p) * WORD_HEIGHT * 0.6f) {
                                drawPath(letter, ink, alpha = (p * 2.5f).coerceAtMost(1f), style = stroke)
                            }
                        }
                    }
                }
            }
        },
    )
}
