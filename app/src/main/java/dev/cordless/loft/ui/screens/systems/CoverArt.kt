package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.TitleCard
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/** The two inks and the paper of a system's cover. */
internal data class CoverInks(val hue: Color, val ground: Color, val soft: Color)

internal fun hueAt(index: Int): Color = SystemHues[index % SystemHues.size]

/** The paper stays dark enough for white words to read on every hue. */
internal fun inksFor(hue: Color, colors: LoftColors) =
    CoverInks(hue, ground = lerp(colors.bgRaised, hue, 0.2f), soft = lerp(colors.bgRaised, hue, 0.46f))

/** Small covers get the small corner, so the rounding never eats the words. */
internal fun coverRadius(size: DpSize): Dp = if (minOf(size.width, size.height) < 80.dp) Radius.sm else Radius.md

/**
 * A system's cover: its pattern above, its short name large, its full name small. As the cover
 * shrinks it lets go of the full name first and then of the pattern's share of the height.
 */
@Composable
internal fun SystemCover(system: SystemDef, lookIndex: Int, size: DpSize, modifier: Modifier = Modifier) {
    val colors = Loft.colors
    val type = Loft.type
    val inks = remember(lookIndex, colors) { inksFor(hueAt(lookIndex), colors) }
    val motif = Motif.at(lookIndex)
    val shape = RoundedCornerShape(coverRadius(size))
    val fontScale = LocalDensity.current.fontScale
    val showsFullName = size.width >= 120.dp * fontScale && size.height >= 160.dp * fontScale
    val padding = when {
        size.width >= 120.dp -> Space.x3
        size.width >= 72.dp -> Space.x2
        else -> Space.x1
    }
    Column(modifier.size(size).clip(shape).background(inks.ground).border(Size.hairline, colors.line, shape)) {
        Box(Modifier.fillMaxWidth().weight(1f).drawBehind { motif.draw(this, inks.hue, inks.soft) })
        Column(Modifier.fillMaxWidth().padding(horizontal = padding, vertical = minOf(padding, Space.x2))) {
            LoftText(
                system.shortName,
                fittingStyle(system.shortName, size.width - padding * 2, type.display, type.title, type.headline, type.label),
            )
            if (showsFullName) LoftText(system.name, type.label, color = colors.textSecondary, maxLines = 3)
        }
    }
}

/** A game without art yet: a plain title card in the shape its real box would have. */
@Composable
internal fun GameCover(title: String, shortName: String, hue: Color, size: DpSize, modifier: Modifier = Modifier) {
    val fontScale = LocalDensity.current.fontScale
    when {
        size.width >= 112.dp * fontScale && size.height >= 144.dp * fontScale ->
            TitleCard(title, shortName, hue, modifier.size(size), coverRadius(size))
        size.width >= 72.dp * fontScale -> PlainCard(hue, size, modifier, Space.x2) {
            val lines = ((size.height - Space.x2 * 3 - Space.x1) / (18.dp * fontScale)).toInt().coerceIn(1, 3)
            LoftText(title, Loft.type.label, maxLines = lines)
        }
        else -> PlainCard(hue, size, modifier, Space.x1 + Space.x1 / 2) {
            val mark = shortMark(title)
            val room = size.width - Space.x3
            LoftText(mark, fittingStyle(mark, room, Loft.type.title, Loft.type.headline, Loft.type.label))
        }
    }
}

/** The same card without words, for rows that already carry the title beside it. */
@Composable
internal fun BlankGameCover(hue: Color, size: DpSize, modifier: Modifier = Modifier) =
    PlainCard(hue, size, modifier, Space.x1 + Space.x1 / 2) {}

@Composable
private fun PlainCard(hue: Color, size: DpSize, modifier: Modifier, padding: Dp, words: @Composable () -> Unit) {
    val shape = RoundedCornerShape(coverRadius(size))
    Column(
        modifier.size(size).clip(shape).background(Loft.colors.surface).border(Size.hairline, Loft.colors.line, shape)
            .padding(padding),
        Arrangement.SpaceBetween,
    ) {
        Box(Modifier.weight(1f)) { words() }
        Box(
            Modifier.size(Space.x4, Space.x1)
                .drawBehind { drawRoundRect(hue, cornerRadius = CornerRadius(this.size.height / 2)) },
        )
    }
}

/** What fits on a cover too small for a title: the number it ends with, or its first letter. */
internal fun shortMark(title: String): String {
    val number = title.trimEnd().takeLastWhile(Char::isDigit)
    if (number.isNotEmpty() && number.length <= 3) return number
    return title.trimStart().take(1).uppercase()
}

/** The one badge a cover may carry. */
@Composable
internal fun BoxScope.FavouriteBadge() {
    val scrim = Loft.colors.scrim
    Box(
        Modifier.align(Alignment.TopEnd).padding(Space.x1).size(Size.iconMd)
            .drawBehind { drawCircle(scrim, alpha = 0.6f) },
        Alignment.Center,
    ) {
        LoftIcon(
            R.drawable.ic_star, size = Size.iconXs, tint = Loft.colors.accentLamp,
            description = stringResource(R.string.systems_favourite),
        )
    }
}

/** The largest of [styles] in which [text] fits on one line, so names shrink instead of being cut. */
@Composable
internal fun fittingStyle(text: String, width: Dp, vararg styles: TextStyle): TextStyle {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    return remember(text, width, density, styles.first()) {
        val room = with(density) { width.toPx() }
        styles.firstOrNull { measurer.measure(text, it, maxLines = 1, softWrap = false).size.width <= room } ?: styles.last()
    }
}
