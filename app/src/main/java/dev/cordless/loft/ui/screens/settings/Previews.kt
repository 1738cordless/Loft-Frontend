package dev.cordless.loft.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.HapticLevel
import dev.cordless.loft.ui.components.ConsoleScene
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.SCENE_LEAN
import dev.cordless.loft.ui.components.SmallCard
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.consoleOf
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.home.widgets.FramedArt
import dev.cordless.loft.ui.screens.home.widgets.GlazeBlock
import dev.cordless.loft.ui.screens.home.widgets.MarkTile
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

private const val TILES = 3
private val WidestCard = 128.dp

/** The clock of the idle screen in front of a console, with its lower screen nearly dark. It dims when it is off. */
@Composable
fun RestPreview(minutes: Int, time: String) {
    val there by animateFloatAsState(if (minutes > 0) 1f else Motion.DISABLED_ALPHA, Motion.base(), label = "idle screen")
    BoxWithConstraints(Modifier.fillMaxSize().graphicsLayer { alpha = there }, Alignment.Center) {
        val high = minOf(maxHeight, maxWidth * 0.5f)
        val shape = RoundedCornerShape(Radius.md)
        val glass = Modifier.clip(shape).background(Color(0xFF23252E)).padding(3.dp).clip(RoundedCornerShape(Radius.md - 3.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(Space.x4), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(high * 1.5f, high * 0.84f).then(glass)) {
                CompositionLocalProvider(LocalSingleScreen provides false) { ConsoleScene(Loft.colors.accent, consoleOf("switch2"), R.drawable.ic_controller) }
                val figures = with(LocalDensity.current) { (high * 0.24f).toSp() }
                LoftText(time, Loft.type.display.copy(fontSize = figures, lineHeight = figures), Modifier.align(Alignment.CenterStart).padding(start = high * 0.09f))
            }
            Box(Modifier.size(high * 0.96f, high * 0.84f).then(glass).background(Color.Black), Alignment.Center) {
                Box(Modifier.size(high * 0.4f, high * 0.045f).background(Color.White.copy(alpha = 0.5f), RoundedCornerShape(50)))
            }
        }
    }
}

/** Three cards and the focus outline. Each change of the setting sends the outline across in the new way. */
@Composable
fun MotionPreview(reduced: Boolean, weight: Int) {
    val colors = Loft.colors
    val first = 0f
    val last = TILES - 1f
    val place = remember { Animatable(if (reduced) last else first) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(reduced) {
        if (!reduced) {
            place.animateTo(first, Motion.focus())
        } else if (place.value != last) {
            fade.snapTo(0f)
            place.snapTo(last)
            fade.animateTo(1f, Motion.focus(reduced = true))
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        val gap = Space.x6
        val side = minOf((maxWidth - gap * (TILES - 1)) / TILES, minOf(maxHeight - Space.x4, WidestCard))
        val recipe = Loft.recipe
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) { for (id in listOf("snes", "switch2", "n64")) SmallCard(id, recipe, side, isHeld = false) }
        Canvas(Modifier.size(side * TILES + gap * (TILES - 1), side)) {
            val corner = side.toPx() * 0.2f * recipe.corners.scale
            val stroke = Size.focusStroke.toPx() * (1f + (weight.coerceIn(0, 2) - 1) * 0.2f)
            fun outline(index: Float, alpha: Float) = drawRoundRect(
                Brush.linearGradient(listOf(colors.outlineNear, colors.outlineFar)),
                Offset(index * (side + gap).toPx() - stroke / 2, -stroke / 2), DrawSize(side.toPx() + stroke, side.toPx() + stroke),
                CornerRadius(corner + stroke / 2), alpha.coerceIn(0f, 1f), Stroke(stroke),
            )
            if (reduced) outline(first, 1f - fade.value)
            outline(place.value, if (reduced) fade.value else 1f)
        }
    }
}

private const val BARS = 10

/** Ten bars that climb with the volume. They fill one after another, and fade when sounds are off. */
@Composable
fun LevelPreview(volume: Int, on: Boolean) {
    val colors = Loft.colors
    val level by animateFloatAsState(volume.toFloat(), Motion.base(), label = "volume")
    val strength by animateFloatAsState(if (on) 1f else Motion.DISABLED_ALPHA, Motion.fast(), label = "sounds on")
    Canvas(Modifier.widthIn(max = 304.dp).heightIn(max = 192.dp).fillMaxSize()) {
        val gap = Space.x3.toPx()
        val width = (size.width - gap * (BARS - 1)) / BARS
        val full = Brush.linearGradient(listOf(colors.solidNear, colors.solidFar), Offset(0f, size.height), Offset(size.width, 0f))
        repeat(BARS) { i ->
            val height = size.height * (0.2f + 0.8f * i / (BARS - 1))
            val at = Offset(i * (width + gap), size.height - height)
            val bar = DrawSize(width, height)
            drawRoundRect(colors.line, at, bar, CornerRadius(width / 2), alpha = strength)
            drawRoundRect(full, at, bar, CornerRadius(width / 2), alpha = strength * (level - i).coerceIn(0f, 1f))
        }
    }
}

private const val RINGS = 3
private val PulseMark = 88.dp

/** The handheld with one ring for Light and three for Full. A buzz sends a ring outwards. */
@Composable
fun PulsePreview(level: HapticLevel, canVibrate: Boolean, pulse: Pulse) {
    val colors = Loft.colors
    val reduced = Loft.reduceMotion
    val lit by animateFloatAsState(
        when {
            !canVibrate || level == HapticLevel.Off -> 0f
            level == HapticLevel.Light -> 1f
            else -> RINGS.toFloat()
        },
        Motion.base(), label = "strength",
    )
    val wave = remember { Animatable(1f) }
    val seen = remember { mutableIntStateOf(pulse.count) }
    LaunchedEffect(pulse.count) {
        if (seen.intValue == pulse.count) return@LaunchedEffect
        seen.intValue = pulse.count
        wave.snapTo(0f)
        wave.animateTo(1f, if (reduced) tween(Motion.BASE) else Motion.enter())
    }
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val outer = size.minDimension / 2 - Size.focusStroke.toPx()
            val inner = PulseMark.toPx() * 0.72f
            val step = ((outer - inner) / RINGS).coerceAtLeast(Space.x1.toPx())
            val line = Size.focusStroke.toPx() * 0.7f
            repeat(RINGS) { i ->
                val there = (lit - i).coerceIn(0f, 1f)
                drawCircle(lerp(colors.line, colors.focusRing, there), inner + step * i, style = Stroke(line), alpha = 1f - 0.24f * i * there)
            }
            val t = wave.value
            if (t < 1f) {
                val reach = if (reduced) step else (inner - Space.x2.toPx()) + (outer - inner + Space.x2.toPx()) * t * pulse.strength
                drawCircle(
                    colors.textPrimary, if (reduced) inner + reach else reach,
                    style = Stroke(Size.focusStroke.toPx() * pulse.strength), alpha = 1f - t,
                )
            }
        }
        MarkTile(
            R.drawable.ic_handheld, Loft.colors.accent, PulseMark,
            Modifier.graphicsLayer { alpha = if (canVibrate && level != HapticLevel.Off) 1f else Motion.DISABLED_ALPHA },
        )
    }
}

