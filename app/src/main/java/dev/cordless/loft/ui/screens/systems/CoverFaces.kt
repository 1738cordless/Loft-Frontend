package dev.cordless.loft.ui.screens.systems

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.theme.KuroColors
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.ShiroColors
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.roundToInt

/** Paper for a platform without art: nearly white, or nearly black, with a breath of its colour. */
internal fun facePaper(hue: Color, dark: Boolean): Color =
    if (dark) lerp(KuroColors.bgBase, hue, 0.2f) else lerp(ShiroColors.bgRaised, hue, 0.11f)

/** The large mark printed on that paper. Just strong enough to be seen, never to be read. */
internal fun patternInk(hue: Color, dark: Boolean): Color = lerp(facePaper(hue, dark), hue, if (dark) 0.14f else 0.12f)

/** [hue] itself where it can be told apart from [paper], and a deeper or paler one where it can't. */
internal fun inkOn(paper: Color, hue: Color, least: Float): Color {
    val towards = if (paper.luminance() > 0.4f) Color.Black else Color.White
    var ink = hue
    while (contrast(ink, paper) < least) ink = lerp(ink, towards, 0.06f)
    return ink
}

internal fun contrast(a: Color, b: Color): Float {
    val high = maxOf(a.luminance(), b.luminance())
    val low = minOf(a.luminance(), b.luminance())
    return (high + 0.05f) / (low + 0.05f)
}

/** What a mark, and what words need to stand out from what is behind them. */
internal const val MARK_CONTRAST = 3f
internal const val WORD_CONTRAST = 4.5f

/** The line around real art: the colour of its platform, stepped back so the art stays in front. */
internal fun artEdge(hue: Color, colors: LoftColors): Color =
    if (colors.isLight) lerp(hue, Color.White, 0.5f) else lerp(hue, Color.Black, 0.45f)

/** The line around a drawn face: clearly the platform's colour, but quieter than the outline of the cursor. */
internal fun faceEdge(hue: Color, colors: LoftColors): Color = lerp(hue, facePaper(hue, !colors.isLight), if (colors.isLight) 0.28f else 0.4f)

/** A clean line just inside the edge, drawn over whatever fills the tile. */
internal fun Modifier.tileEdge(color: Color, radius: Dp, width: Dp = Size.rim): Modifier = drawWithContent {
    drawContent()
    val line = width.toPx()
    drawRoundRect(
        color, Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
        CornerRadius((radius.toPx() - line / 2).coerceAtLeast(0f)), Stroke(line),
    )
}

/** Always the same number for the same platform, so its pattern never changes. */
internal fun seedOf(systemId: String): Int = systemId.sumOf { it.code }

/**
 * One mark, printed far too large and running off the edge. [seed] picks where it lies and how it is
 * turned, so two platforms with the same mark still have a picture of their own. With an [icon] the
 * print is shared between tiles, which is what a shelf of them wants.
 */
internal fun DrawScope.markPattern(mark: Painter, ink: Color, seed: Int, icon: Int? = null) = clipRect {
    val long = size.minDimension
    fun stamp(share: Float, x: Float, y: Float, turn: Float) {
        val side = long * share
        val at = Offset(size.width * x, size.height * y)
        rotate(turn, at) {
            translate(at.x - side / 2, at.y - side / 2) {
                if (icon == null) {
                    with(mark) { draw(androidx.compose.ui.geometry.Size(side, side), colorFilter = ColorFilter.tint(ink)) }
                } else {
                    drawImage(with(MarkPrints) { printOf(icon, mark, side.roundToInt().coerceAtLeast(1)) }, colorFilter = ColorFilter.tint(ink))
                }
            }
        }
    }
    when (seed % 4) {
        0 -> stamp(1.3f, 0.86f, 0.86f, -14f)
        1 -> stamp(1.3f, 0.12f, 0.16f, 18f)
        2 -> {
            stamp(0.95f, 0.02f, 0.94f, 22f)
            stamp(0.95f, 0.98f, 0.06f, 22f)
        }
        else -> stamp(1.25f, 0.92f, 0.12f, 26f)
    }
}

