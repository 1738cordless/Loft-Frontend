package dev.cordless.loft.ui.screens.home.widgets

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.device.DeviceStatus
import dev.cordless.loft.core.settings.MarqueePlace
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.ConsoleScene
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LocalSceneTurned
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.asName
import dev.cordless.loft.ui.components.calmWidth
import dev.cordless.loft.ui.components.subjectX
import dev.cordless.loft.ui.components.subjectY
import dev.cordless.loft.ui.screens.systems.icon
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The size app icons are read at for the stage. */
internal val StageMark = 200.dp

/** The part of the stage that is clear of the status row and the hints. */
@Composable
fun StageArea(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().padding(LocalStageInsets.current).padding(horizontal = Size.marginStage),
        Alignment.Center,
    ) { content() }
}

/** 0 at rest and 1 once a launch has filled the screen. It goes back by itself. */
@Composable
internal fun launchGrowth(launching: Boolean): () -> Float {
    val grown = remember { Animatable(0f) }
    val reduced = Loft.reduceMotion
    LaunchedEffect(launching, reduced) {
        if (!launching && grown.value == 0f) return@LaunchedEffect
        when {
            reduced -> grown.snapTo(0f)
            launching -> grown.animateTo(1f, tween(Motion.SLOW, easing = Motion.Decelerate))
            else -> grown.animateTo(0f, tween(Motion.BASE, easing = Motion.Standard))
        }
    }
    return { grown.value }
}

/** The largest size in which a name stands on [lines] lines without being cut. */
@Composable
internal fun StageName(words: String, room: Dp, modifier: Modifier = Modifier, color: Color = Loft.colors.textPrimary, largest: Int = 60, lines: Int = 2, high: Dp = Dp.Infinity, align: TextAlign = TextAlign.Center) {
    val text = words.asName()
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val base = Loft.type.display
    val style = remember(text, room, density, base, largest, high) {
        // Sized in dp, so a larger system font cannot push the name off a stage it already fills.
        val sizes = (if (high < Dp.Infinity) NameSizes + LowSizes else NameSizes).filter { it <= largest }
        val width = with(density) { room.roundToPx() }
        val tallest = if (high < Dp.Infinity) with(density) { high.roundToPx() } else Int.MAX_VALUE
        fun styled(size: Int) = with(density) { base.copy(fontSize = size.dp.toSp(), lineHeight = (size * 1.12f).dp.toSp(), textAlign = align) }
        sizes.firstOrNull { size ->
            val laid = measurer.measure(text, styled(size), constraints = Constraints(maxWidth = width))
            // A word that had to be broken in two does not fit, whatever the number of lines says.
            laid.lineCount <= lines && laid.size.height <= tallest && (0 until laid.lineCount - 1).all { text[laid.getLineEnd(it) - 1].let { c -> c.isWhitespace() || c == '-' } }
        }.let { styled(it ?: sizes.last()) }
    }
    LoftText(text, style, modifier.widthIn(max = room), color, maxLines = lines, align = align)
}

private val NameSizes = listOf(60, 52, 44, 36, 30)

/** For a stage that shares one screen, where two smaller lines are better than one that is cut. */
private val LowSizes = listOf(26, 22)

private val RoomForLine = 128.dp

/** What a poster says, on its quiet side: a name and at most one line. */
@Composable
internal fun PosterWords(title: String, line: String?, modifier: Modifier = Modifier, place: MarqueePlace = MarqueePlace.Middle) {
    StageArea {
        BoxWithConstraints(Modifier.fillMaxSize(), place.beside) {
            val isRight = place == MarqueePlace.Right
            val single = LocalSingleScreen.current
            // The margins on both sides are already gone from this width.
            val room = maxWidth * (calmWidth + 0.04f)
            val hasRoom = !single || maxHeight >= RoomForLine
            val high = if (!single) Dp.Infinity else if (hasRoom && line != null) maxHeight - Space.x8 else maxHeight
            Column(modifier, horizontalAlignment = if (isRight) Alignment.End else Alignment.Start) {
                StageName(
                    title, room, largest = if (single) 36 else 60, lines = if (single) 2 else 3,
                    high = high, align = if (isRight) TextAlign.End else TextAlign.Start,
                )
                // A low stage has room for a long name or for the line under a short one.
                line?.takeIf { hasRoom }?.let { LoftText(it, if (single) Loft.type.body else Loft.type.headline, Modifier.padding(top = Space.x2).widthIn(max = room), Loft.colors.textSecondary, maxLines = 3, align = if (isRight) TextAlign.End else TextAlign.Start) }
            }
        }
    }
}

