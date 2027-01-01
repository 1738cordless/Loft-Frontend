package dev.cordless.loft.ui.screens.home

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyListState
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.SoftShadow
import dev.cordless.loft.ui.components.channel
import dev.cordless.loft.ui.components.drawSolid
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** One tab. The [icon] is left out where the names alone fill the line. [count] is left out while it is not known yet. */
class EdgeTab(val key: String, val label: String, @param:DrawableRes val icon: Int?, val hue: Color, val count: Int? = null)

/**
 * Tabs in a channel along the top of the tray. The one you are in is a raised piece in its own colour,
 * like the place you are in on the bar below. The two buttons that switch stand at both ends.
 * It can also have focus itself, reached by going up from the things below.
 */
@Composable
fun EdgeTabs(
    tabs: List<EdgeTab>, selected: Int, focused: Boolean, modifier: Modifier = Modifier,
    before: PadButton = PadButton.L1, after: PadButton = PadButton.R1, onTab: (Int) -> Unit,
) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = (selected - 1).coerceAtLeast(0))
    val reduced = Loft.reduceMotion
    LaunchedEffect(selected, tabs.size) {
        // One neighbour stays in sight, so it is clear that there is more on that side.
        val shown = list.layoutInfo.visibleItemsInfo
        val whole = shown.filter { it.offset >= 0 && it.offset + it.size <= list.layoutInfo.viewportEndOffset }
        if (shown.isEmpty() || (whole.any { it.index == selected } && whole.size == tabs.size)) return@LaunchedEffect
        val to = (selected - 1).coerceAtLeast(0)
        if (reduced) list.scrollToItem(to) else list.animateScrollToItem(to)
    }
    Box(modifier.fillMaxWidth().padding(horizontal = Size.marginHands), Alignment.TopCenter) {
        Row(
            Modifier.padding(top = Space.x3, bottom = Space.x1).channel(Radius.full).height(Size.tabs).padding(horizontal = Space.x2),
            Arrangement.spacedBy(Space.x1), Alignment.CenterVertically,
        ) {
            if (tabs.size > 1) Glyph(before, color = Loft.colors.textSecondary)
            LazyRow(
                Modifier.weight(1f, fill = false).fadeEnds(list), list, PaddingValues(vertical = Size.dot),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                itemsIndexed(tabs, key = { _, tab -> tab.key }) { index, tab -> Tab(tab, index == selected, focused && index == selected) { onTab(index) } }
            }
            if (tabs.size > 1) Glyph(after, color = Loft.colors.textSecondary)
        }
    }
}

/** Names that go on beyond the end of the channel dissolve there instead of being cut in half. */
private fun Modifier.fadeEnds(list: LazyListState): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val deep = Space.x8.toPx() / size.width
        val before = if (list.canScrollBackward) Color.Transparent else Color.Black
        val after = if (list.canScrollForward) Color.Transparent else Color.Black
        if (before == after && before == Color.Black) return@drawWithContent
        drawRect(Brush.horizontalGradient(0f to before, deep to Color.Black, 1f - deep to Color.Black, 1f to after), blendMode = BlendMode.DstIn)
    }

@Composable
private fun Tab(tab: EdgeTab, here: Boolean, focused: Boolean, onTap: () -> Unit) {
    val colors = Loft.colors
    val shade = colors.shade
    val shown by animateFloatAsState(if (here) 1f else 0f, Motion.base(), label = "tab face")
    val mark by animateColorAsState(if (here) colors.solidInk(tab.hue) else colors.ringFor(tab.hue), Motion.base(), label = "tab mark")
    val word by animateColorAsState(if (here) colors.solidInk(tab.hue) else colors.textPrimary, Motion.base(), label = "tab word")
    val number by animateColorAsState(if (here) colors.solidInk(tab.hue) else colors.textMuted, Motion.base(), label = "tab number")
    Row(
        Modifier.fillMaxHeight().focusTarget(focused, Radius.full, scale = 1f).onTap(onTap = onTap).semantics { role = Role.Tab; selected = here }
            .drawBehind {
                if (shown <= 0f) return@drawBehind
                val corner = size.height / 2
                with(SoftShadow) { softShadow(Rect(0f, Size.rim.toPx(), size.width, size.height + Size.rim.toPx()), corner, Space.x1.toPx(), shade, shown * 0.4f) }
                drawSolid(corner, colors, tab.hue, shown)
            }
            // Names without icons are the longer rows, and all of them should be in sight.
            .padding(horizontal = if (tab.icon == null) Space.x2 else Space.x3),
        Arrangement.spacedBy(Size.dot), Alignment.CenterVertically,
    ) {
        tab.icon?.let { LoftIcon(it, size = Size.iconSm, tint = mark) }
        LoftText(tab.label, Loft.type.label, color = word)
        tab.count?.let { LoftText(it.toString(), Loft.type.label, color = number) }
    }
}
