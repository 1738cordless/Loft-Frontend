package dev.cordless.loft.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.roundToInt

/**
 * A pop-up menu. [anchor] is where it grows from, in root coordinates of the hands screen;
 * null means the middle. [rows] is read fresh each time, so toggles show their real value.
 */
class MenuSpec(
    val title: UiText,
    val anchor: Rect? = null,
    val onClosed: () -> Unit = {},
    rows: () -> List<RowItem>,
) {
    val list = RowListState(rows)
}

private val PlateWidth = 144.dp

/**
 * Loft's own menu. A name plate slides open from the thing you pressed, like the beam the
 * logo's f and t share, and then the menu puffs out beneath it.
 */
@Composable
fun BeamMenu(spec: MenuSpec, closing: Boolean, onGone: () -> Unit, onResult: (PadResult) -> Unit, onDismiss: () -> Unit) {
    val reduced = Loft.reduceMotion
    val beam = remember(spec) { Animatable(0f) }
    val drop = remember(spec) { Animatable(0f) }
    // Outlives a single menu: when one menu leads to another, the room behind them stays dark.
    val dim = remember { Animatable(0f) }
    LaunchedEffect(closing) { dim.animateTo(if (closing) 0f else 1f, if (closing) Motion.exit() else Motion.fast()) }
    LaunchedEffect(spec, closing) {
        when {
            closing -> {
                drop.animateTo(0f, Motion.exit())
                onGone()
            }
            reduced -> {
                beam.snapTo(1f)
                drop.animateTo(1f, Motion.fast())
            }
            else -> {
                beam.animateTo(1f, Motion.fast())
                drop.animateTo(1f, Motion.sheetIn())
            }
        }
    }
    val colors = Loft.colors
    val beamColor = colors.bgRaised
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(colors.scrim, alpha = 0.42f * dim.value) }
            .onTap { onDismiss() },
    ) {
        Column(
            Modifier
                .graphicsLayer { alpha = if (closing) drop.value else 1f }
                .layout { measurable, constraints ->
                    val margin = Size.marginHands.roundToPx()
                    val panel = measurable.measure(
                        Constraints(maxWidth = constraints.maxWidth - margin * 2, maxHeight = constraints.maxHeight - margin * 2),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) {
                        val from = spec.anchor?.center
                        val x = (from?.x ?: (constraints.maxWidth / 2f)) - panel.width / 2f
                        val y = (from?.y ?: (constraints.maxHeight / 2f)) - panel.height / 2f
                        panel.place(
                            x.roundToInt().coerceIn(margin, (constraints.maxWidth - margin - panel.width).coerceAtLeast(margin)),
                            y.roundToInt().coerceIn(margin, (constraints.maxHeight - margin - panel.height).coerceAtLeast(margin)),
                        )
                    }
                }
                .width(Size.menuWidth)
                .onTap { },
            Arrangement.spacedBy(Space.x2),
            Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .drawBehind {
                        val width = size.width * beam.value
                        val corner = CornerRadius(size.height / 2)
                        val box = androidx.compose.ui.geometry.Size(width, size.height)
                        val left = (size.width - width) / 2
                        drawRoundRect(lerp(beamColor, colors.shade, 0.3f), Offset(left, Size.lip.toPx()), box, corner)
                        drawRoundRect(beamColor, Offset(left, 0f), box, corner)
                    }
                    .height(Space.x8 + Space.x1)
                    .widthIn(min = PlateWidth)
                    .padding(horizontal = Space.x4),
                Alignment.Center,
            ) {
                LoftText(
                    spec.title.get(), Loft.type.label, Modifier.graphicsLayer { alpha = beam.value },
                )
            }
            Column(
                Modifier
                    .graphicsLayer {
                        val grown = if (reduced) 1f else 0.92f + 0.08f * drop.value
                        alpha = drop.value
                        scaleX = grown
                        scaleY = grown
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    }
                    .puffyPanel(Radius.lg)
                    .clip(RoundedCornerShape(Radius.lg)),
            ) {
                RowList(
                    spec.list, onResult, Modifier.weight(1f, fill = false), active = !closing,
                    padding = PaddingValues(Space.x3), onPanel = true,
                )
                // With two screens the stage explains the focused row; with one, the menu does it itself.
                if (LocalSingleScreen.current) {
                    LoftText(
                        spec.list.focused?.about?.get().orEmpty(), Loft.type.label,
                        Modifier.padding(start = Space.x6, end = Space.x6, bottom = Space.x4),
                        colors.textSecondary, maxLines = 2,
                    )
                }
            }
        }
    }
}
