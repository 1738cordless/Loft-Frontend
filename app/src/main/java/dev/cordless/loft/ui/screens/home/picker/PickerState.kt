package dev.cordless.loft.ui.screens.home.picker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.ui.screens.home.widgets.LoftWidget

enum class PickerSection { Widgets, Apps }

/** What can be added to a shelf, and which of it has focus. Each section remembers its place. */
class PickerState(val widgets: List<LoftWidget>, private val readApps: () -> List<InstalledApp>?) {
    /** The shelf being filled, or null while the picker is closed. */
    var shelfId by mutableStateOf<String?>(null)
        private set
    var section by mutableStateOf(PickerSection.Widgets)
        private set

    private var widgetFocus by mutableIntStateOf(0)
    private var appFocus by mutableIntStateOf(0)

    /** Set by the view, which knows how many tiles fit. */
    var columns = 1
    var rowsInView = 1

    val isOpen get() = shelfId != null

    /** Null while the apps are still being read. */
    val apps: List<InstalledApp>? get() = readApps()
    val count: Int get() = if (section == PickerSection.Widgets) widgets.size else apps?.size ?: 0

    /** Follows the list when it changes underneath, for example when an app is removed. */
    val focus: Int get() = (if (section == PickerSection.Widgets) widgetFocus else appFocus).coerceAtMost((count - 1).coerceAtLeast(0))

    val focusedWidget: LoftWidget? get() = widgets.getOrNull(focus).takeIf { section == PickerSection.Widgets }
    val focusedApp: InstalledApp? get() = if (section == PickerSection.Apps) apps?.getOrNull(focus) else null

    fun open(shelf: String, preferApps: Boolean) {
        shelfId = shelf
        section = if (preferApps) PickerSection.Apps else PickerSection.Widgets
    }

    fun close() {
        shelfId = null
    }

    fun show(target: PickerSection): Boolean {
        if (section == target) return false
        section = target
        return true
    }

    fun focusOn(index: Int) {
        if (section == PickerSection.Widgets) widgetFocus = index else appFocus = index
    }

    fun step(direction: PadAction): Boolean {
        focusOn(gridStep(focus, count, columns, direction) ?: return false)
        return true
    }

    /** L2 and R2 jump a screenful, stopping at the first and last item. */
    fun page(by: Int): Boolean {
        val target = (focus + by * columns * rowsInView).coerceIn(0, (count - 1).coerceAtLeast(0))
        if (target == focus) return false
        focusOn(target)
        return true
    }
}

/** One step in a grid filled row by row. Null at an edge. A short last row is still reachable from any column. */
fun gridStep(from: Int, count: Int, columns: Int, direction: PadAction): Int? {
    if (from !in 0 until count) return null
    return when (direction) {
        PadAction.Left -> (from - 1).takeIf { from % columns > 0 }
        PadAction.Right -> (from + 1).takeIf { it < count && it % columns > 0 }
        PadAction.Up -> (from - columns).takeIf { it >= 0 }
        PadAction.Down -> (from + columns).coerceAtMost(count - 1).takeIf { it / columns > from / columns }
        else -> null
    }
}
