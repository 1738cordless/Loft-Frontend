package dev.cordless.loft.ui.components

import androidx.compose.foundation.layout.offset
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** One tab beside a page. With a [note] it wears a small dot, for something new behind it. */
@Immutable
class RailTab(val key: String, val label: UiText, @param:DrawableRes val icon: Int, val hue: Color? = null, val note: Boolean = false)

/**
 * The tabs of a page, down its left side. The one you are in is a lit piece in the accent, and the others wait
 * beside it as quiet ones. L and R stand at both ends, because they turn the tabs from anywhere on the page;
 * going left past the page puts the cursor on the tabs themselves. With [names] each one says what it is.
 */
@Composable
internal fun SideRail(
    tabs: List<RailTab>,
    selected: Int,
    focused: Boolean,
    names: Boolean,
    modifier: Modifier = Modifier,
    caps: Boolean = dev.cordless.loft.ui.theme.LocalGuidance.current,
    onStep: (Int) -> Unit = {},
    onTab: (Int) -> Unit,
) {
    if (names) {
        // With names there is no room above and below, so the keys sit on the corners, as they do on the dock.
        Box(modifier) {
            Column(verticalArrangement = Arrangement.spacedBy(Size.dot)) { Tabs(tabs, selected, focused, true, onTab) }
            if (caps) {
                KeyCap(PadButton.L1, Modifier.align(Alignment.TopStart).offset(-Space.x2, -Space.x4 - Size.rim).onTap { onStep(-1) })
                KeyCap(PadButton.R1, Modifier.align(Alignment.BottomStart).offset(-Space.x2, Space.x4 + Size.rim).onTap { onStep(1) })
            }
        }
        return
    }
    Column(modifier, Arrangement.spacedBy(Space.x2), Alignment.CenterHorizontally) {
        if (caps) KeyCap(PadButton.L1, Modifier.onTap { onStep(-1) })
        Tabs(tabs, selected, focused, false, onTab)
        if (caps) KeyCap(PadButton.R1, Modifier.onTap { onStep(1) })
    }
}

@Composable
private fun Tabs(tabs: List<RailTab>, selected: Int, focused: Boolean, named: Boolean, onTab: (Int) -> Unit) = tabs.forEachIndexed { index, tab ->
    key(tab.key) { Tab(tab, index == selected, focused && index == selected, named) { onTab(index) } }
}

@Composable
private fun Tab(tab: RailTab, here: Boolean, focused: Boolean, named: Boolean, onTap: () -> Unit) {
    val colors = Loft.colors
    val name = tab.label.get()
    val lit by animateFloatAsState(if (here) 1f else 0f, Motion.base(), label = "rail tab")
    val ink by animateColorAsState(if (here) colors.onSolid else colors.textPrimary, Motion.base(), label = "rail name")
    val mark by animateColorAsState(if (here) colors.onSolid else colors.ringFor(tab.hue ?: colors.accent), Motion.base(), label = "rail mark")
    val radius = Radius.md
    val face = Modifier.focusTarget(focused, radius, scale = 1f).onTap(onTap = onTap)
        .semantics { role = Role.Tab; selected = here; contentDescription = name }
        .then(if (named) Modifier else Modifier.piece(radius, Lift.Low))
        .drawBehind { if (lit > 0f) drawSolid(radius.toPx().coerceAtMost(size.minDimension / 2), colors, colors.accent, lit) }
    if (!named) {
        Box(Modifier.size(RailSize.tab).then(face), Alignment.Center) {
            LoftIcon(tab.icon, size = Size.iconMd, tint = mark)
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().height(RailSize.row).then(face).padding(horizontal = Space.x3),
        Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
    ) {
        LoftIcon(tab.icon, size = Size.iconMd, tint = mark)
        LoftText(name, Loft.type.body, Modifier.weight(1f), ink)
        if (tab.note) Box(Modifier.size(Size.dot + Size.rim).drawBehind { drawCircle(if (here) colors.onSolid else colors.accentLamp) })
    }
}

internal object RailSize {
    val tab = 44.dp
    val row = 43.dp

    /** What the tabs take from the side of a page. */
    val room = 52.dp

    /** Only visible pieces have gaps between them. A bare rail reserves no shoulder keys. */
    fun high(tabs: Int, caps: Boolean): Dp {
        if (tabs == 0) return 0.dp
        val bare = tab * tabs + Space.x2 * (tabs - 1)
        return if (caps) bare + (Size.iconSm + Space.x2) * 2 else bare
    }
}
