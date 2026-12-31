package dev.cordless.loft.ui.screens.home.widgets

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

private const val SHIMMER_ALPHA = 0.06f

/** What a widget shows while it has nothing yet: paper with its mark, and one friendly line when there is room. */
@Composable
fun Invitation(@DrawableRes icon: Int, hue: Color, name: String, line: String, box: TileBox) {
    PaperBlock(icon, hue, minOf(box.width, box.height) * 1.05f) {
        when (box.size) {
            TileSize.Small -> RaisedMark(icon, box.height * 0.5f, Modifier.align(Alignment.Center))
            TileSize.Wide -> Row(
                Modifier.fillMaxSize().padding(horizontal = box.padding), Arrangement.spacedBy(box.padding), Alignment.CenterVertically,
            ) {
                RaisedMark(icon, box.height * if (box.isCompact) 0.36f else 0.46f)
                // There is room for one of the two, and the stage says both. The name is the shorter one.
                LoftText(if (box.isCompact) name else line, Loft.type.label, Modifier.weight(1f), maxLines = if (box.isCompact) 2 else 3)
            }
            else -> Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.SpaceBetween) {
                RaisedMark(icon, Size.iconLg)
                Column {
                    // One column is too narrow for most names, and half a word helps nobody.
                    if (box.size != TileSize.Tall) LoftText(name, if (box.isCompact) Loft.type.label else Loft.type.headline, maxLines = 2)
                    if (!box.isCompact) LoftText(line, Loft.type.label, maxLines = 4)
                }
            }
        }
    }
}

/** A quiet block in the shape of what is on its way, with a slow, faint shimmer. */
@Composable
fun Skeleton(radius: Dp, modifier: Modifier = Modifier) {
    val fill = Loft.colors.line
    val shine = Loft.colors.textPrimary
    val corner = radius
    val pulse = if (Loft.reduceMotion) {
        null
    } else {
        rememberInfiniteTransition(label = "skeleton").animateFloat(
            0f, 1f, infiniteRepeatable(tween(Motion.SHIMMER, easing = LinearEasing), RepeatMode.Reverse), label = "shimmer",
        )
    }
    Box(
        modifier.drawBehind {
            val round = CornerRadius(corner.toPx())
            drawRoundRect(fill, cornerRadius = round)
            pulse?.let { drawRoundRect(shine, cornerRadius = round, alpha = SHIMMER_ALPHA * it.value) }
        },
    )
}
