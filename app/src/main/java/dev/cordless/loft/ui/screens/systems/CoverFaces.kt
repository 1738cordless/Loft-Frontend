package dev.cordless.loft.ui.screens.systems

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.components.Bundled
import dev.cordless.loft.ui.components.Console
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.screens.home.widgets.GlazeBlock
import dev.cordless.loft.ui.theme.KuroColors
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.ShiroColors
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Paper for a platform without art: nearly white, or nearly black, with a breath of its colour. */
internal fun facePaper(hue: Color, dark: Boolean): Color =
    if (dark) lerp(KuroColors.bgBase, hue, 0.2f) else lerp(ShiroColors.bgRaised, hue, 0.11f)

internal fun contrast(a: Color, b: Color): Float {
    val high = maxOf(a.luminance(), b.luminance())
    val low = minOf(a.luminance(), b.luminance())
    return (high + 0.05f) / (low + 0.05f)
}

/** What a mark, and what words need to stand out from what is behind them. */
internal const val MARK_CONTRAST = 3f
internal const val WORD_CONTRAST = 4.5f

/** A platform without art: its console standing in a well of its colour, or its mark and short name. */
@Composable
internal fun PlatformFace(name: String, hue: Color, @DrawableRes icon: Int, console: Console?, size: DpSize) {
    val small = minOf(size.width, size.height)
    if (console != null) {
        return GlazeBlock(hue, words = false) { Bundled(console.tile, Modifier.align(Alignment.Center).size(small * 0.98f)) }
    }
    val hasName = small >= NamedFace * LocalDensity.current.fontScale
    GlazeBlock(hue, words = hasName) {
        RaisedMark(icon, small * if (hasName) 0.44f else 0.56f, Modifier.align(Alignment.Center).padding(bottom = if (hasName) small * 0.16f else 0.dp))
        if (hasName) {
            val type = Loft.type
            LoftText(
                name, fittingStyle(name, size.width - Space.x4, if (small >= RoomyFace) type.title else type.label, type.label),
                Modifier.align(Alignment.BottomCenter).padding(bottom = small * 0.07f),
            )
        }
    }
}

private val NamedFace = 60.dp
private val RoomyFace = 128.dp
private val LargeFace = 176.dp

/** A game without art: the front of a plain box, with its title set like one and the console it runs on. */
@Composable
internal fun GameFace(title: String, shortName: String, hue: Color, @DrawableRes icon: Int, console: Console?, size: DpSize) {
    val scale = LocalDensity.current.fontScale
    val type = Loft.type
    val small = minOf(size.width, size.height)
    val hasWords = size.width >= WordedBox * scale && size.height >= WordedBox * scale
    GlazeBlock(hue, lit = hasWords) {
        if (!hasWords) {
            val mark = shortMark(title)
            LoftText(mark, fittingStyle(mark, size.width - Space.x3, type.title, type.headline, type.label), Modifier.align(Alignment.Center))
            return@GlazeBlock
        }
        val inset = if (size.width >= RoomyFace) Space.x3 else Space.x2 + Size.lip
        // The console stands on the lower edge, large enough to be the picture on the box.
        val stand = minOf(size.width * 0.92f, size.height * if (size.width > size.height * WIDE_BOX) 0.84f else 0.62f)
        if (console != null) Bundled(console.tile, Modifier.align(Alignment.BottomEnd).offset(stand * 0.04f, stand * 0.07f).size(stand))
        else RaisedMark(icon, stand * 0.56f, Modifier.align(Alignment.BottomEnd).padding(inset))
        val room = DpSize(size.width - inset * 2, (size.height - stand * 0.75f - inset).coerceAtLeast(Space.x6))
        // On a narrow cover every title has the same size: next to each other, several sizes look like a mistake.
        val isNarrow = small < NarrowFace * scale
        val styles = remember(type, isNarrow, small >= RoomyFace, small >= LargeFace) {
            if (isNarrow) listOf(type.label) else listOfNotNull(
                type.display.takeIf { small >= LargeFace }, type.title.takeIf { small >= RoomyFace },
                type.headline, type.body, type.label,
            )
        }
        val style = fittingBlock(title, room, styles)
        LoftText(style.text, style.style, Modifier.padding(inset), maxLines = style.lines)
        if (console == null && shortName.isNotEmpty() && small >= RoomyFace) LoftText(shortName, type.label, Modifier.align(Alignment.BottomStart).padding(inset))
    }
}

private val WordedBox = 72.dp

/** On a box this much wider than high the console stands beside the end of the title, not below it. */
private const val WIDE_BOX = 1.15f
private val NarrowFace = 100.dp
