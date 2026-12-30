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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

private const val SHIMMER_ALPHA = 0.06f

/** What a widget shows while it has nothing yet: its icon and one friendly line, laid out for its size. */
@Composable
fun Invitation(@DrawableRes icon: Int, name: String, line: String, box: TileBox) {
    val colors = Loft.colors
    when (box.size) {
        TileSize.Small -> IconAndName(icon, name, box)
        TileSize.Wide -> Row(
            Modifier.fillMaxSize().padding(box.padding),
            Arrangement.spacedBy(Space.x3),
            Alignment.CenterVertically,
        ) {
            LoftIcon(icon, size = Size.iconMd, tint = colors.textMuted)
            LoftText(line, Loft.type.label, Modifier.weight(1f), colors.textSecondary, maxLines = 3)
        }
        TileSize.Tall -> Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.SpaceBetween) {
            LoftIcon(icon, size = Size.iconMd, tint = colors.textMuted)
            LoftText(line, Loft.type.label, color = colors.textSecondary, maxLines = 5)
        }
        TileSize.Large, TileSize.Huge -> Column(Modifier.fillMaxSize().padding(box.padding), Arrangement.SpaceBetween) {
            LoftIcon(icon, size = if (box.isCompact) Size.iconMd else Size.iconLg, tint = colors.textMuted)
            Column(verticalArrangement = Arrangement.spacedBy(Space.x1)) {
                LoftText(name, Loft.type.label, color = colors.textMuted)
                LoftText(line, Loft.type.body, color = colors.textSecondary, maxLines = 3)
            }
        }
    }
}

/** The smallest tile has room for a mark and a word. */
@Composable
fun IconAndName(@DrawableRes icon: Int, name: String, box: TileBox, bright: Boolean = false) {
    val colors = Loft.colors
    Column(
        Modifier.fillMaxSize().padding(horizontal = Space.x1, vertical = box.padding),
        Arrangement.spacedBy(Space.x2, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        LoftIcon(icon, size = if (box.isCompact) Size.iconMd else Space.x8, tint = if (bright) colors.textPrimary else colors.textMuted)
        LoftText(name, Loft.type.label, color = if (bright) colors.textPrimary else colors.textSecondary, align = TextAlign.Center)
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

/** Whole days of the week as thin bars. With no play time they are resting stubs. */
@Composable
fun RestingWeek(modifier: Modifier = Modifier) {
    val color = Loft.colors.textMuted
    Row(modifier, Arrangement.spacedBy(Space.x1)) {
        repeat(DAYS_IN_WEEK) {
            Box(
                Modifier
                    .weight(1f)
                    .drawBehind {
                        val height = Size.pill.toPx()
                        drawRoundRect(
                            color,
                            size = androidx.compose.ui.geometry.Size(size.width, height),
                            cornerRadius = CornerRadius(height / 2),
                            alpha = 0.5f,
                        )
                    }
                    .padding(bottom = Size.pill),
            )
        }
    }
}

private const val DAYS_IN_WEEK = 7