/** A platform without art: its mark in its own colour, on paper that carries the same mark very large. */
@Composable
internal fun PlatformFace(name: String, seed: Int, hue: Color, @DrawableRes icon: Int, size: DpSize) {
    val dark = !Loft.colors.isLight
    val paper = facePaper(hue, dark)
    val pattern = patternInk(hue, dark)
    val print = painterResource(icon)
    val small = minOf(size.width, size.height)
    val hasName = small >= NamedFace * LocalDensity.current.fontScale
    Box(Modifier.fillMaxSize().drawBehind { drawRect(paper); markPattern(print, pattern, seed, icon) }) {
        LoftIcon(
            icon, Modifier.align(Alignment.Center).padding(bottom = if (hasName) small * 0.1f else 0.dp),
            size = small * if (hasName) 0.5f else 0.56f, tint = remember(paper, hue) { inkOn(paper, hue, MARK_CONTRAST) },
        )
        if (hasName) {
            val inset = if (small >= RoomyFace) Space.x3 else Space.x2
            val type = Loft.type
            LoftText(
                name, fittingStyle(name, size.width - inset * 2, if (small >= RoomyFace) type.title else type.label, type.label),
                Modifier.align(Alignment.BottomStart).padding(start = inset, end = inset, bottom = inset - Size.lip * 2),
                color = remember(paper, hue) { inkOn(paper, hue, WORD_CONTRAST) },
            )
        }
    }
}

private val NamedFace = 76.dp
private val RoomyFace = 128.dp
private val LargeFace = 176.dp

/** A game without art: the front of a plain box, with its title set like one. */
@Composable
internal fun GameFace(title: String, shortName: String, hue: Color, @DrawableRes icon: Int, size: DpSize) {
    val dark = !Loft.colors.isLight
    val paper = facePaper(hue, dark)
    val pattern = patternInk(hue, dark)
    val ink = remember(paper, hue) { inkOn(paper, hue, WORD_CONTRAST) }
    val print = painterResource(icon)
    val scale = LocalDensity.current.fontScale
    val type = Loft.type
    // Always the lower corner here: the title has the top.
    Box(Modifier.fillMaxSize().drawBehind { drawRect(paper); markPattern(print, pattern, 0, icon) }) {
        if (size.width < WordedBox * scale || size.height < WordedBox * scale) {
            val mark = shortMark(title)
            LoftText(
                mark, fittingStyle(mark, size.width - Space.x3, type.title, type.headline, type.label),
                Modifier.align(Alignment.Center), color = ink,
            )
            return@Box
        }
        val inset = if (size.width >= RoomyFace) Space.x3 else Space.x2 + Size.lip
        val foot = with(LocalDensity.current) { type.label.lineHeight.toDp() }
        val room = DpSize(size.width - inset * 2, size.height - inset * 2 - foot - Space.x1)
        Column(Modifier.fillMaxSize().padding(inset), Arrangement.SpaceBetween) {
            val small = minOf(size.width, size.height)
            // On a narrow cover every title has the same size: next to each other, several sizes look like a mistake.
            val isNarrow = small < NarrowFace * scale
            val styles = remember(type, isNarrow, small >= RoomyFace, small >= LargeFace) {
                if (isNarrow) listOf(type.label) else listOfNotNull(
                    type.display.takeIf { small >= LargeFace }, type.title.takeIf { small >= RoomyFace },
                    type.headline, type.body, type.label,
                )
            }
            val style = fittingBlock(title, room, styles)
            LoftText(style.text, style.style, maxLines = style.lines, color = Loft.colors.textPrimary)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x1), Alignment.CenterVertically) {
                LoftIcon(icon, size = Size.iconXs, tint = ink)
                if (shortName.isNotEmpty()) LoftText(shortName, type.label, color = ink)
            }
        }
    }
}

private val WordedBox = 72.dp
private val NarrowFace = 100.dp