/** "0.1.0 (12)" is the version and the build; the build is null when it is missing. */
fun splitVersion(name: String): Pair<String, String?> {
    val match = Regex("""^(\S+) \((\d+)\)$""").find(name) ?: return name to null
    return match.groupValues[1] to match.groupValues[2]
}

@Composable
fun VersionPreview(version: String, lastChecked: UiText) {
    val (number, build) = splitVersion(version)
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val side = minOf(maxHeight * 0.86f, VersionTile)
        Row(horizontalArrangement = Arrangement.spacedBy(side * 0.24f), verticalAlignment = Alignment.CenterVertically) {
            FramedArt(side, Modifier.graphicsLayer { rotationZ = SCENE_LEAN / 2 }) { inside ->
                GlazeBlock(Loft.colors.accent, words = false) {
                    Image(
                        painterResource(R.drawable.loft_wordmark), null, Modifier.align(Alignment.Center).size(inside * 0.66f, inside * 0.66f * (WordmarkHeight / WordmarkWidth)),
                        colorFilter = ColorFilter.tint(Color.White),
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Space.x1)) {
                LoftText(number, if (LocalSingleScreen.current) Loft.type.title else Loft.type.display.copy(fontSize = 56.sp, lineHeight = 60.sp))
                build?.let { LoftText(stringResource(R.string.settings_build, it), Loft.type.body, color = Loft.colors.textSecondary) }
                LoftText(lastChecked.get(), Loft.type.body, color = Loft.colors.textSecondary)
            }
        }
    }
}

private val VersionTile = 176.dp

/** The wordmark's own size; only ever enlarged evenly. */
private val WordmarkWidth = 96.dp
private val WordmarkHeight = 50.4.dp

@Composable
fun WordmarkPreview(version: String, compact: Boolean) {
    val scale = if (compact) 1f else 2f
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (compact) Space.x2 else Space.x6), Alignment.CenterHorizontally) {
        Image(
            painterResource(R.drawable.loft_wordmark), stringResource(R.string.app_name),
            Modifier.size(WordmarkWidth * scale, WordmarkHeight * scale),
            colorFilter = ColorFilter.tint(Loft.colors.textPrimary),
        )
        LoftText(splitVersion(version).first, Loft.type.label, color = Loft.colors.textSecondary)
    }
}
