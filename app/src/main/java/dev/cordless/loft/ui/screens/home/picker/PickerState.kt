package dev.cordless.loft.ui.screens.home.picker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.screens.home.pageStep
import dev.cordless.loft.ui.screens.home.widgets.LoftWidget

enum class PickerSection { Widgets, Apps, Shelves, Games }

/** One tab of the picker. Games have one for each platform. */
data class PickerTab(val section: PickerSection, val systemId: String? = null)

/** What can be added to Home, and which of it has focus. Each tab remembers its place. */
class PickerState(
    val widgets: List<LoftWidget>,
    private val readPlatforms: () -> List<SystemEntry> = { emptyList() },
    /** The collections that have games. */
    private val readShelves: () -> List<SystemEntry> = { emptyList() },
    private val readApps: () -> List<InstalledApp>?,
) {
    /** The shelf being filled, or null while the picker is closed. */
    var shelfId by mutableStateOf<String?>(null)
        private set
    private var chosen by mutableStateOf(PickerTab(PickerSection.Widgets))
    private var isForGrid by mutableStateOf(false)
    private val places = mutableStateMapOf<PickerTab, Int>()

    /** True while the tabs have focus instead of the things below them. */
    var onTabs by mutableStateOf(false)
        private set

    /** Set by the view, which knows how many tiles fit. */
    var columns = 1
    var rowsInView = 1

    val isOpen get() = shelfId != null

    /** Both hold widgets, apps and collections. The grid holds single games as well. */
    val tabs: List<PickerTab>
        get() = if (isForGrid) {
            listOf(PickerTab(PickerSection.Widgets), PickerTab(PickerSection.Apps)) + shelvesTab + readPlatforms().filter { it.games.isNotEmpty() }.map { PickerTab(PickerSection.Games, it.system.id) }
        } else {
            listOf(PickerTab(PickerSection.Widgets), PickerTab(PickerSection.Apps)) + shelvesTab
        }
    private val shelvesTab get() = if (shelves.isEmpty()) emptyList() else listOf(PickerTab(PickerSection.Shelves))

    /** A platform can disappear while the picker is open; the apps never do. */
    val tab: PickerTab get() = chosen.takeIf { it in tabs } ?: PickerTab(PickerSection.Apps)
    val section get() = tab.section

    /** Null while the apps are still being read. */
    val apps: List<InstalledApp>? get() = readApps()
    val shelves: List<SystemEntry> get() = readShelves()
    fun games(tab: PickerTab): List<Game> = readPlatforms().firstOrNull { it.system.id == tab.systemId }?.games.orEmpty()
    fun count(tab: PickerTab): Int = when (tab.section) {
        PickerSection.Widgets -> widgets.size
        PickerSection.Apps -> apps?.size ?: 0
        PickerSection.Shelves -> shelves.size
        PickerSection.Games -> games(tab).size
    }
    val count: Int get() = count(tab)

    /** Follows the list when it changes underneath, for example when an app is removed. */
    val focus: Int get() = (places[tab] ?: 0).coerceAtMost((count - 1).coerceAtLeast(0))

    val focusedWidget: LoftWidget? get() = widgets.getOrNull(focus).takeIf { section == PickerSection.Widgets }
    val focusedApp: InstalledApp? get() = if (section == PickerSection.Apps) apps?.getOrNull(focus) else null
    val focusedShelf: SystemEntry? get() = if (section == PickerSection.Shelves) shelves.getOrNull(focus) else null
    val focusedGame: Game? get() = if (section == PickerSection.Games) games(tab).getOrNull(focus) else null

    fun open(shelf: String, preferApps: Boolean, forGrid: Boolean = false) {
        // The grid is filled one space at a time, so it opens where the last thing came from.
        val goesOn = forGrid && isForGrid && chosen.section != PickerSection.Widgets
        shelfId = shelf
        isForGrid = forGrid
        onTabs = false
        if (!goesOn) chosen = PickerTab(if (preferApps || forGrid) PickerSection.Apps else PickerSection.Widgets)
    }

    fun close() {
        shelfId = null
    }

    fun show(target: PickerTab): Boolean {
        if (tab == target || target !in tabs) return false
        chosen = target
        return true
    }

    fun show(target: PickerSection): Boolean = show(PickerTab(target))

    fun stepTab(by: Int): Boolean = tabs.getOrNull(tabs.indexOf(tab) + by)?.let(::show) == true

    fun focusOn(index: Int) {
        onTabs = false
        places[tab] = index
    }

    fun step(direction: PadAction): Boolean {
        if (onTabs) {
            when (direction) {
                PadAction.Left -> return stepTab(-1)
                PadAction.Right -> return stepTab(1)
                PadAction.Down -> if (count > 0) onTabs = false else return false
                else -> return false
            }
            return true
        }
        val next = gridStep(focus, count, columns, direction)
        // Above the first row are the tabs, for anyone who never finds L and R.
        if (next == null && direction == PadAction.Up) onTabs = true else focusOn(next ?: return false)
        return true
    }

    /** L2 and R2 jump a screenful, stopping at the first and last item. */
    fun page(by: Int): Boolean {
        focusOn(pageStep(focus, count, columns, rowsInView, by) ?: return false)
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
