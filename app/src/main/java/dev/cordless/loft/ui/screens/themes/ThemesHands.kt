package dev.cordless.loft.ui.screens.themes

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.LocalDrift
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.Ground
import dev.cordless.loft.ui.components.SmallCard
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.pageFoot
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.titleNow
import dev.cordless.loft.ui.screens.home.EdgeTab
import dev.cordless.loft.ui.screens.home.EdgeTabs
import dev.cordless.loft.ui.screens.home.widgets.isFilm
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.InTheme
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

@Composable
internal fun ThemesHands(model: ThemesModel, finish: (PadResult) -> Unit, press: (PadAction) -> Unit, noteOn: (Control) -> UiText?, modifier: Modifier) =
    // Keep scrolling controls out of the hint strip, including rows partway through a scroll.
    FocusArea(modifier.padding(bottom = pageFoot), LocalHandsActive.current) {
        // Keep the exact viewport when the editor replaces the grid, including partial rows.
        val grid = rememberLazyGridState()
        TakeTurns(model.isMaking, Modifier.fillMaxSize()) { editing ->
            if (editing) Maker(model, finish, press, noteOn) else Gallery(model, grid, finish)
        }
    }

@Composable
private fun Gallery(model: ThemesModel, grid: LazyGridState, finish: (PadResult) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val themes = model.themes
    val columns = ((maxWidth - Size.marginHands * 2 + Space.x3) / (Size.feature + Space.x8 + Space.x3)).toInt().coerceIn(2, 6)
    SideEffect { model.columns = columns }
    val focus = model.focus
    val target = (focus - GalleryActions.size + 1).coerceAtLeast(0)
    val editing = model.isMaking
    val reduced = Loft.reduceMotion
    LaunchedEffect(editing, focus, columns, maxHeight, reduced) {
        if (editing) return@LaunchedEffect
        val info = grid.layoutInfo
        val at = info.visibleItemsInfo.firstOrNull { it.index == target }
        val room = info.viewportEndOffset - info.afterContentPadding
        if (at != null) {
            grid.revealBy(revealDistance(at.offset.y, at.size.height, room), reduced)
        } else {
            // One more row below the fold should enter at the bottom, not fly to the top.
            val last = info.visibleItemsInfo.lastOrNull()
            if (last != null && last.index > 0 && target - last.index in 1..columns) {
                grid.revealBy(revealDistance(last.offset.y + last.size.height + info.mainAxisItemSpacing, last.size.height, room), reduced)
            } else if (!reduced && grid.firstVisibleItemIndex - target in 1..columns) {
                grid.animateScrollToItem(target)
            } else grid.scrollToItem(target)
        }
    }
    fun open(index: Int) {
        if (model.isMaking) return
        model.focusOn(index)
        finish(model.open())
    }
    LazyVerticalGrid(
        GridCells.Fixed(columns), Modifier.fillMaxSize(), grid, PaddingValues(Size.marginHands, Space.x3, Size.marginHands, Space.x4),
        verticalArrangement = Arrangement.spacedBy(Space.x3), horizontalArrangement = Arrangement.spacedBy(Space.x3),
    ) {
        item(key = "actions", span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x3)) {
                GalleryActions.forEachIndexed { index, slot ->
                    val icon = when (slot) {
                        Slot.New -> R.drawable.ic_plus
                        Slot.Code -> R.drawable.ic_external
                        else -> R.drawable.ic_palette
                    }
                    Row(
                        Modifier.weight(1f).height(Size.touch).focusTarget(index == focus, Radius.md, scale = 1f)
                            .piece(Radius.md).onTap { open(index) }.padding(horizontal = Space.x1),
                        Arrangement.spacedBy(Space.x1, Alignment.CenterHorizontally), Alignment.CenterVertically,
                    ) {
                        LoftIcon(icon, size = Size.iconSm, tint = Loft.colors.focusRing)
                        LoftText(slot.title(), Loft.type.label)
                    }
                }
            }
        }
        items(themes.size, key = { "wear:${themes[it].id}" }) { index ->
            val theme = themes[index]
            val place = index + GalleryActions.size
            val mark = when (theme.id) {
                model.inUse.id -> R.drawable.ic_check
                model.waiting -> R.drawable.ic_clock
                else -> null
            }
            Card(theme, place == focus, mark, model.isChanged(theme)) { open(place) }
        }
    }
}

@Composable
internal fun Slot.title(): String = when (this) {
    is Slot.Wear -> theme.titleNow()
    Slot.New -> stringResource(R.string.theme_new)
    Slot.Customize -> stringResource(R.string.theme_customise)
    Slot.Code -> stringResource(R.string.start_code)
}

