package dev.cordless.loft.ui.screens.home.picker

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.domino
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.rememberEntrance
import dev.cordless.loft.ui.screens.home.widgets.AppIcon
import dev.cordless.loft.ui.screens.home.widgets.LoftWidget
import dev.cordless.loft.ui.screens.home.widgets.Skeleton
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.asAccent
import kotlinx.coroutines.delay

/** Room between the tiles and the edges of the list, so the outline is never cut. */
private val Air = Space.x3
private val WidgetTileHeight = 60.dp
private val WidgetTileWidth = 200.dp
private val AppTileHeight = 96.dp
private val AppTileWidth = 92.dp

class PickerActions(
    val onSection: (PickerSection) -> Unit,
    val onChoose: (index: Int) -> Unit,
    val isAdded: (InstalledApp) -> Boolean,
)

/** The "Add" screen: everything that can stand on a shelf, in two sections. */
@Composable
fun PickerView(
    state: PickerState, apps: InstalledApps, active: Boolean, actions: PickerActions,
    modifier: Modifier = Modifier, appsOnly: Boolean = false,
) {
    val isEntering = rememberEntrance()
    Column(modifier) {
        if (appsOnly) {
            Box(Modifier.fillMaxWidth().height(Size.touch), Alignment.Center) {
                LoftText(stringResource(R.string.home_grid_add), Loft.type.headline)
            }
        } else {
            SectionTabs(state.section, actions.onSection)
        }
        TakeTurns(state.section, Modifier.weight(1f).fillMaxWidth()) { section ->
            val isCurrent = active && section == state.section
            when (section) {
                PickerSection.Widgets -> Grid(state, isCurrent, state.widgets.size, WidgetTileWidth, WidgetTileHeight) { grid, columns, focus ->
                    LazyVerticalGrid(
                        GridCells.Fixed(columns), Modifier.fillMaxSize(), grid, GridPadding,
                        verticalArrangement = Arrangement.spacedBy(Size.gap), horizontalArrangement = Arrangement.spacedBy(Size.gap),
                    ) {
                        itemsIndexed(state.widgets, key = { _, widget -> widget.id }) { index, widget ->
                            WidgetTile(widget, index == focus, if (isEntering) index else null) { actions.onChoose(index) }
                        }
                    }
                }
                PickerSection.Apps -> AppSection(state, apps, isCurrent, isEntering, actions, appsOnly)
            }
        }
    }
}

private val GridPadding = PaddingValues(horizontal = Size.marginHands, vertical = Air)

@Composable
private fun SectionTabs(section: PickerSection, onSection: (PickerSection) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(Size.touch).padding(horizontal = Size.marginHands),
        Arrangement.spacedBy(Space.x4),
        Alignment.CenterVertically,
    ) {
        Glyph(PadButton.L1, color = Loft.colors.textSecondary)
        PickerSection.entries.forEach { entry ->
            val here = entry == section
            val line = Loft.colors.textPrimary
            val tone by animateColorAsState(if (here) line else Loft.colors.textMuted, Motion.fast(), label = "section tone")
            val pill by animateFloatAsState(if (here) 1f else 0f, Motion.focus(Loft.reduceMotion), label = "section pill")
            Box(
                Modifier.height(Size.touch).onTap { onSection(entry) }.drawBehind {
                    val height = Size.pill.toPx()
                    val width = size.width * pill
                    drawRoundRect(
                        line,
                        topLeft = Offset((size.width - width) / 2, size.height - height - Space.x1.toPx()),
                        size = androidx.compose.ui.geometry.Size(width, height),
                        cornerRadius = CornerRadius(height / 2),
                        alpha = pill.coerceIn(0f, 1f),
                    )
                },
                Alignment.Center,
            ) {
                LoftText(
                    stringResource(if (entry == PickerSection.Widgets) R.string.home_widgets else R.string.home_apps),
                    Loft.type.headline, color = tone,
                )
            }
        }
        Glyph(PadButton.R1, color = Loft.colors.textSecondary)
    }
}

