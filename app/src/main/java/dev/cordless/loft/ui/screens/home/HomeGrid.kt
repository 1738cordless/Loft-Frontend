package dev.cordless.loft.ui.screens.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.ui.screens.home.shelves.GridLayout
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.widgets.AppWidget

/** One set of slots, even when the same page reflows from four columns to six. */
internal class HomeGrid(private val save: (GridLayout) -> Unit) {
    private data class Edit(val pins: Map<Int, Tile>, val focus: Int)
    private val history = mutableStateListOf<Edit>()
    private var layout by mutableStateOf(GridLayout())
    private var source by mutableStateOf<Int?>(null)
    var cursor by mutableIntStateOf(0)
        private set

    val enabled get() = layout.enabled
    val moving get() = source != null
    val swapping get() = moving && cursor != source && cursor in layout.pins
    val canUndo get() = history.isNotEmpty()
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
        history.clear()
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

    fun step(action: PadAction, columns: Int): Boolean {
        val cell = cursor % PER_PAGE
        return when (action) {
            PadAction.PrevPage -> goTo(page - 1)
            PadAction.NextPage -> goTo(page + 1)
            PadAction.Up -> cell >= columns && focus(cursor - columns)
            PadAction.Down -> cell + columns < PER_PAGE && focus(cursor + columns)
            PadAction.Left -> focus(cursor - 1 - if (cell % columns == 0) PER_PAGE - columns else 0)
            PadAction.Right -> focus(cursor + 1 + if ((cell + 1) % columns == 0) PER_PAGE - columns else 0)
            else -> false
        }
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
        edit(pins, from)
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

    private fun edit(pins: Map<Int, Tile>, before: Int = cursor) {
        if (moving || pins == layout.pins) return
        if (history.size == HISTORY) history.removeAt(0)
        history.add(Edit(layout.pins, before))
        update(layout.copy(pins = pins))
    }

    fun undo() {
        if (moving || !canUndo) return
        val previous = history.removeAt(history.lastIndex)
        cursor = previous.focus
        update(layout.copy(pins = previous.pins))
    }

    private fun update(next: GridLayout) {
        layout = next
        save(next)
    }

    companion object {
        const val PER_PAGE = 12
        const val PAGES = 5
        private val SLOTS = 0 until PAGES * PER_PAGE
        private const val HISTORY = 30
        fun columns(single: Boolean) = if (single) 6 else 4
    }
}