/** A strip of the platform shelf on the actual ground, not a generic palette chip. */
@Composable
private fun Card(theme: ThemeRecipe, focused: Boolean, @DrawableRes mark: Int?, isChanged: Boolean, onTap: () -> Unit) = Column(
    Modifier.fillMaxWidth().focusTarget(focused, Radius.md, scale = 1f).piece(Radius.md).onTap(onTap = onTap)
        .semantics { selected = mark == R.drawable.ic_check }.padding(Space.x1),
    Arrangement.spacedBy(Space.x1), Alignment.CenterHorizontally,
) {
    CompositionLocalProvider(LocalDrift provides (LocalDrift.current && focused && !Loft.reduceMotion)) {
        InTheme(theme) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(Size.feature).clip(Shapes.sm), Alignment.Center) {
                Ground(isTop = false)
                val side = minOf(maxWidth * 0.4f, maxHeight * 0.68f)
                Row(horizontalArrangement = Arrangement.spacedBy(side * 0.18f), verticalAlignment = Alignment.CenterVertically) {
                    SmallCard("ps2", theme, side * 0.56f, isHeld = false)
                    OutlinePreview(theme, side)
                    SmallCard("n64", theme, side * 0.56f, isHeld = false)
                }
            }
        }
    }
    Row(Modifier.height(Space.x6).padding(horizontal = Space.x1), Arrangement.spacedBy(Space.x1), Alignment.CenterVertically) {
        if (mark != null) LoftIcon(mark, size = Size.iconXs, tint = Loft.colors.focusRing)
        LoftText(theme.titleNow(), Loft.type.label, Modifier.weight(1f, fill = false))
        if (isChanged) LoftIcon(R.drawable.ic_rename, size = Size.iconXs, tint = Loft.colors.textSecondary, description = stringResource(R.string.theme_changed))
    }
}

@Composable
private fun Maker(model: ThemesModel, finish: (PadResult) -> Unit, press: (PadAction) -> Unit, noteOn: (Control) -> UiText?) = Column(Modifier.fillMaxSize()) {
    MakerBar(model, { if (model.isMaking) press(it) }) { if (model.isMaking) finish(model.show(it, keepCategories = false)) }
    val slide = with(LocalDensity.current) { Motion.TabSlide.toPx() } * model.tabDirection
    val page = MakerPage(model.tab, model.rows, model.inUse)
    TakeTurns(page, Modifier.weight(1f).fillMaxWidth(), way = { Offset(slide, 0f) }, contentKey = { it.tab }) { shown ->
        MakerList(shown, model, finish, noteOn)
    }
}

/** The departing tab keeps its own controls and scroll position until it has faded out. */
private data class MakerPage(val tab: MakerTab, val rows: List<MakerRow>, val recipe: ThemeRecipe)

@Composable
private fun MakerList(page: MakerPage, model: ThemesModel, finish: (PadResult) -> Unit, noteOn: (Control) -> UiText?) {
    val active = model.isMaking && page.tab == model.tab
    val rows = page.rows
    val selected = model.row
    val list = rememberLazyListState(initialFirstVisibleItemIndex = selected)
    val reduced = Loft.reduceMotion
    LaunchedEffect(active, selected, model.onCategories, rows.size, pageFoot, reduced) {
        if (active) list.reveal(selected, reduced)
    }
    LazyColumn(
        Modifier.fillMaxSize(), list, PaddingValues(Size.marginHands, Space.x2, Size.marginHands, Space.x3),
        verticalArrangement = Arrangement.spacedBy(Space.x2),
    ) {
        itemsIndexed(rows, key = { _, row -> row.id }) { index, row ->
            Column {
                row.group?.takeIf { rows.getOrNull(index - 1)?.group != it }?.let { Heading(stringResource(it), isFirst = index == 0) }
                val note = noteOn(row.control)?.get()
                Line(row, page.recipe, active && !model.onCategories && index == selected, model.isChanged(row), note) { next ->
                    if (model.isMaking && model.tab == page.tab) finish(model.set(index, next))
                }
            }
        }
    }
}

/** Keep both exits outside the scrolling list, even when shell hints are off. */
@Composable
private fun MakerBar(model: ThemesModel, press: (PadAction) -> Unit, select: (Int) -> Unit) =
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Size.marginHands)) {
        val wide = maxWidth >= Size.sheetWidth + Size.touch * 6
        val stacked = maxWidth < Size.sheetWidth
        val index = model.tab.ordinal
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MakerAction(PadButton.B, stringResource(R.string.hint_back), stacked) { press(PadAction.Back) }
            if (wide) {
                EdgeTabs(
                    MakerTab.entries.map { EdgeTab(it.name, stringResource(it.label), null, BoxHues.Look) },
                    index, model.onCategories, Modifier.weight(1f), onTab = select,
                )
            } else {
                Row(
                    Modifier.weight(1f).padding(Space.x2)
                        .focusTarget(model.onCategories, Radius.bar, scale = 1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(Size.touch).onTap { select(index - 1) }, Alignment.Center) { Glyph(PadButton.L1) }
                    Box(Modifier.weight(1f).height(Size.touch).onTap { select(index) }, Alignment.Center) {
                        LoftText(stringResource(model.tab.label), Loft.type.label)
                    }
                    Box(Modifier.size(Size.touch).onTap { select(index + 1) }, Alignment.Center) { Glyph(PadButton.R1) }
                }
            }
            MakerAction(PadButton.R2, stringResource(R.string.maker_save), stacked) { press(PadAction.NextPage) }
        }
    }

