package dev.cordless.loft.ui.screens.settings

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.KeyCap
import dev.cordless.loft.ui.components.LocalOnTouch
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LocalPageEnds
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.revealFocus
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.pageFoot
import dev.cordless.loft.ui.components.tray
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.LocalGuidance
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlin.math.abs
import kotlinx.coroutines.flow.first

/** Keep the hint strip outside the scrolling viewport, even halfway through a long list. */
@Composable
internal fun SettingsHands(model: SettingsModel, onResult: (PadResult) -> Unit, back: () -> Unit, modifier: Modifier) {
    val active = LocalHandsActive.current && !model.editingKey
    val panel = if (LocalSingleScreen.current) {
        modifier.padding(top = Size.statusRow).padding(horizontal = Size.barMargin).tray(Radius.lg, open = true)
    } else modifier
    FocusArea(panel.padding(bottom = pageFoot), active) {
        val target = model.destination
        TakeTurns(target, Modifier.fillMaxSize(), contentKey = { it.key }) { page ->
            val live = active && page.key == target.key
            Column(Modifier.fillMaxSize().padding(horizontal = Size.marginHands)) {
                PageTitle(page, live, back) { onResult(model.step(it)) }
                val reader = page.reader
                if (reader != null) {
                    CompositionLocalProvider(LocalPageEnds provides PaddingValues()) {
                        ReadingPane(model.readingOf(reader), live, Modifier.fillMaxSize()) { ReaderText(reader) }
                    }
                } else {
                    SettingsList(model, page, live, onResult)
                }
            }
        }
    }
}

@Composable
private fun PageTitle(page: SettingsPage, active: Boolean, back: () -> Unit, step: (Int) -> Unit) {
    val title = page.picker?.label?.get() ?: stringResource(page.reader?.title ?: page.section?.label ?: R.string.place_settings)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = Size.touch).then(if (active) Modifier.onTap { back() } else Modifier),
            Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
        ) {
            LoftIcon(R.drawable.ic_caret_left, tint = Loft.colors.textSecondary, description = stringResource(R.string.hint_back))
            LoftText(title, Loft.type.title)
        }
        val section = page.section
        if (section != null && page.picker == null && page.reader == null && LocalGuidance.current) {
            for (by in listOf(-1, 1)) {
                val canTurn = active && section.ordinal + by in Section.entries.indices
                Box(Modifier.size(Size.touch).then(if (canTurn) Modifier.onTap { step(by) } else Modifier), Alignment.Center) {
                    if (section.ordinal + by in Section.entries.indices) KeyCap(if (by < 0) PadButton.L1 else PadButton.R1)
                }
            }
        }
    }
}

@Composable
private fun SettingsList(model: SettingsModel, page: SettingsPage, active: Boolean, result: (PadResult) -> Unit) =
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val picker = page.picker
        val rows = page.list.items
        val focus = page.focus
        val start = remember(page.key) { model.positionOf(page) }
        val list = rememberLazyListState(start.first, start.second)
        DisposableEffect(list) {
            onDispose { model.rememberPosition(page, list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset) }
        }
        val reduced = Loft.reduceMotion
        val pad = LocalPadInUse.current
        val count = picker?.options?.size ?: rows.size
        val compact = maxHeight < Size.row * Section.entries.size + Space.x8
        val valueWidth = maxWidth * 0.42f
        val touch = LocalOnTouch.current
        LaunchedEffect(active, focus, pad, maxHeight, count, reduced) {
            if (active && focus >= 0 && pad) list.revealFocus(focus, reduced)
        }
        // Reopening a page or tapping Back is not a swipe. Transfer focus only after a real drag.
        LaunchedEffect(active, list, pad) {
            if (!active) return@LaunchedEffect
            list.interactionSource.interactions.collect { event ->
                if (event is DragInteraction.Start) touch()
                if (event !is DragInteraction.Stop || pad) return@collect
                snapshotFlow { list.isScrollInProgress }.first { !it }
                val info = list.layoutInfo
                val current = page.list.items
                val nearest = info.visibleItemsInfo.filter {
                    it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset &&
                        (picker != null || current.getOrNull(it.index)?.enabled == true)
                }.minByOrNull { abs(it.index - page.focus) }
                if (nearest != null && nearest.index != page.focus) model.pointAt(page, nearest.index)
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(), state = list, userScrollEnabled = active,
            contentPadding = PaddingValues(vertical = Space.x2),
        ) {
            items(count, key = { if (picker == null) rows[it].id else it }) { index ->
                val row = picker ?: rows[index]
                val group = groupOf(row.id)
                val first = index == 0 || (picker == null && groupOf(rows[index - 1].id) != group)
                val last = index == count - 1 || (picker == null && groupOf(rows[index + 1].id) != group)
                val option = index.takeIf { picker != null }
                Column {
                    if (first && index > 0) GroupBreak(group, page.section != null, compact)
                    SettingLine(
                        row, option, first, last, compact, valueWidth,
                        category = page.section == null, focused = active && index == focus,
                        held = page.list.held?.id == row.id,
                        tap = if (active && row.enabled) ({ result(model.tap(page, row.id, option)) }) else null,
                        adjust = { action -> if (active && page.list.held?.id == row.id) result(model.onPad(action)) },
                    )
                }
            }
        }
    }
