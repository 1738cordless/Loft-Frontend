package dev.cordless.loft.ui.screens.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.ui.screens.home.shelves.GridLayout
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.widgets.AppWidget

/** Three continuous rows. Each four-column section keeps its original twelve saved slot IDs. */
internal class HomeGrid(private val save: (GridLayout) -> Unit) {
    private var layout by mutableStateOf(GridLayout())
    private var source by mutableStateOf<Int?>(null)
    var cursor by mutableIntStateOf(0)
        private set

    val enabled get() = layout.enabled
    val moving get() = source != null
    val swapping get() = moving && cursor != source && cursor in layout.pins
    val focused get() = at(cursor)
    val page get() = cursor / PER_PAGE

    fun load(saved: GridLayout) {
        val ids = mutableSetOf<String>()
        val apps = mutableSetOf<Pair<String, String>>()
        val pins = saved.pins.filter { (slot, tile) ->
            val app = tile.app ?: return@filter false
            slot in SLOTS && tile.widget == AppWidget.ID && tile.id.isNotBlank() &&
                app.packageName.isNotBlank() && app.activity.isNotBlank() && tile.id !in ids &&
                apps.add(app.packageName to app.activity) && ids.add(tile.id)
        }.mapValues { it.value.copy(size = TileSize.Small, picture = null) }
        layout = saved.copy(pins = pins)
        source = null
        cursor = 0
    }

    /** Preview only. Passing over a pin never changes the saved arrangement. */
    fun at(slot: Int): Tile? {
        val from = source ?: return layout.pins[slot]
        return layout.pins[when (slot) {
            from -> cursor
            cursor -> from
            else -> slot
        }]
    }

    fun focus(slot: Int): Boolean {
        if (slot !in SLOTS || slot == cursor) return false
        cursor = slot
        return true
    }

    fun goTo(page: Int) = focus(page * PER_PAGE + cursor % PER_PAGE)

    val row get() = cursor % PER_PAGE / SECTION
    val column get() = page * SECTION + cursor % SECTION

    fun firstVisible(columns: Int) = (column - columns / 2).coerceIn(0, COLUMNS - columns)

    /** A horizontal swipe changes the window, never the selected row or saved layout. */
    fun panTarget(first: Int, columns: Int) = slot(first.coerceIn(0, COLUMNS - columns) + columns / 2, row)

    fun step(action: PadAction): Boolean = when (action) {
        PadAction.PrevPage -> goTo(page - 1)
        PadAction.NextPage -> goTo(page + 1)
        PadAction.Up -> row > 0 && focus(cursor - SECTION)
        PadAction.Down -> row + 1 < ROWS && focus(cursor + SECTION)
        PadAction.Left -> column > 0 && focus(slot(column - 1, row))
        PadAction.Right -> column + 1 < COLUMNS && focus(slot(column + 1, row))
        else -> false
    }

    private fun slotOf(app: AppRef) = layout.pins.entries.firstOrNull { it.value.app?.isSameApp(app) == true }?.key
    fun contains(app: AppRef) = slotOf(app) != null

    fun pin(tile: Tile) {
        if (moving || focused != null) return
        val old = slotOf(tile.app ?: return)
        if (old == null) edit(layout.pins + (cursor to tile)) else move(old)
    }

    fun lift() {
        if (!moving && focused != null) source = cursor
    }

    fun drop() {
        val from = source ?: return
        source = null
        move(from)
    }

    private fun move(from: Int) {
        if (from == cursor) return
        val pins = layout.pins.toMutableMap()
        val held = pins.remove(from) ?: return
        pins.put(cursor, held)?.let { pins[from] = it }
        edit(pins)
    }

    fun cancel() {
        cursor = source ?: return
        source = null
    }

    fun setScreen(screen: LaunchPreference?) {
        val tile = focused ?: return
        edit(layout.pins + (cursor to tile.copy(opensOn = screen)))
    }

    fun remove() = edit(layout.pins - cursor)

    fun toggleLayout() {
        cancel()
        update(layout.copy(enabled = !enabled))
    }

    private fun edit(pins: Map<Int, Tile>) {
        if (moving || pins == layout.pins) return
        update(layout.copy(pins = pins))
    }

    private fun update(next: GridLayout) {
        layout = next
        save(next)
    }

    companion object {
        const val ROWS = 3
        private const val SECTION = 4
        const val PAGES = 5
        const val COLUMNS = PAGES * SECTION
        private const val PER_PAGE = ROWS * SECTION
        private val SLOTS = 0 until PAGES * PER_PAGE

        fun slot(column: Int, row: Int) = column / SECTION * PER_PAGE + row * SECTION + column % SECTION
        fun columns(width: Int, height: Int) = if (height > 0 && width * 2 >= height * 3) 7 else SECTION
    }
}
