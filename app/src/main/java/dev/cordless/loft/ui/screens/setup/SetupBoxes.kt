package dev.cordless.loft.ui.screens.setup

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.pressScale
import dev.cordless.loft.ui.components.puffyPanel
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** The theme's own paper with a breath of [hue] in it, and the line around it. */
internal fun paperOf(hue: Color, colors: LoftColors) = lerp(colors.bgRaised, hue, if (colors.isLight) 0.11f else 0.2f)
internal fun paperEdgeOf(hue: Color, colors: LoftColors) = lerp(paperOf(hue, colors), hue, 0.45f)

/** A sheet of tinted paper with a clean edge and a thin lower side. */
internal fun Modifier.paper(hue: Color, colors: LoftColors, radius: Dp, flat: Boolean = false) = drawBehind {
    block(paperOf(hue, colors), if (flat) paperOf(hue, colors) else paperEdgeOf(hue, colors), radius, flat)
}

/** A solid block in one colour: only for what is chosen and for the one main thing to do. */
internal fun Modifier.solidBlock(hue: Color, colors: LoftColors, radius: Dp) = drawBehind {
    block(hue, lerp(hue, if (colors.isLight) colors.shade else Color.White, 0.18f), radius, false)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.block(face: Color, edge: Color, radius: Dp, flat: Boolean) {
    val corner = CornerRadius(radius.toPx())
    val line = Size.edge.toPx()
    if (!flat) drawRoundRect(lerp(edge, Color.Black, 0.12f), Offset(0f, Size.rim.toPx()), size, corner)
    drawRoundRect(face, cornerRadius = corner)
    if (!flat) {
        drawRoundRect(
            edge, Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
            CornerRadius(corner.x - line / 2), Stroke(line),
        )
    }
}

internal enum class BoxLook { Paper, Solid, Quiet }

/** One box to choose. Everything the setup and the update page offer is one of these. */
@Composable
internal fun ChoiceBox(
    focused: Boolean,
    onTap: () -> Unit,
    hue: Color,
    modifier: Modifier = Modifier,
    look: BoxLook = BoxLook.Paper,
    radius: Dp = Radius.lg,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = Loft.colors
    val press = pressScale(focused)
    Box(
        modifier
            .focusTarget(focused, radius, scale = 1f)
            .graphicsLayer {
                scaleX = press()
                scaleY = scaleX
                alpha = if (enabled) 1f else Motion.DISABLED_ALPHA
            }
            .then(
                when (look) {
                    BoxLook.Paper -> Modifier.paper(hue, colors, radius)
                    BoxLook.Solid -> Modifier.solidBlock(hue, colors, radius)
                    BoxLook.Quiet -> Modifier.drawBehind { block(colors.surface, colors.edge, radius, false) }
                },
            )
            .onTap(onTap = onTap),
    ) { if (look == BoxLook.Solid) OnFace { content() } else content() }
}

/** The main thing to do: one wide solid box. */
@Composable
internal fun MainBox(@DrawableRes icon: Int, label: String, focused: Boolean, compact: Boolean, onTap: () -> Unit, enabled: Boolean = true) {
    ChoiceBox(
        focused, onTap, Loft.colors.accent, Modifier.fillMaxWidth().height(if (compact) Size.touch else MainHeight),
        BoxLook.Solid, enabled = enabled,
    ) {
        Row(Modifier.align(Alignment.Center), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
            LoftIcon(icon, size = if (compact) Size.iconMd else Space.x8, tint = Color.White)
            LoftText(label, if (compact) Loft.type.headline else Loft.type.title)
        }
    }
}

/** What else there is. With company the icon stands over the word; alone it is a plain low box. */
@Composable
internal fun QuietBox(
    @DrawableRes icon: Int?, label: String, focused: Boolean, tall: Boolean, modifier: Modifier, hue: Color? = null, onTap: () -> Unit,
) {
    val colors = Loft.colors
    val tone = hue?.let { colors.ringFor(it) } ?: colors.textSecondary
    ChoiceBox(
        focused, onTap, hue ?: colors.accent, modifier.fillMaxWidth().height(if (tall) QuietTall else Size.touch),
        if (hue == null) BoxLook.Quiet else BoxLook.Paper, Radius.md,
    ) {
        if (tall && icon != null) {
            Column(Modifier.align(Alignment.Center), Arrangement.spacedBy(Space.x1), Alignment.CenterHorizontally) {
                LoftIcon(icon, size = Size.iconMd, tint = tone)
                LoftText(label, Loft.type.label)
            }
        } else {
            Row(Modifier.align(Alignment.Center), Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
                icon?.let { LoftIcon(it, size = Size.iconSm, tint = tone) }
                LoftText(label, Loft.type.label, color = if (icon == null) colors.textSecondary else colors.textPrimary)
            }
        }
    }
}

private val MainHeight = 76.dp
private val QuietTall = 68.dp

/**
 * The large page the setup lives on. It fills the hands and, the first time, rises into place together
 * with the wordmark above.
 */
@Composable
internal fun BigPanel(
    compact: Boolean, rises: Boolean = false, content: @Composable ColumnScope.() -> Unit,
) {
    val reduced = Loft.reduceMotion
    val up = remember { Animatable(if (rises) 0f else 1f) }
    LaunchedEffect(Unit) { if (up.value < 1f) up.animateTo(1f, Motion.settle(reduced)) }
    val margin = if (compact) Space.x2 else Space.x4
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = Space.x4, vertical = margin)
            .graphicsLayer {
                alpha = (up.value * 3).coerceIn(0f, 1f)
                if (!reduced) translationY = (1f - up.value) * Space.x12.toPx() * 2
            }
            .puffyPanel(Radius.lg)
            .padding(horizontal = Space.x4, vertical = if (compact) Space.x3 else Space.x4),
        content = content,
    )
}

/** What the page asks, and three small blocks for the steps. */
@Composable
internal fun PanelTitle(title: String, step: Int?) {
    val colors = Loft.colors
    Row(Modifier.fillMaxWidth().height(Space.x8), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
        LoftText(title, Loft.type.title, Modifier.weight(1f))
        if (step != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.x1)) {
                repeat(STEPS) { place ->
                    val face = if (place <= step) lerp(colors.outlineNear, colors.outlineFar, place / (STEPS - 1f)) else colors.line
                    Box(Modifier.size(Space.x6, Space.x2).drawBehind { drawRoundRect(face, cornerRadius = CornerRadius(size.height * 0.4f)) })
                }
            }
        }
    }
}

private const val STEPS = 3

/** Words in the middle of the page about how things stand, with a mark in the clear colour. */
@Composable
internal fun Notice(@DrawableRes icon: Int, hue: Color, words: String, modifier: Modifier, compact: Boolean) {
    val colors = Loft.colors
    if (compact) {
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x4), Alignment.CenterVertically) {
            LoftIcon(icon, size = Size.iconLg, tint = colors.ringFor(hue))
            LoftText(words, Loft.type.body, Modifier.weight(1f), maxLines = 3)
        }
        return
    }
    Column(
        modifier.fillMaxWidth().paper(hue, colors, Radius.lg, flat = true).padding(horizontal = Space.x6),
        Arrangement.spacedBy(Space.x3, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        LoftIcon(icon, size = Size.iconLg, tint = colors.ringFor(hue))
        LoftText(words, Loft.type.body, maxLines = 3, align = TextAlign.Center)
    }
}
