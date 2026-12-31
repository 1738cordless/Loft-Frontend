package dev.cordless.loft.ui.screens.themes

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.CursorFollows
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.ThemePicture
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.takeTurns
import dev.cordless.loft.ui.components.titleNow
import dev.cordless.loft.ui.screens.home.EdgeTab
import dev.cordless.loft.ui.screens.home.EdgeTabs
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

@Composable
internal fun ThemesHands(model: ThemesModel, finish: (PadResult) -> Unit, modifier: Modifier) =
    FocusArea(modifier, LocalHandsActive.current) {
        AnimatedContent(model.isMaking, transitionSpec = { takeTurns() }, label = "theme page") { CursorFollows { if (it) Maker(model, finish) else Gallery(model, finish) } }
    }

@Composable
private fun Gallery(model: ThemesModel, finish: (PadResult) -> Unit) {
    val slots = model.slots
    Shelf(model, slots.size, model.focus, { slots[it].id }) { index ->
        val slot = slots[index]
        val mark = when (slot.id) {
            model.inUse.id -> R.drawable.ic_check
            model.waiting -> R.drawable.ic_clock
            else -> null
        }
        Card(slot.title(), index == model.focus, mark, { model.focusOn(index); finish(model.open()) }) {
            when (slot) {
                is Slot.Wear -> ThemePicture(slot.theme, Modifier.fillMaxSize())
                Slot.New -> IconPlate(R.drawable.ic_plus, BoxHues.Play, Size.iconLg)
                Slot.Picture -> IconPlate(R.drawable.ic_image, BoxHues.Art, Size.iconLg)
                Slot.Code -> IconPlate(R.drawable.ic_external, BoxHues.Look, Size.iconLg)
            }
        }
    }
}

@Composable
internal fun Slot.title(): String = when (this) {
    is Slot.Wear -> theme.titleNow()
    Slot.New -> stringResource(R.string.theme_new)
    Slot.Picture -> stringResource(R.string.start_picture)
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
        GridCells.Fixed(columns), Modifier.fillMaxSize(), grid, PaddingValues(Size.marginHands, Space.x4, Size.marginHands, Space.x8),
        verticalArrangement = Arrangement.spacedBy(Space.x4), horizontalArrangement = Arrangement.spacedBy(Space.x3),
    ) { items(count, key = keyOf) { card(it) } }
}

private val CARD = 112.dp

/** Low enough for two rows with their names on the lower screen. */
private const val CARD_SHAPE = 1.12f

/** A picture on a piece with its name under it. [mark] stands in front of the name of a theme that is in use. */
@Composable
private fun Card(name: String, focused: Boolean, @DrawableRes mark: Int?, onTap: () -> Unit, picture: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().focusTarget(focused, Radius.md, scale = 1f).piece(Radius.md).onTap(onTap = onTap).semantics { selected = mark != null }
        .padding(Space.x2),
    Arrangement.spacedBy(Space.x1), Alignment.CenterHorizontally,
) {
    Box(Modifier.fillMaxWidth().aspectRatio(CARD_SHAPE), Alignment.Center) { picture() }
    Row(Modifier.height(Space.x6), Arrangement.spacedBy(Space.x1), Alignment.CenterVertically) {
        if (mark != null) LoftIcon(mark, size = Size.iconXs, tint = Loft.colors.focusRing)
        LoftText(name, Loft.type.label)
    }
}

@Composable
private fun Maker(model: ThemesModel, finish: (PadResult) -> Unit) = Column(Modifier.fillMaxSize()) {
    EdgeTabs(
        MakerTab.entries.map { EdgeTab(it.name, stringResource(it.label), null, BoxHues.Look) }, model.tab.ordinal, focused = false,
    ) { finish(model.show(it)) }
    val list = rememberLazyListState()
    val reduced = Loft.reduceMotion
    LaunchedEffect(model.tab) { list.scrollToItem(0) }
    LaunchedEffect(model.row) { list.reveal(model.row, reduced) }
    val rows = model.rows
    LazyColumn(
        Modifier.fillMaxSize(), list, PaddingValues(Size.marginHands, Space.x2, Size.marginHands, Space.x6),
        verticalArrangement = Arrangement.spacedBy(Space.x2),
    ) {
        itemsIndexed(rows, key = { _, row -> model.tab.name + row.id }) { index, row ->
            Line(row, model.inUse, index == model.row) { next -> finish(model.set(index, next)) }
        }
    }
}

/** Scrolls just far enough that the row and a bit of its neighbour can be seen. */
private suspend fun LazyListState.reveal(row: Int, reduced: Boolean) {
    val info = layoutInfo
    val at = info.visibleItemsInfo.firstOrNull { it.index == row }
    val room = info.viewportEndOffset - info.afterContentPadding
    if (at != null && at.offset >= 0 && at.offset + at.size <= room) return
    val to = (if (at != null && at.offset < 0) row - 1 else row - 2).coerceAtLeast(0)
    if (reduced) scrollToItem(to) else animateScrollToItem(to)
}

/** What is changed on the left, with its value in words, and the thing to change it with on the right, or under it. */
@Composable
private fun Line(row: MakerRow, recipe: ThemeRecipe, focused: Boolean, onSet: (ThemeRecipe?) -> Unit) {
    val control = row.control
    val isLong = control is Control.Pick && control.isLong
    val value = valueOf(control)
    Column(
        Modifier.fillMaxWidth().focusTarget(focused, Radius.md, scale = 1f).piece(Radius.md).onTap { onSet(control.pressed()) }
            .padding(start = Space.x4, end = Space.x3),
    ) {
        Row(Modifier.fillMaxWidth().height(if (isLong) SHORT_ROW else ROW), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
            if (isLong) {
                LoftText(stringResource(row.label), Loft.type.body, Modifier.weight(1f))
                if (value != null) LoftText(value, Loft.type.label, Modifier.padding(end = Space.x1), Loft.colors.textSecondary)
            } else {
                Column(Modifier.weight(1f)) {
                    LoftText(stringResource(row.label), Loft.type.body)
                    if (value != null) LoftText(value, Loft.type.label, color = Loft.colors.textSecondary)
                }
                Box(Modifier.fillMaxHeight(), Alignment.CenterEnd) { ControlView(control, recipe, onSet) }
            }
        }
        if (isLong) Strip(control as Control.Pick, recipe, onSet, Modifier.padding(bottom = Space.x3))
    }
}

private val ROW = 58.dp
private val SHORT_ROW = 44.dp

@Composable
private fun valueOf(control: Control): String? = when (control) {
    is Control.Pick -> stringResource(control.names.getOrNull(control.selected) ?: R.string.theme_accent_own)
    is Control.Steps -> stringResource(R.string.theme_of_steps, control.value, control.most)
    is Control.Picture -> stringResource(if (control.name == null) R.string.theme_picture_none else R.string.theme_picture_own)
    is Control.Name -> control.name
    is Control.Code -> control.code
    is Control.Wheel, is Control.Switch, Control.FromPicture -> null
}
