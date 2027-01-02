package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.cordless.loft.R
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.ui.components.PictureContent
import dev.cordless.loft.ui.theme.lightFor
import dev.cordless.loft.loft
import dev.cordless.loft.ui.components.AppPicture
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.innerRadius
import dev.cordless.loft.ui.components.rimOf
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.widgets.CornerMark
import dev.cordless.loft.ui.screens.home.widgets.GlazeBlock
import dev.cordless.loft.ui.screens.home.widgets.PictureStore
import dev.cordless.loft.ui.screens.home.widgets.PictureView
import dev.cordless.loft.ui.screens.home.widgets.rememberPicture
import dev.cordless.loft.ui.theme.Cut
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.SystemHues

internal fun hueAt(index: Int): Color = SystemHues[index % SystemHues.size]

/** What an open system lays its games on: the theme's own paper with a breath of the system's colour. */
internal fun paperFor(hue: Color, colors: LoftColors) = lerp(colors.skyNear, hue, 0.1f)

/** The corner of a platform's card, always the same share of its side. */
internal fun cardRadius(side: Dp): Dp = (side * 0.065f * Cut.corners).coerceAtMost(side * 0.3f)

/** Small covers get the small corner, so the rounding never eats the words. */
internal fun coverRadius(size: DpSize): Dp = if (minOf(size.width, size.height) < 80.dp) Radius.sm else Radius.md

/** Everything about a cover that the player can change. */
internal data class SystemDress(val hue: Color, val mark: SystemMark, val picture: String? = null, val logoCards: Boolean = true)

/** Where the player's own covers are kept. */
internal val LocalCoverPictures = staticCompositionLocalOf<PictureStore?> { null }

internal val SystemMark.icon
    get() = when (this) {
        SystemMark.Controller -> R.drawable.ic_controller
        SystemMark.Disc -> R.drawable.ic_disc
        SystemMark.Handheld -> R.drawable.ic_handheld
        SystemMark.Star -> R.drawable.ic_star
        SystemMark.Clock -> R.drawable.ic_clock
        SystemMark.Shelf -> R.drawable.ic_shelf
    }

internal val CardMarks = listOf(MediaKind.Logo, MediaKind.Icon)