/**
 * The poster of anything that is not a game: its name on the deep side of the scene and its picture
 * standing in the light. Opening it lets the scene's colour grow out of the picture until it fills the screen.
 */
@Composable
internal fun Poster(title: String, line: String?, hue: Color, launching: Boolean = false, framed: Boolean = true, art: @Composable (size: Dp) -> Unit) {
    val growth = launchGrowth(launching)
    val face = Loft.colors.solidOf(hue).first
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val side = minOf(maxHeight * 0.58f, StageMark)
        val left = maxWidth * subjectX - side / 2
        val top = maxHeight * subjectY - side / 2
        Box(
            Modifier.fillMaxSize().drawBehind {
                val p = growth()
                if (p <= 0f) return@drawBehind
                val mark = Rect(Offset(left.toPx(), top.toPx()), androidx.compose.ui.geometry.Size(side.toPx(), side.toPx()))
                val now = lerp(mark, Rect(Offset.Zero, size), p)
                drawRoundRect(face, now.topLeft, now.size, CornerRadius(Radius.lg.toPx() * (1f - p)))
            },
        )
        Box(
            Modifier.offset(left, top).size(side).graphicsLayer {
                val s = 1f + 0.18f * growth()
                scaleX = s
                scaleY = s
                rotationZ = LEAN / 2 * (1f - growth())
            },
        ) { if (framed) FramedArt(side) { art(it) } else art(side) }
        PosterWords(title, line, Modifier.graphicsLayer { alpha = (1f - growth() * 2f).coerceAtLeast(0f) })
    }
}

/** A poster whose picture is one of Loft's marks. */
@Composable
internal fun IconPoster(@DrawableRes icon: Int, title: String, line: String?, hue: Color = Loft.colors.accent) =
    Poster(title, line, hue, framed = false) { size -> MarkTile(icon, hue, size) }

/** The ground of a game: its wide art over the whole screen, or the console it was made for. */
@Composable
internal fun GameGround(id: String, look: GameLook, launching: Boolean = false) {
    if (artOf(id, HeroOnly) == null) return InLightOf(id) { MarqueeScene { ConsoleScene(look.hue, look.console, look.icon) } }
    val growth = launchGrowth(launching)
    val named = artOf(id, LogoOnly) == null
    val wash = Loft.colors.paper(look.hue)
    val depth = Loft.recipe.shadeScale
    Box(
        Modifier.fillMaxSize().drawWithContent {
            drawContent()
            // Only as dark as the name on top of it needs, and a launch clears it.
            val shade = ((if (named) SHADE_NAME else SHADE_LOGO) * depth).coerceAtMost(DARKEST) * (1f - growth())
            drawRect(Color.Black, alpha = shade)
        },
    ) {
        LibraryPicture(
            id, HeroOnly, Modifier.fillMaxSize().graphicsLayer { val s = 1f + 0.08f * growth(); scaleX = s; scaleY = s }, ContentScale.Crop,
        ) { Box(Modifier.fillMaxSize().drawBehind { drawRect(wash) }) }
    }
}

private val HeroOnly = listOf(MediaKind.Hero)
private val LogoOnly = listOf(MediaKind.Logo)
private const val DARKEST = 0.8f
private const val SHADE_NAME = 0.5f
private const val SHADE_LOGO = 0.16f

/** Where the theme puts a marquee on a picture. */
internal val MarqueePlace.alignment: Alignment
    get() = when (this) {
        MarqueePlace.Middle -> Alignment.Center
        MarqueePlace.Left -> Alignment.BottomStart
        MarqueePlace.Right -> Alignment.BottomEnd
    }

