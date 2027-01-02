package dev.cordless.loft.ui.screens.androidapps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import kotlinx.coroutines.launch

/** One per opening: closing or replacing the tray always abandons an unfinished pin. */
internal class QuickTray(private val app: AppContainer) {
    private var loaded by mutableStateOf(false)
    private var columns by mutableIntStateOf(6)
    private var page = 1
    private val scroll = QuickScroll()
    private var picking by mutableStateOf<Int?>(null)
    private var selection by mutableStateOf(QuickCell())
    private var key by mutableStateOf<String?>(null)

    init {
        app.main.launch {
            app.quickApps.awaitLoaded()
            loaded = true
        }
    }

    private val entries by derivedStateOf {
        if (loaded) app.installedApps.all?.let(app.quickApps::resolve) else null
    }
    private val grid by derivedStateOf { entries?.let { QuickGrid(it, columns, picking != null) } }

    // A package change can reorder the app grid or shrink Recent. Keep a slot by position, an app by component.
    private val focus by derivedStateOf {
        val current = grid
        if (current == null || selection.section == QuickSection.Pins) selection else {
            val items = if (selection.section == QuickSection.Recent) current.recent else current.apps.all
            val index = AppCursor(key, selection.index).index(items)
            if (index < 0) QuickCell() else selection.copy(index = index)
        }
    }
    private val selected get() = grid?.item(focus)
    private val available get() = entries?.all?.isNotEmpty() == true
    private val canUnpin get() = focus.section == QuickSection.Pins && selected != null

    private fun select(cell: QuickCell) {
        selection = cell
        key = grid?.item(cell)?.key
    }

    fun face(failure: Int?): SheetFace {
        val item = selected
        val title = when {
            entries == null -> text(R.string.android_loading)
            !available -> text(R.string.android_empty)
            item == null -> text(R.string.quick_apps_choose)
            else -> text(item.title)
        }
        val kicker = failure?.let { text(it) } ?: picking?.let { text(R.string.quick_apps_slot, it + 1) } ?: text(R.string.quick_apps)
        return SheetFace(title, kicker, item?.let { app.installedApps.tintOf(it.ref) } ?: AppGroup.Apps.hue)
    }

    fun hints(accepts: (PadAction) -> Boolean) = buildList {
        fun hint(button: PadButton, label: Int, action: PadAction) = Hint(button, text(label)) {
            if (accepts(action)) app.focus.press(action)
        }
        if (available) {
            val verb = if (picking != null || selected == null) R.string.quick_apps_pin else R.string.hint_open
            add(hint(PadButton.A, verb, PadAction.Open))
            if (canUnpin) add(hint(PadButton.Y, R.string.quick_apps_unpin, PadAction.Options))
        }
        add(hint(PadButton.B, if (picking == null) R.string.hint_back else R.string.quick_apps_cancel, PadAction.Back))
    }

    fun onPad(event: PadEvent, launch: (InstalledApp) -> PadResult): PadResult {
        val action = event.action
        if (action.isDirection || action == PadAction.PrevPage || action == PadAction.NextPage) {
            val next = grid?.step(focus, action, page) ?: return PadResult.Edge
            select(next)
            return PadResult.Moved
        }
        if (event.isRepeat || event.isHold) return PadResult.Quiet
        val slot = picking
        val item = selected
        return when {
            action == PadAction.Back && slot != null -> {
                finishPicking(slot)
                PadResult.WentBack
            }
            action == PadAction.Options && canUnpin -> {
                app.quickApps.pin(focus.index, null)
                PadResult.ToggledOff
            }
            action == PadAction.Favourite -> PadResult.Quiet
            action != PadAction.Open -> PadResult.Ignored
            !available -> PadResult.Quiet
            slot != null -> {
                if (item == null) return PadResult.Quiet
                app.quickApps.pin(slot, item.key)
                finishPicking(slot)
                PadResult.ToggledOn
            }
            item != null -> launch(item)
            else -> {
                picking = focus.index
                select(QuickCell(QuickSection.All, 0))
                PadResult.Opened
            }
        }
    }

    private fun finishPicking(slot: Int) {
        picking = null
        select(QuickCell(QuickSection.Pins, slot))
    }

    @Composable
    fun Draw(modifier: Modifier, accepts: (PadAction) -> Boolean) {
        val shown = grid
        val shownSlot = picking
        QuickRows(app.installedApps, shown, shownSlot, focus, modifier, scroll,
            onFit = { across, rows -> columns = across; page = rows },
            onRest = { if (shown === grid && accepts(PadAction.Down)) select(it) },
            onTouch = { cell, action ->
                // Ignore touches from a closing menu, a stale package list or the other side of the picker.
                if (shown === grid && shownSlot == picking && accepts(action)) {
                    select(cell)
                    app.session.onPad(PadEvent(action))
                }
            },
        )
    }
}