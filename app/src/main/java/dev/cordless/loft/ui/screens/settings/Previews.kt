package dev.cordless.loft.ui.screens.settings

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.HapticLevel
import dev.cordless.loft.core.settings.ThemeChoice
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.puffy
import dev.cordless.loft.ui.components.softLift
import dev.cordless.loft.ui.screens.home.widgets.StageName
import dev.cordless.loft.ui.theme.AllThemes
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/** Shiro and Kuro side by side, each drawn in its own colours. The outline sits on the one in use. */
@Composable
fun ThemesPreview(chosen: ThemeChoice, height: Dp) = Row(
    Modifier.widthIn(max = 304.dp), Arrangement.spacedBy(Space.x4), Alignment.CenterVertically,
) {
    // A low stage keeps one line of tiles, so the cards never outgrow it.
    val isLow = height < 176.dp
    val card = if (isLow) Modifier.height(height - Space.x2).aspectRatio(1.4f, matchHeightConstraintsFirst = true) else Modifier.weight(1f).aspectRatio(0.8f)
    AllThemes.forEach { theme ->
        val colors = theme.colors
        val ring = Loft.colors.focusRing
        val shown by animateFloatAsState(if (theme.id == chosen) 1f else 0f, Motion.fast(), label = "chosen theme")
        Column(
            card.softLift(Radius.lg, Lift.Float).drawBehind {
                val corner = Radius.lg.toPx()
                val stroke = Size.focusStroke.toPx()
                val away = stroke / 2 - Size.focusBite.toPx()
                drawRoundRect(Brush.verticalGradient(listOf(colors.trayTop, colors.trayLow)), cornerRadius = CornerRadius(corner))
                drawRoundRect(
                    ring, Offset(-away, -away), DrawSize(size.width + away * 2, size.height + away * 2),
                    CornerRadius(corner + away), Stroke(stroke), shown,
                )
            }.padding(if (isLow) Space.x2 else Space.x3),
            Arrangement.SpaceBetween,
        ) {
            repeat(if (isLow) 1 else 2) { line ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x2)) {
                    repeat(2) { Box(Modifier.weight(1f).aspectRatio(1f).puffy(SystemHues[THEME_HUES[line * 2 + it]], colors, Radius.sm)) }
                }
            }
            LoftText(stringResource(if (theme.id == ThemeChoice.Shiro) R.string.settings_theme_shiro else R.string.settings_theme_kuro), Loft.type.label, color = colors.textPrimary)
        }
    }
}

private val THEME_HUES = listOf(0, 4, 2, 3)

private const val TILES = 3

/** Three tiles and the focus outline. Each change of the setting sends the outline across in the new way. */
@Composable
fun MotionPreview(reduced: Boolean) {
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
    Canvas(Modifier.widthIn(max = 304.dp).fillMaxSize()) {
        val gap = Space.x4.toPx()
        val edge = Space.x2.toPx()
        val tile = minOf((size.width - gap * (TILES - 1) - edge * 2) / TILES, size.height - edge * 2)
        val left = (size.width - tile * TILES - gap * (TILES - 1)) / 2
        val top = (size.height - tile) / 2
        val corner = Radius.md.toPx()
        fun leftOf(index: Float) = left + index * (tile + gap)
        val rim = Size.frame.toPx()
        repeat(TILES) {
            val at = Offset(leftOf(it.toFloat()), top)
            drawRoundRect(Color.White, at, DrawSize(tile, tile), CornerRadius(corner))
            drawRoundRect(
                SystemHues[(it * 3 + 1) % SystemHues.size], at + Offset(rim, rim), DrawSize(tile - rim * 2, tile - rim * 2), CornerRadius(corner - rim),
            )
        }
        val stroke = Size.focusStroke.toPx()
        val away = stroke / 2 - Size.focusBite.toPx()
        fun outline(index: Float, alpha: Float) = drawRoundRect(
            colors.focusRing,
            Offset(leftOf(index) - away, top - away),
            DrawSize(tile + away * 2, tile + away * 2),
            CornerRadius(corner + away),
            Stroke(stroke),
            alpha.coerceIn(0f, 1f),
        )
        if (reduced) outline(first, 1f - fade.value)
        outline(place.value, if (reduced) fade.value else 1f)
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
        repeat(BARS) { i ->
            val height = size.height * (0.2f + 0.8f * i / (BARS - 1))
            drawRoundRect(
                lerp(colors.line, colors.focusRing, (level - i).coerceIn(0f, 1f)),
                Offset(i * (width + gap), size.height - height), DrawSize(width, height), CornerRadius(width / 2),
                alpha = strength,
            )
        }
    }
}

private const val RINGS = 3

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
            val inner = Size.iconLg.toPx() * 0.75f
            val step = ((outer - inner) / RINGS).coerceAtLeast(Space.x1.toPx())
            val line = Size.hairline.toPx() * 1.5f
            repeat(RINGS) { i ->
                val color = lerp(colors.line, colors.focusRing, (lit - i).coerceIn(0f, 1f))
                drawCircle(color, inner + step * i, style = Stroke(line))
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
        LoftIcon(
            R.drawable.ic_handheld, size = Size.iconLg,
            tint = if (canVibrate && level != HapticLevel.Off) colors.textPrimary else colors.textMuted,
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
    Column(Modifier.fillMaxHeight(), Arrangement.spacedBy(Space.x1, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        StageName(number, Size.sheetWidth, largest = 72, lines = 1)
        build?.let { LoftText(stringResource(R.string.settings_build, it), Loft.type.label, color = Loft.colors.textSecondary) }
        LoftText(lastChecked.get(), Loft.type.label, color = Loft.colors.textMuted)
    }
}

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
