package dev.cordless.loft.ui.screens.home.widgets

import android.text.format.DateFormat
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.device.DeviceStatus
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private const val WASH_LIGHT = 0.2f
private const val WASH_DARK = 0.24f
private const val BLOCK_ALPHA = 0.13f
private const val FAINT_MARK = 0.12f

/** How large the one thing on the stage is, with a screen of its own and when it shares one. */
internal val StageMark = 176.dp
private val StageMarkSingle = 72.dp

/** The part of the stage that is clear of the status row and the hints. */
@Composable
fun StageArea(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().padding(LocalStageInsets.current).padding(horizontal = Size.marginStage),
        Alignment.Center,
    ) { content() }
}

/** On a shared screen the ground of the stage melts into the backdrop instead of ending in a line. */
@Composable
internal fun Modifier.stageGround(): Modifier {
    if (!LocalSingleScreen.current) return clipToBounds()
    return clipToBounds().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height * 0.55f, size.height), blendMode = BlendMode.DstIn)
    }
}

/** Where the large faint blocks lie: the middle as a share of the stage, and the side as a share of its height. */
private class Lying(val x: Float, val y: Float, val side: Float)

private val Blocks = listOf(
    Lying(0.88f, 0.24f, 0.92f), Lying(0.09f, 0.86f, 0.74f), Lying(0.17f, 0.24f, 0.3f), Lying(0.72f, 0.93f, 0.26f), Lying(0.36f, 0.02f, 0.2f),
)

/**
 * The ground behind something without wide art: its own colour over the whole screen, with a few very
 * large blocks lying on it and its [mark] faintly on two of them.
 */
@Composable
internal fun StageWash(hue: Color, mark: (@Composable (Dp) -> Unit)? = null) {
    val colors = Loft.colors
    val wash = lerp(if (colors.isLight) colors.skyFar else colors.skyNear, hue, if (colors.isLight) WASH_LIGHT else WASH_DARK)
    BoxWithConstraints(
        Modifier.fillMaxSize().drawBehind {
            drawRect(wash)
            Blocks.forEach { block ->
                val side = block.side * size.height
                val middle = Offset(block.x * size.width, block.y * size.height)
                rotate(LEAN, middle) {
                    drawRoundRect(
                        hue, Offset(middle.x - side / 2, middle.y - side / 2), androidx.compose.ui.geometry.Size(side, side),
                        CornerRadius(side * 0.12f), alpha = BLOCK_ALPHA,
                    )
                }
            }
        },
    ) {
        if (mark == null) return@BoxWithConstraints
        Blocks.take(2).forEach { block ->
            val side = maxHeight * block.side * 0.56f
            Box(
                Modifier.offset(maxWidth * block.x - side / 2, maxHeight * block.y - side / 2).requiredSize(side)
                    .graphicsLayer { rotationZ = LEAN; alpha = FAINT_MARK },
                Alignment.Center,
            ) { mark(side) }
        }
    }
}

/** The same with one of Loft's own marks. */
@Composable
internal fun MarkWash(hue: Color, @DrawableRes icon: Int) {
    val tint = Loft.colors.ringFor(hue)
    StageWash(hue) { size -> LoftIcon(icon, size = size, tint = tint) }
}

