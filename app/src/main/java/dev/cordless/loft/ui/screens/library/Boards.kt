package dev.cordless.loft.ui.screens.library

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.Bundled
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PlatformCard
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.screens.home.widgets.FramedArt
import dev.cordless.loft.ui.screens.home.widgets.GameLook
import dev.cordless.loft.ui.screens.home.widgets.GlazeBlock
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** One line on a board: what it is, how much, and how that stands beside the largest. */
internal class Measure(val key: String, val name: UiText, val value: UiText, val share: Float, val look: GameLook? = null, val isOut: Boolean = false)

/** What takes the most, as bars under each other. Only as many as can be read from a sofa. */
@Composable
internal fun MeasureBoard(lines: List<Measure>, icon: Int) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val fit = ((maxHeight + Space.x3) / (Size.iconLg + Space.x3)).toInt().coerceIn(1, MOST_LINES)
    val reduced = Loft.reduceMotion
    val grown = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { grown.animateTo(1f, Motion.settle(reduced)) }
    val tone = Loft.colors.accent
    val line = Loft.colors.line
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x3, Alignment.CenterVertically)) {
        lines.take(fit).forEach { one ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
                PlatformMark(one.look ?: GameLook(BoxHues.Files, icon), Size.iconLg)
                Column(Modifier.weight(1f), Arrangement.spacedBy(Space.x1)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x2)) {
                        LoftText(one.name.get(), Loft.type.body, Modifier.weight(1f))
                        LoftText(one.value.get(), Loft.type.body, color = if (one.isOut) Loft.colors.warning else Loft.colors.textSecondary)
                    }
                    Box(Modifier.fillMaxWidth().height(Space.x2).drawBehind {
                        val round = CornerRadius(size.height / 2)
                        drawRoundRect(line, cornerRadius = round)
                        val wide = maxOf(size.width * one.share * grown.value, size.height)
                        if (one.share > 0f) drawRoundRect(tone, size = size.copy(width = wide), cornerRadius = round)
                    })
                }
            }
        }
    }
}

private const val MOST_LINES = 4

/** A platform as a small framed picture of its console. */
@Composable
internal fun PlatformMark(look: GameLook, size: Dp) = FramedArt(size) {
    if (look.console != null) PlatformCard(look.console, look.hue, Modifier.fillMaxSize())
    else GlazeBlock(look.hue, words = false) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { LoftIcon(look.icon, size = size * 0.5f, tint = Color.White) }
    }
}
