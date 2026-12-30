package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

private val LineWidth = 420.dp
private const val WORDMARK_SHAPE = 96f / 50.4f

/** The part of the stage that is clear of the status row and the hints. */
@Composable
fun StageArea(content: @Composable () -> Unit) {
    Box(
        Modifier.fillMaxSize().padding(LocalStageInsets.current).padding(horizontal = Size.marginStage),
        Alignment.Center,
    ) { content() }
}

/**
 * A calm poster: a mark, a name and one line. With a stage of its own it stands centred; sharing one
 * screen, the mark sits beside the words because there is only a strip of height.
 */
@Composable
fun Poster(title: String, line: String, art: @Composable (size: Dp) -> Unit) {
    StageArea {
        if (LocalSingleScreen.current) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.x6), verticalAlignment = Alignment.CenterVertically) {
                art(72.dp)
                Column(Modifier.widthIn(max = LineWidth)) {
                    LoftText(title, Loft.type.display)
                    LoftText(line, Loft.type.body, color = Loft.colors.textSecondary, maxLines = 2)
                }
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                art(112.dp)
                LoftText(title, Loft.type.display, Modifier.padding(top = Space.x6))
                LoftText(
                    line, Loft.type.body, Modifier.padding(top = Space.x2).widthIn(max = LineWidth),
                    Loft.colors.textSecondary, maxLines = 3, align = TextAlign.Center,
                )
            }
        }
    }
}

/** A poster whose mark is one of Loft's icons. */
@Composable
fun IconPoster(icon: Int, title: String, line: String, hue: Color = Loft.colors.accent) = Poster(title, line) { size ->
    IconPlate(icon, hue, size)
}

/** The resting brand moment, for when there is nothing better to show. */
@Composable
fun WordmarkPoster(line: String) {
    val single = LocalSingleScreen.current
    StageArea {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (single) Space.x3 else Space.x8),
        ) {
            Image(
                painterResource(R.drawable.loft_wordmark), null,
                Modifier.weight(1f, fill = false).width(if (single) 104.dp else 208.dp).aspectRatio(WORDMARK_SHAPE),
                colorFilter = ColorFilter.tint(Loft.colors.textPrimary),
            )
            LoftText(line, Loft.type.body, Modifier.widthIn(max = LineWidth), Loft.colors.textSecondary, maxLines = 2, align = TextAlign.Center)
        }
    }
}