/** 0 at rest and 1 once a launch has filled the screen. It goes back by itself. */
@Composable
internal fun launchGrowth(launching: Boolean): () -> Float {
    val grown = remember { Animatable(0f) }
    val reduced = Loft.reduceMotion
    LaunchedEffect(launching, reduced) {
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
internal fun StageName(text: String, room: Dp, modifier: Modifier = Modifier, color: Color = Loft.colors.textPrimary, largest: Int = 60, lines: Int = 2, align: TextAlign = TextAlign.Center) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val density = LocalDensity.current
    val base = Loft.type.display
    val style = remember(text, room, density, base, largest) {
        // Sized in dp, so a larger system font cannot push the name off a stage it already fills.
        val sizes = NameSizes.filter { it <= largest }
        val width = with(density) { room.roundToPx() }
        fun styled(size: Int) = with(density) { base.copy(fontSize = size.dp.toSp(), lineHeight = (size * 1.12f).dp.toSp(), textAlign = align) }
        sizes.firstOrNull { size ->
            val laid = measurer.measure(text, styled(size), constraints = Constraints(maxWidth = width))
            // A word that had to be broken in two does not fit, whatever the number of lines says.
            laid.lineCount <= lines && (0 until laid.lineCount - 1).all { text[laid.getLineEnd(it) - 1].let { c -> c.isWhitespace() || c == '-' } }
        }.let { styled(it ?: sizes.last()) }
    }
    LoftText(text, style, modifier.widthIn(max = room), color, maxLines = lines, align = align)
}

private val NameSizes = listOf(60, 52, 44, 36, 30)

/**
 * The poster of anything that is not a game: its mark, large, and its name. With a stage of its own it
 * stands centred; sharing one screen, the mark sits beside the name because there is only a strip of height.
 * Opening it lets a block in its colour grow out of the mark until it fills the screen.
 */
@Composable
internal fun Poster(title: String, line: String?, hue: Color, launching: Boolean = false, art: @Composable (size: Dp) -> Unit) {
    val single = LocalSingleScreen.current
    val growth = launchGrowth(launching)
    val face = hue.asWordFace()
    val whole = remember { arrayOfNulls<LayoutCoordinates>(1) }
    var mark by remember { mutableStateOf(Rect.Zero) }
    val side = if (single) StageMarkSingle else StageMark
    val picture = @Composable {
        Box(
            Modifier.onGloballyPositioned { at -> whole[0]?.takeIf { it.isAttached }?.let { mark = it.localBoundingBoxOf(at, clipBounds = false) } },
        ) {
            Box(Modifier.graphicsLayer { val s = 1f + 0.18f * growth(); scaleX = s; scaleY = s }) { art(side) }
        }
    }
    val fading = Modifier.graphicsLayer { alpha = (1f - growth() * 2f).coerceAtLeast(0f) }
    Box(
        Modifier.fillMaxSize().onGloballyPositioned { whole[0] = it }.drawBehind {
            val p = growth()
            if (p <= 0f || mark.isEmpty) return@drawBehind
            val now = lerp(mark, Rect(Offset.Zero, size), p)
            drawRoundRect(face, now.topLeft, now.size, CornerRadius(Radius.lg.toPx() * (1f - p)))
        },
    ) {
        StageArea {
            BoxWithConstraints(contentAlignment = Alignment.Center) {
                if (single) {
                    val room = maxWidth - side - Space.x6
                    Row(horizontalArrangement = Arrangement.spacedBy(Space.x6), verticalAlignment = Alignment.CenterVertically) {
                        picture()
                        Column(fading) {
                            StageName(title, room, largest = 36, lines = if (line == null) 2 else 1, align = TextAlign.Start)
                            line?.let { LoftText(it, Loft.type.body, color = Loft.colors.textSecondary) }
                        }
                    }
                } else {
                    val room = maxWidth
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        picture()
                        Column(fading.padding(top = Space.x4), horizontalAlignment = Alignment.CenterHorizontally) {
                            StageName(title, room, largest = 44, lines = 1)
                            line?.let {
                                LoftText(
                                    it, Loft.type.body, Modifier.padding(top = Space.x1).widthIn(max = LineWidth),
                                    Loft.colors.textSecondary, maxLines = 2, align = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val LineWidth = 440.dp

/** A poster whose mark is one of Loft's icons. */
@Composable
internal fun IconPoster(@DrawableRes icon: Int, title: String, line: String, hue: Color = Loft.colors.accent) =
    Poster(title, line, hue) { size -> MarkTile(icon, hue, size) }

/** The ground of a game: its wide art over the whole screen, or a wash in the colour of its platform. */
@Composable
internal fun GameGround(id: String, look: GameLook, launching: Boolean = false) {
    if (artOf(id, HeroOnly) == null) return MarkWash(look.hue, look.icon)
    val growth = launchGrowth(launching)
    val named = artOf(id, LogoOnly) == null
    val wash = Loft.colors.paper(look.hue)
    Box(
        Modifier.fillMaxSize().drawWithContent {
            drawContent()
            // Only as dark as the name on top of it needs, and a launch clears it.
            val shade = (if (named) SHADE_NAME else SHADE_LOGO) * (1f - growth())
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
private const val SHADE_NAME = 0.5f
private const val SHADE_LOGO = 0.16f

/** The marquee of a game, or its name set large. Nothing else. */
@Composable
internal fun GamePoster(id: String, title: String, launching: Boolean = false, note: String? = null) {
    val growth = launchGrowth(launching)
    val onArt = artOf(id, HeroOnly) != null
    StageArea {
        BoxWithConstraints(
            Modifier.graphicsLayer { val s = 1f + 0.14f * growth(); scaleX = s; scaleY = s }, contentAlignment = Alignment.Center,
        ) {
            val room = maxWidth
            val name = @Composable {
                StageName(title, room * 0.86f, color = if (onArt) Color.White else Loft.colors.textPrimary, largest = if (LocalSingleScreen.current) 36 else 60)
            }
            val size = DpSize(maxWidth * 0.58f, maxHeight * 0.62f)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (artOf(id, LogoOnly) == null) name() else LibraryPicture(id, LogoOnly, Modifier.size(size))
                note?.let { LoftText(it, Loft.type.body, Modifier.padding(top = Space.x2), if (onArt) Color.White else Loft.colors.textSecondary) }
            }
        }
    }
}

/** The time, as large as the screen likes it, and the day. For a space with nothing in it yet. */
@Composable
internal fun ClockPoster(status: DeviceStatus, line: String? = null) {
    val single = LocalSingleScreen.current
    val type = Loft.type
    val figures = with(LocalDensity.current) { (if (single) 64.dp else 148.dp).toSp() }
    val face = type.display.copy(fontSize = figures, lineHeight = figures * 0.9f)
    val half = status.time.substringAfter(' ', "")
    StageArea {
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

/** "Wednesday, December 30", in the order the player's language has it. */
@Composable
private fun longDate(status: DeviceStatus): String = remember(status.date) {
    val locale = Locale.getDefault()
    LocalDate.now().format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), locale))
}
