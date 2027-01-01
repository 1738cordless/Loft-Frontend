package dev.cordless.loft.ui.screens.themes

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.CursorFollows
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LocalDrift
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.ThemePicture
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.pageFoot
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.takeTurns
import dev.cordless.loft.ui.components.titleNow
import dev.cordless.loft.ui.screens.home.EdgeTab
import dev.cordless.loft.ui.screens.home.EdgeTabs
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.home.widgets.isFilm
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

@Composable
internal fun ThemesHands(model: ThemesModel, finish: (PadResult) -> Unit, press: (PadAction) -> Unit, noteOn: (Control) -> UiText?, modifier: Modifier) =
    FocusArea(modifier, LocalHandsActive.current) {
        AnimatedContent(model.isMaking, transitionSpec = { takeTurns() }, label = "theme page") {
            CursorFollows { if (it) Maker(model, finish, press, noteOn) else Gallery(model, finish) }
        }
    }

@Composable
private fun Gallery(model: ThemesModel, finish: (PadResult) -> Unit) {
    val slots = model.slots
    Shelf(model, slots.size, model.focus, { if (slots[it] is Slot.Wear) "wear:${slots[it].id}" else slots[it].id }) { index ->
        val slot = slots[index]
        val mark = when ((slot as? Slot.Wear)?.id) {
            model.inUse.id -> R.drawable.ic_check
            null -> null
            model.waiting -> R.drawable.ic_clock
            else -> null
        }
        val isChanged = slot is Slot.Wear && model.isChanged(slot.theme)
        Card(slot.title(), index == model.focus, mark, isChanged, { model.focusOn(index); finish(model.open()) }) {
            when (slot) {
                // Only the one in focus moves, so a page of themes costs no more than one of them.
                is Slot.Wear -> CompositionLocalProvider(LocalDrift provides (LocalDrift.current && index == model.focus)) { ThemePicture(slot.theme, Modifier.fillMaxSize()) }
                Slot.New -> IconPlate(R.drawable.ic_plus, BoxHues.Play, Size.iconLg)
                Slot.Customize -> IconPlate(R.drawable.ic_palette, BoxHues.Look, Size.iconLg)
                Slot.Code -> IconPlate(R.drawable.ic_external, BoxHues.Look, Size.iconLg)
            }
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

/** Cards side by side, as many as fit, with the focused one always in sight. */
@Composable
private fun Shelf(model: ThemesModel, count: Int, focus: Int, keyOf: (Int) -> String, card: @Composable (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val columns = ((maxWidth - Size.marginHands * 2 + Space.x3) / (CARD + Space.x3)).toInt().coerceIn(2, 6)
    SideEffect { model.columns = columns }
    val grid = rememberLazyGridState(initialFirstVisibleItemIndex = (focus - columns).coerceAtLeast(0) / columns * columns)
    val reduced = Loft.reduceMotion
    LaunchedEffect(focus, columns) {
        val info = grid.layoutInfo
        val at = info.visibleItemsInfo.firstOrNull { it.index == focus }
        val room = info.viewportEndOffset - info.afterContentPadding
        if (at != null && at.offset.y >= 0 && at.offset.y + at.size.height <= room) return@LaunchedEffect
        // Upwards the card comes in at the top, and downwards all of it just above the lower edge.
        val isBelow = if (at != null) at.offset.y >= 0 else focus > grid.firstVisibleItemIndex
        val high = info.visibleItemsInfo.firstOrNull()?.size?.height ?: 0
        val offset = if (isBelow && high > 0) (high - room).coerceAtMost(0) else 0
        if (reduced) grid.scrollToItem(focus, offset) else grid.animateScrollToItem(focus, offset)
    }
    LazyVerticalGrid(
        GridCells.Fixed(columns), Modifier.fillMaxSize(), grid, PaddingValues(Size.marginHands, Space.x4, Size.marginHands, maxOf(Space.x8, Space.x4 + pageFoot)),
        verticalArrangement = Arrangement.spacedBy(Space.x4), horizontalArrangement = Arrangement.spacedBy(Space.x3),
    ) { items(count, key = keyOf) { card(it) } }
}

private val CARD = 112.dp

/** Low enough for two rows with their names on the lower screen. */
private const val CARD_SHAPE = 1.12f

/** A picture on a piece with its name under it. [mark] stands in front of the name of a theme that is in use. */
@Composable
private fun Card(name: String, focused: Boolean, @DrawableRes mark: Int?, isChanged: Boolean, onTap: () -> Unit, picture: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().focusTarget(focused, Radius.md, scale = 1f).piece(Radius.md).onTap(onTap = onTap).semantics { selected = mark != null }
        .padding(Space.x2),
    Arrangement.spacedBy(Space.x1), Alignment.CenterHorizontally,
) {
    Box(Modifier.fillMaxWidth().aspectRatio(CARD_SHAPE), Alignment.Center) { picture() }
    Row(Modifier.height(Space.x6), Arrangement.spacedBy(Space.x1), Alignment.CenterVertically) {
        if (mark != null) LoftIcon(mark, size = Size.iconXs, tint = Loft.colors.focusRing)
        LoftText(name, Loft.type.label)
        if (isChanged) LoftIcon(R.drawable.ic_rename, size = Size.iconXs, tint = Loft.colors.textSecondary, description = stringResource(R.string.theme_changed))
    }
}

@Composable
private fun Maker(model: ThemesModel, finish: (PadResult) -> Unit, press: (PadAction) -> Unit, noteOn: (Control) -> UiText?) = Column(Modifier.fillMaxSize()) {
    MakerBar(model, press) { finish(model.show(it, keepCategories = false)) }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = model.row)
    val reduced = Loft.reduceMotion
    LaunchedEffect(model.tab, model.row, model.onCategories) {
        if (model.row == 0) list.scrollToItem(0) else list.reveal(model.row, reduced)
    }
    val rows = model.rows
    LazyColumn(
        Modifier.fillMaxSize(), list, PaddingValues(Size.marginHands, Space.x2, Size.marginHands, maxOf(Space.x6, Space.x3 + pageFoot)),
        verticalArrangement = Arrangement.spacedBy(Space.x2),
    ) {
        itemsIndexed(rows, key = { _, row -> model.tab.name + row.id }) { index, row ->
            Column {
                row.group?.takeIf { rows.getOrNull(index - 1)?.group != it }?.let { Heading(stringResource(it), isFirst = index == 0) }
                val note = noteOn(row.control)?.get()
                Line(row, model.inUse, !model.onCategories && index == model.row, model.isChanged(row), note) { next -> finish(model.set(index, next)) }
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

/** Use measured heights: a strip with a heading can be twice the height of an ordinary row. */
private suspend fun LazyListState.reveal(row: Int, reduced: Boolean) {
    val info = layoutInfo
    val at = info.visibleItemsInfo.firstOrNull { it.index == row }
    if (at == null) {
        if (reduced) scrollToItem(row) else animateScrollToItem(row)
        return
    }
    val room = info.viewportEndOffset - info.afterContentPadding
    val delta = when {
        at.offset < 0 -> at.offset
        at.offset + at.size > room -> minOf(at.offset, at.offset + at.size - room)
        else -> return
    }.toFloat()
    if (reduced) scrollBy(delta) else animateScrollBy(delta)
}

/** What is changed on the left, with its value in words, and the thing to change it with on the right, or under it. */
@Composable
private fun Line(row: MakerRow, recipe: ThemeRecipe, focused: Boolean, isChanged: Boolean, note: String?, onSet: (ThemeRecipe?) -> Unit) {
    val control = row.control
    val isLong = control is Control.Pick && control.isLong
    val value = note ?: valueOf(control)
    Column(
        Modifier.fillMaxWidth().focusTarget(focused, Radius.md, scale = 1f).piece(Radius.md).onTap { onSet(control.pressed()) }
            .padding(start = Space.x4, end = Space.x3),
    ) {
        Row(Modifier.fillMaxWidth().height(if (isLong) SHORT_ROW else ROW), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
            if (isLong) {
                RowName(row, isChanged, Modifier.weight(1f))
                if (value != null) LoftText(value, Loft.type.label, Modifier.padding(end = Space.x1), Loft.colors.textSecondary)
            } else {
                Column(Modifier.weight(1f)) {
                    RowName(row, isChanged)
                    if (value != null) LoftText(value, Loft.type.label, color = Loft.colors.textSecondary)
                }
                Box(Modifier.fillMaxHeight(), Alignment.CenterEnd) { ControlView(control, recipe, onSet) }
            }
        }
        if (isLong) Strip(control as Control.Pick, recipe, onSet, Modifier.padding(bottom = Space.x3))
    }
}

/** The name of a row, with a dot in the accent behind it while it is not how the theme came. */
@Composable
private fun RowName(row: MakerRow, isChanged: Boolean, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
    LoftText(stringResource(row.label), Loft.type.body)
    val changed = stringResource(R.string.theme_changed)
    if (isChanged) Box(Modifier.size(Size.dot).semantics { contentDescription = changed }.background(Loft.colors.focusRing, CircleShape))
}

private val ROW = 58.dp
private val SHORT_ROW = 44.dp

@Composable
private fun valueOf(control: Control): String? = when (control) {
    is Control.Pick -> stringResource(control.names.getOrNull(control.selected) ?: R.string.theme_accent_own)
    is Control.Steps -> stringResource(R.string.theme_of_steps, control.value, control.most)
    is Control.Picture -> stringResource(if (control.name == null) R.string.theme_picture_none else if (isFilm(control.name)) R.string.theme_film_own else R.string.theme_picture_own)
    is Control.Do -> stringResource(control.about)
    is Control.Name -> control.name
    is Control.Code -> control.code
    is Control.Wheel, is Control.Switch, Control.FromPicture -> null
}