@Composable
private fun AppSection(
    state: PickerState, apps: InstalledApps, active: Boolean, isEntering: Boolean, actions: PickerActions, compact: Boolean,
) {
    val height = if (compact) Size.feature + Space.x1 else AppTileHeight
    val list = state.apps
    when {
        list == null -> LoadingApps()
        list.isEmpty() -> Column(
            Modifier.fillMaxSize().padding(Size.marginHands),
            Arrangement.spacedBy(Space.x3, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            LoftIcon(R.drawable.ic_app, size = Size.iconLg, tint = Loft.colors.textMuted)
            LoftText(
                stringResource(R.string.home_no_apps), Loft.type.body, color = Loft.colors.textSecondary,
                maxLines = 3, align = TextAlign.Center,
            )
        }
        else -> Grid(state, active, list.size, AppTileWidth, height) { grid, columns, focus ->
            LazyVerticalGrid(
                GridCells.Fixed(columns), Modifier.fillMaxSize(), grid, GridPadding,
                verticalArrangement = Arrangement.spacedBy(Size.gap), horizontalArrangement = Arrangement.spacedBy(Size.gap),
            ) {
                itemsIndexed(list, key = { _, app -> app.key }) { index, app ->
                    AppTile(app, apps, index == focus, actions.isAdded(app), if (isEntering) index else null, height) { actions.onChoose(index) }
                }
            }
        }
    }
}

/** Works out the columns, keeps the focused row in view with a row of margin, and carries the outline. */
@Composable
private fun Grid(
    state: PickerState,
    active: Boolean,
    count: Int,
    tileWidth: Dp,
    tileHeight: Dp,
    content: @Composable BoxScope.(LazyGridState, columns: Int, focus: Int) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val room = maxWidth - Size.marginHands * 2 + Size.gap
        val columns = (room / (tileWidth + Size.gap)).toInt().coerceAtLeast(1)
        val rows = (maxHeight / (tileHeight + Size.gap)).toInt().coerceAtLeast(1)
        SideEffect {
            if (active) {
                state.columns = columns
                state.rowsInView = rows
            }
        }
        val grid = rememberLazyGridState()
        val focus = if (active) state.focus else -1
        val reduced = Loft.reduceMotion
        LaunchedEffect(focus, count, columns) { if (focus >= 0) grid.keepInView(focus, columns, reduced) }
        FocusArea(Modifier.fillMaxSize().clipToBounds(), active && LocalHandsActive.current) { content(grid, columns, focus) }
    }
}

private suspend fun LazyGridState.keepInView(index: Int, columns: Int, jump: Boolean) {
    val item = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (item == null) {
        scrollToItem((index - columns).coerceAtLeast(0))
        return
    }
    val top = layoutInfo.viewportStartOffset
    val bottom = layoutInfo.viewportEndOffset
    val height = item.size.height
    val margin = minOf(height, ((bottom - top - height) / 2).coerceAtLeast(0))
    val by = when {
        item.offset.y - margin < top -> item.offset.y - margin - top
        item.offset.y + height + margin > bottom -> item.offset.y + height + margin - bottom
        else -> return
    }
    if (jump) scroll { scrollBy(by.toFloat()) } else animateScrollBy(by.toFloat(), Motion.focus())
}

@Composable
private fun WidgetTile(widget: LoftWidget, focused: Boolean, order: Int?, onTap: () -> Unit) {
    LoftTile(focused && LocalHandsActive.current, onTap, Modifier.domino(order).fillMaxWidth().height(WidgetTileHeight), focusScale = WideFocusScale, hue = widget.hue) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = Space.x4),
            Arrangement.spacedBy(Space.x3),
            Alignment.CenterVertically,
        ) {
            IconPlate(widget.icon, widget.hue, Space.x8 + Space.x1)
            LoftText(stringResource(widget.title), Loft.type.label)
        }
    }
}

/** A wide tile grows by the same few dp as a small one, not the same share. */
private const val WideFocusScale = 1.03f

@Composable
private fun AppTile(app: InstalledApp, apps: InstalledApps, focused: Boolean, added: Boolean, order: Int?, height: Dp, onTap: () -> Unit) {
    LoftTile(focused && LocalHandsActive.current, onTap, Modifier.domino(order).fillMaxWidth().height(height), hue = apps.tintOf(app.ref)?.asAccent()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = Space.x2),
            Arrangement.spacedBy(Space.x1, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            AppIcon(apps, app.ref, Size.iconLg)
            LoftText(app.ref.label, Loft.type.label, align = TextAlign.Center)
        }
        val tick by animateFloatAsState(if (added) 1f else 0f, Motion.settle(Loft.reduceMotion), label = "added")
        if (added || tick > 0f) {
            val lamp = Loft.colors.accent
            Box(
                Modifier.align(Alignment.TopEnd).padding(Space.x2).graphicsLayer { scaleX = tick; scaleY = tick }.size(Size.iconSm).drawBehind { drawCircle(lamp) },
                Alignment.Center,
            ) {
                LoftIcon(
                    R.drawable.ic_check, size = Space.x3, tint = Color.White,
                    description = stringResource(R.string.home_on_this_shelf),
                )
            }
        }
    }
}

/** Shows nothing for the first moment, so a quick answer never flickers. */
@Composable
private fun LoadingApps() {
    var isSlow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(Motion.REST)
        isSlow = true
    }
    if (!isSlow) return
    LazyVerticalGrid(
        GridCells.Adaptive(AppTileWidth), Modifier.fillMaxSize(), contentPadding = GridPadding,
        verticalArrangement = Arrangement.spacedBy(Size.gap), horizontalArrangement = Arrangement.spacedBy(Size.gap),
        userScrollEnabled = false,
    ) {
        items(SKELETONS) { Skeleton(Radius.md, Modifier.height(AppTileHeight)) }
    }
}

private const val SKELETONS = 18
