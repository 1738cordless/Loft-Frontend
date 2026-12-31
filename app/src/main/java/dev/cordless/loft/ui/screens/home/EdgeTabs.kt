package dev.cordless.loft.ui.screens.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.ScreenEdge
import dev.cordless.loft.ui.components.edgeBar
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.puffyPanel
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.screens.home.widgets.asWordFace
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** One tab. [count] is left out while it is not known yet. */
class EdgeTab(val key: String, val label: String, @param:DrawableRes val icon: Int, val hue: Color, val count: Int? = null)

/**
 * Tabs on a bar that grows out of the top edge. The one you are in is a solid block in its own colour,
 * like the place you are in on the dock. L and R stand at both ends, because they are what switches.
 * It can also have focus itself, reached by going up from the things below.
 */
@Composable
fun EdgeTabs(tabs: List<EdgeTab>, selected: Int, focused: Boolean, modifier: Modifier = Modifier, onTab: (Int) -> Unit) {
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
            // Sharing one screen, the tabs stand below the stage, where there is no edge to grow from.
            (if (LocalSingleScreen.current) Modifier.puffyPanel(Radius.lg) else Modifier.edgeBar(ScreenEdge.TopCenter)).height(Size.tabs).padding(horizontal = Space.x3),
            Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
        ) {
            if (tabs.size > 1) Glyph(PadButton.L1, color = Loft.colors.textSecondary)
            LazyRow(
                Modifier.weight(1f, fill = false), list, PaddingValues(vertical = Space.x2),
                horizontalArrangement = Arrangement.spacedBy(Space.x1),
            ) {
                itemsIndexed(tabs, key = { _, tab -> tab.key }) { index, tab -> Tab(tab, index == selected, focused && index == selected) { onTab(index) } }
            }
            if (tabs.size > 1) Glyph(PadButton.R1, color = Loft.colors.textSecondary)
        }
    }
}

@Composable
private fun Tab(tab: EdgeTab, here: Boolean, focused: Boolean, onTap: () -> Unit) {
    val colors = Loft.colors
    val solid = tab.hue.asWordFace()
    val face by animateColorAsState(if (here) solid else solid.copy(alpha = 0f), Motion.base(), label = "tab face")
    val mark by animateColorAsState(if (here) Color.White else colors.ringFor(tab.hue), Motion.base(), label = "tab mark")
    val word by animateColorAsState(if (here) Color.White else colors.textPrimary, Motion.base(), label = "tab word")
    val number by animateColorAsState(if (here) Color.White else colors.textMuted, Motion.base(), label = "tab number")
    Row(
        Modifier.fillMaxHeight().focusTarget(focused, Radius.md, scale = 1f).onTap(onTap = onTap).semantics { role = Role.Tab; selected = here }
            .drawBehind {
                val lip = Size.lip.toPx() * 2
                val block = androidx.compose.ui.geometry.Size(size.width, size.height - lip)
                val corner = CornerRadius(Radius.md.toPx())
                if (face.alpha > 0f) {
                    drawRoundRect(lerp(face, Color.Black, 0.25f).copy(alpha = face.alpha), Offset(0f, lip), block, corner)
                    drawRoundRect(face, size = block, cornerRadius = corner)
                }
            }
            .padding(horizontal = Size.gap),
        Arrangement.spacedBy(Size.dot), Alignment.CenterVertically,
    ) {
        LoftIcon(tab.icon, size = Size.iconSm, tint = mark)
        LoftText(tab.label, Loft.type.label, color = word)
        tab.count?.let { LoftText(it.toString(), Loft.type.label, color = number) }
    }
}
