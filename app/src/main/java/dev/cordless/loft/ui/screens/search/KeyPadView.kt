package dev.cordless.loft.ui.screens.search

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.BoxBlock
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.puffyPanel
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

private val KeyGap = Space.x1 + Size.rim

/** Loft's own keyboard, because Android's one opens over the game list and does not listen to a controller. */
@Composable
internal fun KeyPadView(
    pad: KeyPad, active: Boolean, onTap: (row: Int, key: Int) -> Unit, modifier: Modifier = Modifier,
    @StringRes submit: Int = R.string.search,
) {
    // Share a short display equally between rows instead of clipping the command row.
    val height = Size.blockBar * pad.rows.size + KeyGap * pad.rows.lastIndex
    FocusArea(modifier.fillMaxWidth().height(height), active) {
        Column(verticalArrangement = Arrangement.spacedBy(KeyGap)) {
            pad.rows.forEachIndexed { row, keys ->
                val inset = (KEY_COLUMNS - keys.sumOf { it.span }) / 2f
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    if (inset > 0) Spacer(Modifier.weight(inset))
                    keys.forEachIndexed { place, key ->
                        Key(key, submit, active && row == pad.row && place == pad.key,
                            Modifier.weight(key.span.toFloat()).padding(horizontal = KeyGap / 2).fillMaxHeight(),
                        ) { onTap(row, place) }
                    }
                    if (inset > 0) Spacer(Modifier.weight(inset))
                }
            }
        }
    }
}

@Composable
private fun Key(key: PadKey, @StringRes submit: Int, focused: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val hue = when (key) {
        is PadKey.Letter, is PadKey.Space -> BoxHues.Quiet
        PadKey.Delete -> BoxHues.Files
        PadKey.Done -> BoxHues.Play
    }
    BoxBlock(focused, hue, onTap, modifier, solid = key == PadKey.Done, radius = Radius.sm, lift = Lift.Low, grow = 1f) {
        when (key) {
            is PadKey.Letter -> LoftText(key.char.uppercase(), Loft.type.headline, Modifier.align(Alignment.Center))
            is PadKey.Space -> LoftText(stringResource(R.string.key_space), Loft.type.label, Modifier.align(Alignment.Center))
            PadKey.Delete -> LoftIcon(
                R.drawable.ic_backspace, Modifier.align(Alignment.Center), Size.iconMd, Loft.colors.ringFor(hue), stringResource(R.string.key_delete),
            )
            PadKey.Done -> LoftText(stringResource(submit), Loft.type.label, Modifier.align(Alignment.Center))
        }
    }
}

/** What has been typed so far, with a caret that blinks. [aside] stands at the other end. */
@Composable
internal fun TypedLine(text: String, hint: String, @DrawableRes icon: Int, aside: String?, modifier: Modifier = Modifier) {
    val colors = Loft.colors
    Row(
        modifier.fillMaxWidth().height(Size.option).puffyPanel(Radius.md).padding(horizontal = Space.x3),
        Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
    ) {
        LoftIcon(icon, size = Size.iconMd, tint = colors.ringFor(BoxHues.Screen))
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            // Trailing spaces have no width of their own at the end of a line, so the caret would not move.
            if (text.isNotEmpty()) LoftText(text.replace(' ', '\u00A0'), Loft.type.headline, Modifier.weight(1f, fill = false))
            Caret()
            if (text.isEmpty()) LoftText(hint, Loft.type.headline, Modifier.padding(start = Space.x1), colors.textMuted)
        }
        aside?.let { LoftText(it, Loft.type.label, color = colors.textSecondary) }
    }
}

@Composable
private fun Caret() {
    val color = Loft.colors.accent
    val reduced = Loft.reduceMotion
    val blink = rememberInfiniteTransition(label = "caret").animateFloat(
        1f, 1f, infiniteRepeatable(keyframes { durationMillis = BLINK; 1f at 0; 1f at BLINK / 2; 0f at BLINK / 2 + 1; 0f at BLINK - 1 }, RepeatMode.Restart), label = "blink",
    )
    Box(Modifier.padding(start = Size.rim).width(Size.pill).height(Size.iconMd)) {
        Box(Modifier.fillMaxSize().drawBehind { drawRoundRect(color, cornerRadius = CornerRadius(size.width / 2), alpha = if (reduced) 1f else blink.value) })
    }
}

private const val BLINK = 1060