/** A platform, filled to the edge: the player's own picture, else downloaded art, else Loft's drawn face. */
@Composable
internal fun SystemCover(system: SystemDef, dress: SystemDress, size: DpSize, modifier: Modifier = Modifier) {
    val pictures = LocalCoverPictures.current
    Box(modifier.size(size).clip(RoundedCornerShape(cardRadius(minOf(size.width, size.height))))) {
        val waiting = Loft.colors.plateOf(dress.hue).second
        if (dress.picture != null && pictures != null) {
            OwnPicture(pictures, dress.picture, size, waiting)
        } else {
            val id = platformArtId(system.id)
            ArtPicture(rememberArt(id, PlatformArt), waiting, Modifier.fillMaxSize()) {
                val fallback = @Composable { PlatformFace(system.shortName, dress.hue, dress.mark.icon, consoleOf(system.id), size) }
                val marks = if (dress.logoCards) rememberArt(id, CardMarks) else emptyList()
                val mark = marks.firstOrNull()
                if (mark == null) fallback() else {
                    val light = lightFor(mark.brightness) ?: Loft.colors.paleCards
                    val paper = lerp(if (light) Color.White else Color.Black, dress.hue, 0.12f)
                    Box(Modifier.fillMaxSize().background(paper), Alignment.Center) {
                        // Reuse the shelf's index instead of collecting the whole cache again for each card.
                        Box(Modifier.fillMaxSize(0.8f), Alignment.Center) {
                            PictureContent(rememberMediaCache(), marks, face = fallback) { _, request, failed ->
                                AsyncImage(request, contentDescription = null, modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit, onError = { failed() })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** A game's real box, or a plain one with its title on it. */
@Composable
internal fun GameCover(
    game: Game,
    shortName: String,
    hue: Color,
    size: DpSize,
    modifier: Modifier = Modifier,
    mark: SystemMark = SystemMark.Controller,
    /** True on a shelf whose cards all have one shape, where art of another shape stands whole on its card. */
    isWhole: Boolean = false,
) {
    val art = rememberArt(game.id, GameArt)
    val app = LocalContext.current.loft.library.appOf(game.id)
    FilledTile(size, modifier) {
        ArtPicture(art, Loft.colors.plateOf(hue).second, Modifier.fillMaxSize(), card = if (isWhole) size.width / size.height else null) {
            // An app looks like itself until the player gives it a cover.
            val face = @Composable { GameFace(game.title, shortName, hue, mark.icon, consoleOf(game.systemId), size) }
            if (app == null) face() else AppPicture(app, face)
        }
    }
}

/** The same box without words, for rows that already carry the title beside it. */
@Composable
internal fun BlankGameCover(hue: Color, size: DpSize, modifier: Modifier = Modifier) = FilledTile(size, modifier) {
    GlazeBlock(hue, words = false) { RaisedMark(R.drawable.ic_controller, minOf(size.width, size.height) * 0.56f, Modifier.align(Alignment.Center)) }
}

/** Only cut to shape: the tile it lies in brings the frame. */
@Composable
private fun FilledTile(size: DpSize, modifier: Modifier, radius: Dp = coverRadius(size), content: @Composable () -> Unit) =
    Box(modifier.size(size).clip(RoundedCornerShape(innerRadius(radius, Size.frame)))) { content() }

@Composable
private fun OwnPicture(pictures: PictureStore, name: String, size: DpSize, waiting: Color) = key(name) {
    val density = LocalDensity.current
    val loaded = rememberPicture(
        pictures, name, with(density) { size.width.roundToPx() }, with(density) { size.height.roundToPx() }, fill = true,
    ) { }
    Box(Modifier.fillMaxSize().background(waiting)) { PictureView(loaded, playing = false, Modifier.fillMaxSize()) }
}

/** What fits on a cover too small for a title: the number it ends with, or its first letter. */
internal fun shortMark(title: String): String {
    val number = title.trimEnd().takeLastWhile(Char::isDigit)
    if (number.isNotEmpty() && number.length <= 3) return number
    return title.trimStart().take(1).uppercase()
}

/** A small bead in the lower corner of a favourite, because the title of a cover without art has the top. */
@Composable
internal fun BoxScope.FavouriteBadge() =
    CornerMark(R.drawable.ic_star, Alignment.BottomEnd, SystemHues[4], Size.iconSm, stringResource(R.string.systems_favourite))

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

internal class FittedBlock(val text: String, val style: TextStyle, val lines: Int)

/** The largest of [styles] in which the whole [text] fits [room] over a few lines without breaking a word. */
@Composable
internal fun fittingBlock(text: String, room: DpSize, styles: List<TextStyle>, mostLines: Int = Int.MAX_VALUE): FittedBlock {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    return remember(text, room, density, styles, mostLines) {
        val width = with(density) { room.width.roundToPx() }.coerceAtLeast(1)
        val height = with(density) { room.height.toPx() }
        fun linesOf(style: TextStyle) = (height / with(density) { style.lineHeight.toPx() }).toInt().coerceIn(1, mostLines)
        val fits = styles.firstOrNull { style ->
            val laid = measurer.measure(text, style, maxLines = linesOf(style), constraints = Constraints(maxWidth = width))
            !laid.hasVisualOverflow && laid.size.height <= height && laid.multiParagraph.intrinsics.minIntrinsicWidth <= width
            // Even the smallest one breaks a word in two here, so at least it breaks where a reader would.
        } ?: styles.last().copy(hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph)
        val lines = linesOf(fits)
        val shown = wholeWords(text) { !measurer.measure(it, fits, maxLines = lines, constraints = Constraints(maxWidth = width)).hasVisualOverflow }
        FittedBlock(shown, fits, lines)
    }
}

/** As many whole words of [text] as [fits] allows, with an ellipsis when some had to go. */
internal fun wholeWords(text: String, fits: (String) -> Boolean): String {
    if (fits(text)) return text
    val words = text.split(' ')
    for (kept in words.size - 1 downTo 1) {
        val shorter = words.take(kept).joinToString(" ").trimEnd(',', '-', ':', ' ') + "\u2026"
        if (fits(shorter)) return shorter
    }
    return text
}

/** The frame around a platform's card, while the card is Loft's own. */
@Composable
internal fun cardRim(system: SystemDef, dress: SystemDress): Color? {
    if (consoleOf(system.id) == null) return null
    if (dress.picture != null || rememberArt(platformArtId(system.id), PlatformArt).isNotEmpty()) return null
    return rimOf()
}
