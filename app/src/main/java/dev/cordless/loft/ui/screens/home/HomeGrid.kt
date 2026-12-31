package dev.cordless.loft.ui.screens.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.screens.home.shelves.GamePin
import dev.cordless.loft.ui.screens.home.shelves.GridLayout
import dev.cordless.loft.ui.screens.home.shelves.ShelfPin
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.home.widgets.AppWidget
import kotlin.math.abs

/** Three continuous rows. Each four-column section keeps its original twelve saved slot IDs. */
internal class HomeGrid(private val save: (GridLayout) -> Unit) {
    private var layout by mutableStateOf(GridLayout())
    private var source by mutableStateOf<Int?>(null)
    var cursor by mutableIntStateOf(0)
        private set

    /** The pin that was put down a moment ago, until its entrance has been seen. */
    var added by mutableStateOf<String?>(null)
        private set

    /** What was taken off a moment ago and where it stood, until it has been seen leaving. */
    var removed by mutableStateOf<Pair<Int, Tile>?>(null)
        private set

    val enabled get() = layout.enabled
    val moving get() = source != null
    val swapping get() = moving && cursor != source && cursor in layout.pins
    val focused get() = at(cursor)
    val page get() = cursor / PER_PAGE

    fun load(saved: GridLayout) {
        val ids = mutableSetOf<String>()
        val apps = mutableSetOf<Pair<String, String>>()
        val games = mutableSetOf<String>()
        val shelves = mutableSetOf<String>()
        val pins = saved.pins.filter { (slot, tile) ->
            if (slot !in SLOTS || tile.id.isBlank() || tile.id in ids) return@filter false
            val app = tile.app
            val game = tile.game
            val shelf = tile.shelf
            val valid = when {
                app != null && game == null && tile.widget == AppWidget.ID ->
                    app.packageName.isNotBlank() && app.activity.isNotBlank() && apps.add(app.packageName to app.activity)
                game != null && app == null && tile.widget == GamePin.WIDGET ->
                    game.id.isNotBlank() && game.systemId.isNotBlank() && games.add(game.id)
                shelf != null && app == null && game == null && tile.widget == ShelfPin.WIDGET -> shelf.id.isNotBlank() && shelves.add(shelf.id)
                else -> false
            }
            valid && ids.add(tile.id)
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

    /** How many cells away [from] lies seen from [to], or null when it is too far off to be watched. */
    fun travel(from: Int, to: Int, columns: Int): Offset? {
        fun columnOf(slot: Int) = slot / PER_PAGE * SECTION + slot % SECTION
        fun rowOf(slot: Int) = slot % PER_PAGE / SECTION
        val across = columnOf(from) - columnOf(to)
        if (abs(across) >= columns) return null
        return Offset(across.toFloat(), (rowOf(from) - rowOf(to)).toFloat())
    }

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

    fun containsShelf(id: String) = layout.pins.values.any { it.shelf?.id == id }
    fun containsGame(id: String) = layout.pins.values.any { it.game?.id == id }

    private fun slotOf(tile: Tile) = when {
        tile.app != null -> slotOf(tile.app)
        tile.game != null -> layout.pins.entries.firstOrNull { it.value.game?.id == tile.game.id }?.key
        tile.shelf != null -> layout.pins.entries.firstOrNull { it.value.shelf?.id == tile.shelf.id }?.key
        else -> null
    }

    private val Tile.isPin get() = app != null || game != null || shelf != null

    /** A pin requested from the browser may reveal an existing pin, but must never replace one. */
    fun pinAvailable(tile: Tile): Boolean {
        if (moving || !tile.isPin) return false
        val old = slotOf(tile)
        val here = old ?: cursor.takeIf { focused == null } ?: SLOTS.firstOrNull { it !in layout.pins } ?: return false
        focus(here)
        if (!enabled) toggleLayout()
        if (old == null) pin(tile)
        return true
    }

    fun migrate(moves: Map<String, String>) {
        if (moves.isEmpty()) return
        val next = layout.pins.mapValues { (_, tile) ->
            val game = tile.game ?: return@mapValues tile
            moves[game.id]?.let { tile.copy(game = game.copy(id = it)) } ?: tile
        }
        if (next != layout.pins) update(layout.copy(pins = next))
    }

    fun pin(tile: Tile) {
        if (moving || focused != null) return
        if (!tile.isPin) return
        val old = slotOf(tile)
        if (old == null) {
            added = tile.id
            edit(layout.pins + (cursor to tile))
        } else {
            move(old)
        }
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

    fun remove() {
        if (moving) return
        removed = focused?.let { cursor to it }
        edit(layout.pins - cursor)
    }

    /** The view has shown the last change, so it is not shown again when the grid comes back. */
    fun settled() {
        added = null
        removed = null
    }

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

        /** On one wide screen the rows are low, so more of them stand side by side to fill it. */
        private const val WIDE_SECTION = 10
        const val PAGES = 5
        const val COLUMNS = PAGES * SECTION
        private const val PER_PAGE = ROWS * SECTION
        private val SLOTS = 0 until PAGES * PER_PAGE

        fun slot(column: Int, row: Int) = column / SECTION * PER_PAGE + row * SECTION + column % SECTION
        fun columns(width: Int, height: Int) = if (height > 0 && width * 2 >= height * 3) WIDE_SECTION else SECTION
    }
}