/** Where it stands beside a console, which makes way for it: on the left half, or on the right one. */
internal val MarqueePlace.beside: Alignment
    get() = when (this) {
        MarqueePlace.Middle -> Alignment.CenterStart
        MarqueePlace.Left -> Alignment.BottomStart
        MarqueePlace.Right -> Alignment.BottomEnd
    }

/** How lines under each other are set there. */
internal val MarqueePlace.words: TextAlign
    get() = when (this) {
        MarqueePlace.Middle -> TextAlign.Center
        MarqueePlace.Left -> TextAlign.Start
        MarqueePlace.Right -> TextAlign.End
    }

/** A scene whose console stands on the other side when the theme wants its marquees on the right. */
@Composable
internal fun MarqueeScene(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalSceneTurned provides (Loft.recipe.marquee == MarqueePlace.Right), content = content)

/** The marquee of a game, or its name set large. Nothing else. */
@Composable
internal fun GamePoster(id: String, title: String, launching: Boolean = false, note: String? = null) {
    val growth = launchGrowth(launching)
    // Beside the console while there is no picture behind it, and in the middle of one that there is.
    if (artOf(id, HeroOnly) == null && artOf(id, LogoOnly) == null) {
        return PosterWords(title, note, Modifier.graphicsLayer { val s = 1f + 0.08f * growth(); scaleX = s; scaleY = s }, Loft.recipe.marquee)
    }
    val aside = artOf(id, HeroOnly) == null
    val place = Loft.recipe.marquee
    val scale = Loft.recipe.marqueeSize.scale
    OverPicture(!aside) { StageArea {
        BoxWithConstraints(
            Modifier.fillMaxSize().graphicsLayer { val s = 1f + 0.14f * growth(); scaleX = s; scaleY = s },
            contentAlignment = if (aside) place.beside else place.alignment,
        ) {
            val room = maxWidth
            val name = @Composable {
                StageName(title, room * 0.86f, largest = if (LocalSingleScreen.current) 36 else 60, align = place.words)
            }
            val size = DpSize(maxWidth * if (aside) 0.42f else 0.58f * scale, maxHeight * (0.62f * scale).coerceAtMost(0.9f))
            Column(horizontalAlignment = when (place) { MarqueePlace.Middle -> Alignment.CenterHorizontally; MarqueePlace.Left -> Alignment.Start; MarqueePlace.Right -> Alignment.End }) {
                if (artOf(id, LogoOnly) == null) name() else LibraryPicture(id, LogoOnly, Modifier.size(size))
                note?.let { LoftText(it, Loft.type.body, Modifier.padding(top = Space.x2)) }
            }
        }
    } }
}

/** White words over a picture, and the ones of the theme on its own ground. */
@Composable
private fun OverPicture(isPicture: Boolean, content: @Composable () -> Unit) = if (isPicture) OnFace(content = content) else content()

/** The time, as large as the screen likes it, and the day. For a space with nothing in it yet. */
@Composable
internal fun ClockPoster(status: DeviceStatus, line: String? = null) {
    val single = LocalSingleScreen.current
    val type = Loft.type
    val half = status.time.substringAfter(' ', "")
    StageArea {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            // Smaller while an open page has something to say below it.
            val figures = with(LocalDensity.current) { (if (single) 64.dp else minOf(148.dp, maxHeight * 0.48f)).toSp() }
            val face = type.display.copy(fontSize = figures, lineHeight = figures * 0.9f)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row {
                    LoftText(status.time.substringBefore(' '), face, Modifier.alignByBaseline())
                    if (half.isNotEmpty()) LoftText(half, type.display, Modifier.alignByBaseline().padding(start = Space.x3), Loft.colors.textSecondary)
                }
                LoftText(longDate(status), if (single) type.body else type.display, color = Loft.colors.textSecondary)
                line?.let { LoftText(it, type.body, Modifier.padding(top = Space.x2), Loft.colors.textSecondary) }
            }
        }
    }
}

/** "Wednesday, December 30", in the order the player's language has it. */
@Composable
internal fun longDate(status: DeviceStatus): String = remember(status.date) {
    val locale = Locale.getDefault()
    LocalDate.now().format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale))
}
