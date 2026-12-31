package dev.cordless.loft.ui.screens.home.picker

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.LoftTile
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.screens.home.BlockGrid
import dev.cordless.loft.ui.screens.home.EdgeTab
import dev.cordless.loft.ui.screens.home.EdgeTabs
import dev.cordless.loft.ui.screens.home.widgets.AppIcon
import dev.cordless.loft.ui.screens.home.widgets.CornerMark
import dev.cordless.loft.ui.screens.home.widgets.GameBlock
import dev.cordless.loft.ui.screens.home.widgets.GameLook
import dev.cordless.loft.ui.screens.home.widgets.LoftWidget
import dev.cordless.loft.ui.screens.home.widgets.MarkTile
import dev.cordless.loft.ui.screens.home.widgets.PaperBlock
import dev.cordless.loft.ui.screens.home.widgets.ShelfChoice
import dev.cordless.loft.ui.screens.home.widgets.SquareArt
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/** Two of these stand side by side on the hands of a dual-screen device. */
private val WidgetWidth = 180.dp
private const val WIDGET_SHAPE = 2.4f

/** A wide tile grows by the same few dp as a small one, not the same share. */
private const val WIDE_FOCUS = 1.03f

/** Titles that stand on their covers need more room than icons, which need no words. */
private val GameWidth = 92.dp

internal class PickerActions(
    val onTab: (PickerTab) -> Unit,
    val onChoose: (index: Int) -> Unit,
    val isAdded: (InstalledApp) -> Boolean,
    val isGameAdded: (Game) -> Boolean,
    val isShelfAdded: (SystemEntry) -> Boolean,
    val lookOf: (systemId: String) -> GameLook,
    val nameOf: (systemId: String) -> String,
)

/** The "Add" screen: everything Home can hold, under tabs. Games have a tab for each platform. */
@Composable
internal fun PickerView(state: PickerState, apps: InstalledApps, active: Boolean, actions: PickerActions, modifier: Modifier = Modifier) {
    val tabs = state.tabs
    val hands = LocalHandsActive.current
    Column(modifier) {
        FocusArea(Modifier.fillMaxWidth(), active && hands) {
            EdgeTabs(tabs.map { edgeTab(it, actions) }, tabs.indexOf(state.tab), focused = state.onTabs && hands) { actions.onTab(tabs[it]) }
        }
        TakeTurns(state.tab, Modifier.weight(1f).fillMaxWidth()) { tab ->
            val isCurrent = active && tab == state.tab
            val focus = if (isCurrent && !state.onTabs) state.focus else -1
            val fit = { columns: Int, rows: Int ->
                if (isCurrent) {
                    state.columns = columns
                    state.rowsInView = rows
                }
            }
            when (tab.section) {
                PickerSection.Widgets -> BlockGrid(
                    state.widgets.size, focus, isCurrent, { state.widgets[it].id }, fit, WidgetWidth, WIDGET_SHAPE,
                ) { index, width, height, place ->
                    WidgetTile(state.widgets[index], index == focus && hands, height, place.size(width, height)) { actions.onChoose(index) }
                }
                PickerSection.Apps -> {
                    val list = state.apps
                    if (list?.isEmpty() == true) NoApps() else BlockGrid(list?.size, focus, isCurrent, { list?.get(it)?.key ?: it }, fit) { index, side, _, place ->
                        list?.getOrNull(index)?.let { app ->
                            Choice(app.ref.label, index == focus && hands, actions.isAdded(app), side, place, { actions.onChoose(index) }) {
                                AppIcon(apps, app.ref, side - Size.frame * 2, 0.dp)
                            }
                        }
                    }
                }
                PickerSection.Shelves -> {
                    val list = state.shelves
                    BlockGrid(list.size, focus, isCurrent, { list[it].system.id }, fit, WidgetWidth, WIDGET_SHAPE) { index, width, height, place ->
                        list.getOrNull(index)?.let { shelf ->
                            val look = actions.lookOf(shelf.system.id)
                            LoftTile(index == focus && hands, { actions.onChoose(index) }, place.size(width, height), focusScale = WIDE_FOCUS, hue = look.hue) {
                                ShelfChoice(shelf, look, height, actions.lookOf)
                                Added(actions.isShelfAdded(shelf))
                            }
                        }
                    }
                }
                PickerSection.Games -> {
                    val list = state.games(tab)
                    val look = actions.lookOf(tab.systemId.orEmpty())
                    BlockGrid(list.size, focus, isCurrent, { list[it].id }, fit, GameWidth) { index, side, _, place ->
                        list.getOrNull(index)?.let { game ->
                            Choice(game.title, index == focus && hands, actions.isGameAdded(game), side, place, { actions.onChoose(index) }) {
                                GameBlock(game.id, game.title, look, SquareArt, side - Size.frame * 2, Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun edgeTab(tab: PickerTab, actions: PickerActions): EdgeTab = when (tab.section) {
    PickerSection.Widgets -> EdgeTab("widgets", stringResource(R.string.home_widgets), R.drawable.ic_systems, SystemHues[3])
    PickerSection.Apps -> EdgeTab("apps", stringResource(R.string.home_apps), R.drawable.ic_app, SystemHues[0])
    PickerSection.Shelves -> EdgeTab("shelves", stringResource(R.string.group_kinds), R.drawable.ic_shelf, SystemHues[1])
    PickerSection.Games -> {
        val id = tab.systemId.orEmpty()
        val look = actions.lookOf(id)
        EdgeTab(id, actions.nameOf(id), look.icon, look.hue)
    }
}

/** One thing to choose: a square block, with a small tick once it is on Home. */
@Composable
private fun Choice(name: String, focused: Boolean, added: Boolean, side: Dp, modifier: Modifier, onTap: () -> Unit, art: @Composable () -> Unit) {
    LoftTile(focused, onTap, modifier.size(side).semantics { contentDescription = name }) {
        art()
        Added(added)
    }
}

/** The small tick on what is on Home already. */
@Composable
private fun Added(added: Boolean) {
    val said = stringResource(R.string.home_on_this_shelf)
    val tick by animateFloatAsState(if (added) 1f else 0f, Motion.settle(Loft.reduceMotion), label = "added")
    if (!added && tick <= 0f) return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = tick.coerceIn(0f, 1f) }) {
        CornerMark(R.drawable.ic_check, Alignment.TopEnd, size = Size.iconSm, description = said)
    }
}

@Composable
private fun WidgetTile(widget: LoftWidget, focused: Boolean, height: Dp, modifier: Modifier, onTap: () -> Unit) {
    LoftTile(focused, onTap, modifier, focusScale = WIDE_FOCUS, hue = widget.hue) {
        PaperBlock(widget.icon, widget.hue, height * 1.15f) {
            Row(
                Modifier.fillMaxSize().padding(horizontal = Space.x4), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
            ) {
                RaisedMark(widget.icon, Space.x8)
                LoftText(stringResource(widget.title), Loft.type.body, Modifier.weight(1f), maxLines = 2)
            }
        }
    }
}

@Composable
private fun NoApps() = Column(
    Modifier.fillMaxSize().padding(Size.marginHands),
    Arrangement.spacedBy(Space.x3, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
) {
    MarkTile(R.drawable.ic_app, SystemHues[0], Size.feature)
    LoftText(stringResource(R.string.home_no_apps), Loft.type.body, color = Loft.colors.textSecondary, maxLines = 3, align = TextAlign.Center)
}