@Composable
private fun MakerAction(button: PadButton, label: String, stacked: Boolean, activate: () -> Unit) {
    val action = Modifier.height(Size.touch).piece(if (stacked) Radius.md else Radius.bar).onTap(onTap = activate)
    if (stacked) {
        Column(action.padding(horizontal = Space.x2), Arrangement.Center, Alignment.CenterHorizontally) {
            Glyph(button)
            LoftText(label, Loft.type.label)
        }
    } else {
        Row(action.padding(horizontal = Space.x3), Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
            Glyph(button)
            LoftText(label, Loft.type.label)
        }
    }
}

/** What the rows below have in common. */
@Composable
private fun Heading(words: String, isFirst: Boolean) =
    LoftText(words, Loft.type.label, Modifier.padding(start = Space.x1, top = if (isFirst) 0.dp else Space.x3, bottom = Space.x2), Loft.colors.textSecondary)

/** Keep a fully visible item still. Align oversized items at the leading edge. */
internal fun revealDistance(offset: Int, size: Int, room: Int): Int =
    offset - offset.coerceIn(0, (room - size).coerceAtLeast(0))

private suspend fun ScrollableState.revealBy(distance: Int, reduced: Boolean) {
    if (distance == 0) return
    if (reduced) scrollBy(distance.toFloat()) else animateScrollBy(distance.toFloat(), Motion.fast())
}

/** Use measured heights: a strip with a heading can be twice the height of an ordinary row. */
internal suspend fun LazyListState.reveal(row: Int, reduced: Boolean) {
    val info = layoutInfo
    val at = info.visibleItemsInfo.firstOrNull { it.index == row }
    val room = info.viewportEndOffset - info.afterContentPadding
    val last = info.visibleItemsInfo.lastOrNull()
    when {
        at != null -> revealBy(revealDistance(at.offset, at.size, room), reduced)
        // Presets all have the same width. A step to the right need only move one place.
        info.orientation == Orientation.Horizontal && last != null && row == last.index + 1 ->
            revealBy(revealDistance(last.offset + last.size + info.mainAxisItemSpacing, last.size, room), reduced)
        reduced -> scrollToItem(row)
        else -> animateScrollToItem(row)
    }
}

/** Each choice is a shelf of live presets. Continuous adjustments and actions stay compact. */
@Composable
private fun Line(row: MakerRow, recipe: ThemeRecipe, focused: Boolean, isChanged: Boolean, note: String?, onSet: (ThemeRecipe?) -> Unit) {
    val control = row.control
    if (control is Control.Pick) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().height(Space.x8).padding(horizontal = Space.x1), verticalAlignment = Alignment.CenterVertically) {
                RowName(row, isChanged, Modifier.weight(1f))
                if (control.selected < 0) LoftText(stringResource(R.string.theme_accent_own), Loft.type.label, color = Loft.colors.textSecondary)
            }
            PresetShelf(control, recipe, focused, onSet)
        }
        return
    }
    val value = note ?: valueOf(control)
    Row(
        Modifier.fillMaxWidth().height(Size.row + Space.x2).focusTarget(focused, Radius.md, scale = 1f)
            .piece(Radius.md).onTap { onSet(control.pressed()) }.padding(start = Space.x4, end = Space.x3),
        Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            RowName(row, isChanged)
            if (value != null) LoftText(value, Loft.type.label, color = Loft.colors.textSecondary)
        }
        ControlView(control, recipe, onSet)
    }
}

/** The name of a row, with a dot in the accent behind it while it is not how the theme came. */
@Composable
private fun RowName(row: MakerRow, isChanged: Boolean, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
    LoftText(stringResource(row.label), Loft.type.body)
    val changed = stringResource(R.string.theme_changed)
    if (isChanged) Box(Modifier.size(Size.dot).semantics { contentDescription = changed }.background(Loft.colors.focusRing, CircleShape))
}

@Composable
private fun valueOf(control: Control): String? = when (control) {
    is Control.Pick -> stringResource(control.names.getOrNull(control.selected) ?: R.string.theme_accent_own)
    is Control.Steps -> stringResource(R.string.theme_of_steps, control.value, control.most)
    is Control.Picture -> stringResource(if (control.name == null) R.string.theme_picture_none else if (isFilm(control.name)) R.string.theme_film_own else R.string.theme_picture_own)
    is Control.Do -> stringResource(control.about)
    is Control.Name -> control.name
    is Control.Code -> control.code
    is Control.Wheel -> stringResource(R.string.theme_hue_degrees, control.value)
    is Control.Switch, Control.FromPicture -> null
}
