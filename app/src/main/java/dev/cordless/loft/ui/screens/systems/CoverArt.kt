package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.puffy
import dev.cordless.loft.ui.screens.home.widgets.PictureStore
import dev.cordless.loft.ui.screens.home.widgets.PictureView
import dev.cordless.loft.ui.screens.home.widgets.rememberPicture
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

internal fun hueAt(index: Int): Color = SystemHues[index % SystemHues.size]

/** What an open system lays its games on: the theme's own paper with a breath of the system's colour. */
internal fun paperFor(hue: Color, colors: LoftColors) = lerp(colors.skyNear, hue, 0.1f)

/** Small covers get the small corner, so the rounding never eats the words. */
internal fun coverRadius(size: DpSize): Dp = if (minOf(size.width, size.height) < 80.dp) Radius.sm else Radius.md

/** Everything about a cover that the player can change. */
internal data class SystemDress(val hue: Color, val mark: SystemMark, val picture: String? = null)

/** Where the player's own covers are kept. */
internal val LocalCoverPictures = staticCompositionLocalOf<PictureStore?> { null }

/**
 * A system's cover: a coloured plate with one white icon, and its short name on a white label
 * below, like the spine card of a real box. The stage says the full name.
 */
@Composable
internal fun SystemCover(system: SystemDef, dress: SystemDress, size: DpSize, modifier: Modifier = Modifier) {
    if (dress.picture != null) {
        SystemLabel(system, dress, size, modifier)
        return
    }
    LibraryPicture(
        platformArtId(system.id), listOf(MediaKind.Cover, MediaKind.Icon),
        modifier.size(size).clip(RoundedCornerShape(coverRadius(size))), ContentScale.Fit,
    ) { SystemLabel(system, dress, size, Modifier) }
}

@Composable
private fun SystemLabel(system: SystemDef, dress: SystemDress, size: DpSize, modifier: Modifier) {
    BoxCard(dress.hue, dress.mark.icon, size, modifier, dress.picture) { room ->
        val type = Loft.type
        LoftText(system.shortName, fittingStyle(system.shortName, room, type.title, type.headline, type.label))
    }
}

internal val SystemMark.icon
    get() = when (this) {
        SystemMark.Controller -> R.drawable.ic_controller
        SystemMark.Disc -> R.drawable.ic_disc
        SystemMark.Handheld -> R.drawable.ic_handheld
    }

/** A game without art yet, in the shape its real box would have. */
@Composable
internal fun GameCover(game: dev.cordless.loft.data.catalog.Game, shortName: String, hue: Color, size: DpSize, modifier: Modifier = Modifier) {
    LibraryPicture(
        game.id, listOf(MediaKind.Cover, MediaKind.Icon, MediaKind.TitleScreen),
        modifier.size(size).clip(RoundedCornerShape(coverRadius(size))), ContentScale.Fit,
    ) { GameLabel(game.title, shortName, hue, size) }
}

@Composable
private fun GameLabel(title: String, shortName: String, hue: Color, size: DpSize, modifier: Modifier = Modifier) {
    val fontScale = LocalDensity.current.fontScale
    if (size.width >= 72.dp * fontScale) {
        BoxCard(hue, R.drawable.ic_controller, size, modifier) {
            val isLarge = size.height >= 144.dp * fontScale
            LoftText(title, if (isLarge) Loft.type.label else Loft.type.caption, maxLines = 2)
            if (isLarge) LoftText(shortName, Loft.type.caption, color = Loft.colors.textMuted)
        }
    } else {
        val mark = shortMark(title)
        SmallCard(hue, size, modifier) {
            LoftText(mark, fittingStyle(mark, size.width - Space.x3, Loft.type.title, Loft.type.headline, Loft.type.label), color = Color.White)
        }
    }
}

@Composable
private fun BoxCard(hue: Color, icon: Int, size: DpSize, modifier: Modifier, picture: String? = null, label: @Composable (room: Dp) -> Unit) {
    val colors = Loft.colors
    val radius = coverRadius(size)
    val inner = radius - Size.rim
    val padding = if (size.width >= 120.dp) Space.x3 else Space.x2
    val paper = if (colors.isLight) colors.bgRaised else colors.surface
    Column(modifier.size(size).puffy(paper, colors, radius).padding(Size.rim)) {
        Box(
            Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(inner))
                .drawBehind { drawRect(Brush.verticalGradient(listOf(lerp(hue, Color.White, 0.2f), hue))) },
            Alignment.Center,
        ) {
            val pictures = LocalCoverPictures.current
            if (picture == null || pictures == null) {
                LoftIcon(icon, size = minOf(size.width, size.height) * 0.42f, tint = Color.White)
            } else {
                key(picture) {
                    val density = LocalDensity.current
                    val loaded = rememberPicture(
                        pictures, picture, with(density) { size.width.roundToPx() }, with(density) { size.height.roundToPx() }, fill = true,
                    ) { }
                    PictureView(loaded, playing = false, Modifier.fillMaxSize())
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = padding, vertical = Space.x1 + Space.x1 / 2)) {
            label(size.width - (padding + Size.rim) * 2)
        }
    }
}

/** The same card without words, for rows that already carry the title beside it. */
@Composable
internal fun BlankGameCover(hue: Color, size: DpSize, modifier: Modifier = Modifier) = SmallCard(hue, size, modifier) {
    LoftIcon(R.drawable.ic_controller, size = minOf(size.width, size.height) * 0.5f, tint = Color.White)
}

@Composable
private fun SmallCard(hue: Color, size: DpSize, modifier: Modifier, mark: @Composable () -> Unit) =
    Box(modifier.size(size).puffy(hue, Loft.colors, coverRadius(size), Size.lip * 2), Alignment.Center) { mark() }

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
