package dev.cordless.loft.ui.screens.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadHandler
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.pageFoot
import dev.cordless.loft.ui.components.puffyPanel
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.flow.first

/** Where a scroll of [by] from [from] ends, kept inside the text. */
fun scrollTarget(from: Int, by: Int, max: Int): Int = (from.coerceIn(0, max) + by).coerceIn(0, max)

/** A page the controller scrolls: up and down by a quarter of what is visible, L2 and R2 by a page. */
@Stable
class ReadingState : PadHandler {
    val scroll = ScrollState(0)
    var target by mutableIntStateOf(0)

    override fun onPad(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up -> move(-1, STEP)
        PadAction.Down -> move(1, STEP)
        PadAction.PrevPage -> move(-1, PAGE)
        PadAction.NextPage -> move(1, PAGE)
        else -> PadResult.Ignored
    }

    private fun move(way: Int, share: Float): PadResult {
        val visible = scroll.viewportSize
        if (visible == 0) return PadResult.Quiet
        val next = scrollTarget(target, way * (visible * share).toInt(), scroll.maxValue)
        if (next == target) return PadResult.Edge
        target = next
        return PadResult.Moved
    }

    private companion object {
        const val STEP = 0.25f
        const val PAGE = 0.9f
    }
}

/** A panel of text or facts. While [active], it carries the focus outline and the controller scrolls it. */
@Composable
fun ReadingPane(
    state: ReadingState,
    active: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val reduced = Loft.reduceMotion
    LaunchedEffect(state, state.target, reduced) {
        if (state.scroll.value == state.target) return@LaunchedEffect
        if (reduced) state.scroll.scrollTo(state.target) else state.scroll.animateScrollTo(state.target, Motion.focus())
    }
    // After a finger has scrolled, the controller carries on from where the text came to rest.
    LaunchedEffect(state) {
        state.scroll.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Stop) {
                snapshotFlow { state.scroll.isScrollInProgress }.first { !it }
                state.target = state.scroll.value
            }
        }
    }
    val thumb = Loft.colors.textMuted
    FocusArea(modifier.padding(Space.x2), active) {
        Box(
            Modifier
                .fillMaxSize()
                .focusTarget(active, Radius.md, scale = 1f)
                .puffyPanel(Radius.md)
                .clip(Shapes.md)
                .drawWithContent {
                    drawContent()
                    val max = state.scroll.maxValue
                    if (max == 0 || max == Int.MAX_VALUE) return@drawWithContent
                    val track = size.height - Space.x6.toPx()
                    val length = track * size.height / (size.height + max)
                    val top = Space.x3.toPx() + (track - length) * state.scroll.value / max
                    val width = Size.pill.toPx()
                    drawRoundRect(
                        thumb,
                        topLeft = Offset(size.width - width - Space.x1.toPx(), top),
                        size = DrawSize(width, length),
                        cornerRadius = CornerRadius(width / 2),
                    )
                },
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(state.scroll)
                    .padding(Space.x4, Space.x3, Space.x4, Space.x3 + pageFoot),
                Arrangement.spacedBy(Space.x3),
                content = content,
            )
        }
    }
}
