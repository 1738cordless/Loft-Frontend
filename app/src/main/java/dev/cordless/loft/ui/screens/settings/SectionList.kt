package dev.cordless.loft.ui.screens.settings

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.FocusOutlineHost
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/**
 * The sections. With [beside] set they stay on screen next to the open section's rows, where a small
 * bar marks the one that is open while the outline is among the rows.
 */
@Composable
fun SectionList(
    model: SettingsModel,
    onResult: (PadResult) -> Unit,
    modifier: Modifier,
    active: Boolean,
    beside: Boolean,
) {
    val list = rememberLazyListState()
    val focus = Section.entries.indexOf(model.shown)
    val reduced = Loft.reduceMotion
    LaunchedEffect(focus) { list.keepInView(focus, reduced) }
    FocusOutlineHost(modifier, active) {
        LazyColumn(state = list, contentPadding = PaddingValues(Space.x2), verticalArrangement = Arrangement.spacedBy(Space.x2)) {
            itemsIndexed(Section.entries, key = { _, section -> section.name }) { index, section ->
                SectionRow(
                    section,
                    focused = active && index == focus,
                    isOpen = beside && model.level != Level.Sections && index == focus,
                    quiet = beside && model.level != Level.Sections && index != focus,
                    showCaret = !beside,
                    hasNews = section == Section.Updates && model.host.updateReady,
                ) { onResult(model.open(section)) }
            }
        }
    }
}

@Composable
private fun SectionRow(
    section: Section,
    focused: Boolean,
    isOpen: Boolean,
    quiet: Boolean,
    showCaret: Boolean,
    hasNews: Boolean,
    onTap: () -> Unit,
) {
    val colors = Loft.colors
    val lit = (focused && LocalPadInUse.current) || isOpen
    val fill by animateColorAsState(
        if (lit) colors.surfaceFocused else colors.surfaceFocused.copy(alpha = 0f), Motion.fast(), label = "section fill",
    )
    val tone by animateColorAsState(if (quiet) colors.textSecondary else colors.textPrimary, Motion.fast(), label = "section text")
    val mark by animateFloatAsState(if (isOpen) 1f else 0f, Motion.base(), label = "open mark")
    Row(
        Modifier
            .fillMaxWidth()
            .focusTarget(focused, Radius.sm, scale = 1f)
            .drawBehind {
                drawRoundRect(fill, cornerRadius = CornerRadius(Radius.sm.toPx()))
                val width = Size.pill.toPx()
                val height = Space.x4.toPx() * mark
                drawRoundRect(
                    colors.textPrimary, Offset(0f, (size.height - height) / 2), DrawSize(width, height), CornerRadius(width / 2),
                )
            }
            .onTap { onTap() }
            .heightIn(min = Size.touch)
            .padding(horizontal = Space.x3, vertical = Space.x2),
        Arrangement.spacedBy(Space.x3),
        Alignment.CenterVertically,
    ) {
        LoftIcon(section.icon, tint = colors.textSecondary)
        LoftText(stringResource(section.label), Loft.type.body, Modifier.weight(1f), tone)
        if (hasNews) Box(Modifier.size(Space.x2).drawBehind { drawCircle(colors.accentLamp) })
        if (showCaret) LoftIcon(R.drawable.ic_caret_right, size = Size.iconXs, tint = colors.textMuted)
    }
}

/** Scrolls just enough to leave one whole row visible beyond [index]. */
private suspend fun LazyListState.keepInView(index: Int, jump: Boolean) {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        scrollToItem((index - 1).coerceAtLeast(0))
        return
    }
    val overTop = item.offset - item.size - layoutInfo.viewportStartOffset
    val overBottom = item.offset + item.size * 2 - layoutInfo.viewportEndOffset
    val by = when {
        overTop < 0 -> overTop
        overBottom > 0 -> overBottom
        else -> return
    }.toFloat()
    if (jump) scrollBy(by) else animateScrollBy(by, Motion.focus())
}
