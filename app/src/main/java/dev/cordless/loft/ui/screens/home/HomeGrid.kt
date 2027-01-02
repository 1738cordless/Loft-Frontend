package dev.cordless.loft.ui.screens.home

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.coerceAtLeast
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
import dev.cordless.loft.ui.screens.home.shelves.newId
import dev.cordless.loft.ui.screens.home.widgets.AppWidget
import dev.cordless.loft.ui.screens.home.widgets.ClockWidget
import dev.cordless.loft.ui.screens.home.widgets.ContinueWidget
import dev.cordless.loft.ui.screens.home.widgets.PictureWidget
import dev.cordless.loft.ui.screens.home.widgets.PlaytimeWidget
import dev.cordless.loft.ui.screens.home.widgets.SystemsWidget
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Home as pages of four by three. Every pin is saved under the slot of its upper left cell, and each page
 * keeps its original twelve slot IDs. Turning pages, a tile never reaches over the edge of one. Sliding along there are
 * no pages, so it may stand anywhere.
 */
internal class HomeGrid(
    private val sizesOf: (Tile) -> List<TileSize> = { TileSize.entries },
    private val isWidget: (String) -> Boolean = { false },
    private val save: (GridLayout) -> Unit,
) {
    private var layout by mutableStateOf(GridLayout())

    /** The slot the held tile was taken from. */
    private var source by mutableStateOf<Int?>(null)

    /** The size it is being tried in while it is carried. */
    private var trying by mutableStateOf<TileSize?>(null)
    private val held: Tile? get() = source?.let { layout.pins[it] }?.let { it.copy(size = trying ?: it.size) }

    /** The cell the player is on, or the upper left one of the tile being carried. */
    var cursor by mutableIntStateOf(0)
        private set

    /** The pin that was put down a moment ago, until its entrance has been seen. */
    var added by mutableStateOf<String?>(null)
        private set

    /** What was taken off a moment ago and where it stood, until it has been seen leaving. */
    var removed by mutableStateOf<Pair<Int, Tile>?>(null)
        private set

    /** Where everything stands. While a tile is carried, as it would be if it were put down here. */
    val shown: Map<Int, Tile> by derivedStateOf {
        held?.let { arranged(layout.pins - source!!, it, cursor, source, isOneStrip) } ?: layout.pins
    }
    private val owners: Map<Int, Int> by derivedStateOf { ownersOf(shown) }

    /** True while Home slides along, where nothing ends at the edge of a page. */
    var isOneStrip by mutableStateOf(false)
        private set

    val enabled get() = layout.enabled
    val isSeeded get() = layout.seeded
    val isEmpty get() = layout.pins.isEmpty()
    val moving get() = source != null
    val heldId get() = held?.id

    /** Compare anchors, not covered cells: even a large neighbour moves only once. */
    val displaced: List<Tile> by derivedStateOf {
        val from = source ?: return@derivedStateOf emptyList<Tile>()
        val preview = shown
        layout.pins.mapNotNull { (at, tile) -> tile.takeIf { at != from && preview[at]?.id != tile.id } }
    }
    val swapping get() = displaced.isNotEmpty()
    val directSwap: Boolean
        get() {
            val from = source ?: return false
            val other = displaced.singleOrNull() ?: return false
            return shown[from]?.id == other.id
        }

    /** The slot of the tile under the cursor, or the empty cell itself. */
    val place get() = owners[cursor] ?: cursor
    val focused get() = shown[place]
    val page by derivedStateOf { cursor / PER_PAGE }

    fun load(saved: GridLayout) {
        val ids = mutableSetOf<String>()
        val apps = mutableSetOf<Pair<String, String>>()
        val games = mutableSetOf<String>()
        val shelves = mutableSetOf<String>()
        val valid = saved.pins.toSortedMap().filter { (slot, tile) ->
            if (slot !in SLOTS || tile.id.isBlank() || tile.id in ids) return@filter false
            val app = tile.app
            val game = tile.game
            val shelf = tile.shelf
            val isValid = when {
                app != null && game == null && tile.widget == AppWidget.ID ->
                    app.packageName.isNotBlank() && app.activity.isNotBlank() && apps.add(app.packageName to app.activity)
                game != null && app == null && tile.widget == GamePin.WIDGET ->
                    game.id.isNotBlank() && game.systemId.isNotBlank() && games.add(game.id)
                shelf != null && app == null && game == null && tile.widget == ShelfPin.WIDGET -> shelf.id.isNotBlank() && shelves.add(shelf.id)
                app == null && game == null && shelf == null -> isWidget(tile.widget)
                else -> false
            }
            isValid && ids.add(tile.id)
        }
        // A saved page that does not add up keeps every tile, a little smaller or somewhere else.
        var pins = emptyMap<Int, Tile>()
        for ((slot, tile) in valid) {
            val taken = ownersOf(pins)
            // Whether pages matter is only known once the settings are there, see [flow].
            fun fits(size: TileSize) = cellsOf(slot, size, true)?.none { it in taken } == true
            val size = tile.size.takeIf { it in sizesOf(tile) && fits(it) } ?: TileSize.Small
            val kept = tile.copy(size = size)
            val at = slot.takeIf { fits(size) } ?: freeFor(size, slot, taken, true) ?: continue
            pins = pins + (at to kept)
        }
        layout = saved.copy(pins = pins)
        letGo()
        cursor = 0
    }

    /** Home slides along from now on, or turns pages again. Then what stands across the edge of a page moves beside it. */
    fun flow(isContinuous: Boolean) {
        if (moving) cancel()
        isOneStrip = isContinuous
        if (isContinuous || layout.pins.isEmpty()) return
        val (across, staying) = layout.pins.entries.sortedBy { it.key }.partition { (slot, tile) -> cellsOf(slot, tile.size) == null }
        if (across.isEmpty()) return
        val focusedId = focused?.id
        var pins = staying.associate { it.key to it.value }
        for ((slot, tile) in across) {
            val taken = ownersOf(pins)
            val beside = pulledIn(slot, tile.size).takeIf { at -> cellsOf(at, tile.size)?.none { it in taken } == true }
            val at = beside ?: freeFor(tile.size, slot, taken)
            if (at != null) pins = pins + (at to tile) else freeFor(TileSize.Small, slot, taken)?.let { pins = pins + (it to tile.copy(size = TileSize.Small)) }
        }
        if (pins.size < layout.pins.size) return
        edit(pins)
        pins.entries.firstOrNull { it.value.id == focusedId }?.let { cursor = it.key }
    }

    private fun letGo() {
        source = null
        trying = null
    }

    /** What stands with its upper left cell at [slot]. */
    fun at(slot: Int): Tile? = shown[slot]
    fun isFree(slot: Int) = slot !in owners

    fun focus(slot: Int): Boolean {
        if (slot !in SLOTS || slot == cursor) return false
        if (moving && !canCarryTo(slot)) return false
        cursor = slot
        return true
    }

    private fun canCarryTo(slot: Int): Boolean {
        return arranged(layout.pins - (source ?: return false), held ?: return false, slot, source, isOneStrip) != null
    }

    fun goTo(page: Int): Boolean = focus(page * PER_PAGE + cursor % PER_PAGE)

    val row get() = rowOf(cursor)
    val column get() = columnOf(cursor)

    /** Whole pages stand side by side, one of them or two. */
    fun firstVisible(columns: Int) = (page * SECTION / columns * columns).coerceAtMost(COLUMNS - columns)

    /**
     * The first column to show when Home slides along, from where it stands now. It only moves as far as it has to, and
     * keeps the next column in sight, so it is clear that there is more.
     */
    fun slideFrom(first: Int, columns: Int): Int {
        val from = columnOf(place)
        val to = from + (focused?.size ?: TileSize.Small).cols - 1
        val beside = if (to - from + 3 <= columns) 1 else 0
        val end = lastFirst(columns)
        return first.coerceIn(to + 1 + beside - columns, from - beside).coerceIn(0, end)
    }

    /** The cell for the outline after a finger has moved Home to [first]: the same one while it is still in sight. */
    fun slideTarget(first: Int, columns: Int): Int {
        val least = if (first == 0) 0 else first + 1
        val end = lastFirst(columns)
        val most = first + columns - if (first >= end) 1 else 2
        return slot(column.coerceIn(least, most), row)
    }

    /** Empty cells are valid destinations. Swipes and button navigation share the same fixed extent. */
    fun lastFirst(columns: Int) = COLUMNS - columns

    /** A horizontal swipe changes the window, never the selected row or saved layout. */
    fun panTarget(first: Int, columns: Int): Int {
        val screen = (first / columns.toFloat()).roundToInt().coerceIn(0, COLUMNS / columns - 1)
        return slot(screen * columns + column % columns, row)
    }

    fun step(action: PadAction, columns: Int = SECTION): Boolean = when (action) {
        // What is turned is what fits on the screen: two pages at once where two stand side by side.
        PadAction.PrevPage -> if (isOneStrip) jump(-columns) else goTo(page - columns / SECTION)
        PadAction.NextPage -> if (isOneStrip) jump(columns) else goTo(page + columns / SECTION)
        else -> if (moving) carry(action) else walk(action)
    }

    /** Unlike a whole page turn, a jump along the strip may have less than a screen left. */
    private fun jump(by: Int): Boolean {
        val end = COLUMNS - (held?.size?.cols ?: 1)
        val target = if (by < 0) (column + by).coerceAtLeast(0) else (column + by).coerceAtMost(end)
        if (by > 0 && target <= column) return false
        return focus(slot(target, row))
    }

    /** From tile to tile. The line the player is on is kept through wide and tall ones. */
    private fun walk(action: PadAction): Boolean {
        val from = place
        val size = shown[from]?.size ?: TileSize.Small
        return when (action) {
            PadAction.Up -> rowOf(from) > 0 && focus(slot(column, rowOf(from) - 1))
            PadAction.Down -> rowOf(from) + size.rows < ROWS && focus(slot(column, rowOf(from) + size.rows))
            PadAction.Left -> columnOf(from) > 0 && focus(slot(columnOf(from) - 1, row))
            PadAction.Right -> columnOf(from) + size.cols < COLUMNS && focus(slot(columnOf(from) + size.cols, row))
            else -> false
        }
    }

    /** One cell further, or as many as it takes to get a wide tile over the edge of a page. */
    private fun carry(action: PadAction): Boolean {
        val (across, down) = when (action) {
            PadAction.Up -> 0 to -1
            PadAction.Down -> 0 to 1
            PadAction.Left -> -1 to 0
            PadAction.Right -> 1 to 0
            else -> return false
        }
        for (far in 1..MOST_LEAPT) {
            val column = column + across * far
            val row = row + down * far
            if (column !in 0 until COLUMNS || row !in 0 until ROWS) return false
            val slot = slot(column, row)
            if (focus(slot)) return true
        }
        return false
    }

    private fun slotOf(app: AppRef) = layout.pins.entries.firstOrNull { it.value.app?.isSameApp(app) == true }?.key
    fun contains(app: AppRef) = slotOf(app) != null

    fun containsShelf(id: String) = layout.pins.values.any { it.shelf?.id == id }
    fun containsGame(id: String) = layout.pins.values.any { it.game?.id == id }
    fun containsWidget(id: String) = layout.pins.values.any { it.widget == id }

    // Picture playback follows the page, not each cursor step. Keep the order of the preview while carrying.
    private val shownByPage by derivedStateOf { shown.entries.groupBy({ it.key / PER_PAGE }, { it.value }) }
    fun onPage(): List<Tile> = shownByPage[page].orEmpty()
    val tiles: Collection<Tile> get() = layout.pins.values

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
        val here = old ?: cursor.takeIf { focused == null } ?: freeFor(TileSize.Small, cursor, owners, isOneStrip) ?: return false
        focus(here)
        if (!enabled) toggleLayout()
        return old != null || pin(tile)
    }

    fun migrate(moves: Map<String, String>) {
        if (moves.isEmpty()) return
        val next = layout.pins.mapValues { (_, tile) ->
            val game = tile.game ?: return@mapValues tile
            moves[game.id]?.let { tile.copy(game = game.copy(id = it)) } ?: tile
        }
        if (next != layout.pins) update(layout.copy(pins = next))
    }

    /** Both the live gallery and the actual insertion fit around the selected cell, never over a neighbour. */
    private fun fit(tile: Tile): Pair<Int, TileSize>? {
        val sizes = listOf(tile.size) + sizesOf(tile).filter { it.cells < tile.size.cells }.sortedByDescending { it.cells } + TileSize.Small
        return sizes.firstNotNullOfOrNull { size -> vacantAnchor(cursor, size)?.let { it to size } }
    }

    private fun vacantAnchor(cell: Int, size: TileSize, except: Int? = null): Int? =
        anchorsOver(cell, size, isOneStrip).firstOrNull { at ->
            cellsOf(at, size, isOneStrip)?.all { owners[it] == null || owners[it] == except } == true
        }

    fun previewSize(tile: Tile): TileSize = fit(tile)?.second ?: tile.size

    fun pin(tile: Tile): Boolean {
        if (moving || focused != null || (!tile.isPin && !isWidget(tile.widget))) return false
        val old = slotOf(tile)
        if (old != null) return move(old)
        val (at, size) = fit(tile) ?: return false
        added = tile.id
        cursor = at
        edit(layout.pins + (at to tile.copy(size = size)))
        return true
    }

    fun lift() {
        if (moving || focused == null) return
        cursor = place
        source = cursor
    }

    fun drop() {
        if (!moving) return
        val pins = shown
        letGo()
        edit(pins)
    }

    /** A tap names a cell inside the footprint, not necessarily its top left. Never drop at a stale cursor. */
    fun dropAt(cell: Int): Boolean {
        val tile = held ?: return false
        if (cell !in SLOTS) return false
        if (cell != cursor && !anchorsOver(cell, tile.size, isOneStrip).any(::focus)) return false
        drop()
        return true
    }

    private fun move(from: Int): Boolean {
        val tile = layout.pins[from] ?: return false
        val vacant = vacantAnchor(cursor, tile.size, except = from)
        val anchors = vacant?.let { listOf(it) } ?: anchorsOver(cursor, tile.size, isOneStrip)
        val others = layout.pins - from
        for (at in anchors) {
            val pins = arranged(others, tile, at, from, isOneStrip) ?: continue
            cursor = at
            edit(pins)
            return true
        }
        return false
    }

    fun cancel() {
        cursor = source ?: return
        letGo()
    }

    /** Gives the tile in focus another size. Its neighbours make room; false when there is none left on Home. */
    fun resize(size: TileSize): Boolean {
        val from = place
        val tile = layout.pins[from]?.takeIf { !moving && size in sizesOf(it) } ?: return false
        val at = vacantAnchor(from, size, except = from) ?: pulledIn(from, size)
        val next = arranged(layout.pins - from, tile.copy(size = size), at, null, isOneStrip) ?: return false
        cursor = at
        edit(next)
        return true
    }

    /** The next size for the tile being carried. It is only kept when the tile is put down. */
    fun stepSize(by: Int): Boolean {
        val tile = held ?: return false
        val sizes = sizesOf(tile)
        val size = sizes.getOrNull(sizes.indexOf(tile.size) + by) ?: return false
        val at = pulledIn(cursor, size)
        arranged(layout.pins - source!!, tile.copy(size = size), at, source, isOneStrip) ?: return false
        cursor = at
        trying = size
        return true
    }

    /** The place nearest to [slot] from which a tile of this size stays on its page. */
    private fun pulledIn(slot: Int, size: TileSize): Int {
        val column = columnOf(slot)
        val end = if (isOneStrip) COLUMNS else (column / SECTION + 1) * SECTION
        return slot(column.coerceAtMost(end - size.cols), rowOf(slot).coerceAtMost(ROWS - size.rows))
    }

    fun setScreen(screen: LaunchPreference?) = change(focused?.id) { it.copy(opensOn = screen) }

    fun change(id: String?, to: (Tile) -> Tile) {
        if (id == null || moving) return
        edit(layout.pins.mapValues { (_, tile) -> if (tile.id == id) to(tile) else tile })
    }

    fun remove() {
        if (moving) return
        val at = place
        removed = focused?.let { at to it }
        edit(layout.pins - at)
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

    /** Something to see on a new Home before there are games. It is not the arrangement of games itself, see [seed]. */
    fun start() {
        if (isSeeded || moving || layout.pins.isNotEmpty()) return
        update(layout.copy(pins = starterPins))
    }

    /** Once, for a Home nobody has touched yet. After that an empty one is what the player wants. */
    fun seed(pins: Map<Int, Tile>) {
        if (isSeeded || moving) return
        update(layout.copy(seeded = true, pins = if (layout.pins.isEmpty() || layout.pins == starterPins) pins else layout.pins))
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
        const val SECTION = 4

        /** On one wide screen the rows are low, so two pages stand side by side to fill it. */
        private const val WIDE_SECTION = 2 * SECTION
        /** Always an even number, so the wide screen ends with a whole one of its own. */
        const val PAGES = 8
        const val COLUMNS = PAGES * SECTION
        const val PER_PAGE = ROWS * SECTION
        private const val MOST_LEAPT = 2
        private val SLOTS = 0 until PAGES * PER_PAGE

        fun slot(column: Int, row: Int) = column / SECTION * PER_PAGE + row * SECTION + column % SECTION
        fun columnOf(slot: Int) = slot / PER_PAGE * SECTION + slot % SECTION
        fun rowOf(slot: Int) = slot % PER_PAGE / SECTION
        fun columns(width: Int, height: Int) = if (height > 0 && width * 2 >= height * 3) WIDE_SECTION else SECTION

        /** The cells a tile of this size covers from [slot] on, or null when it would leave its page, or Home as [oneStrip]. */
        fun cellsOf(slot: Int, size: TileSize, oneStrip: Boolean = false): List<Int>? {
            if (slot !in SLOTS || rowOf(slot) + size.rows > ROWS) return null
            val column = columnOf(slot)
            if (if (oneStrip) column + size.cols > COLUMNS else column % SECTION + size.cols > SECTION) return null
            return (0 until size.rows).flatMap { down -> (0 until size.cols).map { across -> slot(column + across, rowOf(slot) + down) } }
        }

        private fun ownersOf(pins: Map<Int, Tile>): Map<Int, Int> = buildMap {
            pins.forEach { (slot, tile) -> cellsOf(slot, tile.size, true)?.forEach { put(it, slot) } }
        }

        /** Every place from which a tile of this size covers [cell], beginning with the cell itself. */
        private fun anchorsOver(cell: Int, size: TileSize, oneStrip: Boolean): List<Int> = buildList {
            val first = if (oneStrip) 0 else columnOf(cell) / SECTION * SECTION
            for (up in 0 until size.rows) for (left in 0 until size.cols) {
                if (columnOf(cell) - left >= first && rowOf(cell) - up >= 0) add(slot(columnOf(cell) - left, rowOf(cell) - up))
            }
        }

        /** The free place nearest to [near], the same page first. */
        private fun freeFor(size: TileSize, near: Int, taken: Map<Int, Int>, oneStrip: Boolean = false): Int? = SLOTS
            .filter { slot -> cellsOf(slot, size, oneStrip)?.none { it in taken } == true }
            .minByOrNull { slot ->
                val pages = if (oneStrip) 0 else abs(slot / PER_PAGE - near / PER_PAGE)
                pages * PER_PAGE * SECTION + abs(columnOf(slot) - columnOf(near)) + abs(rowOf(slot) - rowOf(near)) * SECTION
            }

        /**
         * Puts [held] down at [to]. What lies there makes room: it goes where [held] came [from] if it fits
         * there, else to the nearest free place. Null when something would be left without one.
         */
        fun arranged(others: Map<Int, Tile>, held: Tile, to: Int, from: Int?, oneStrip: Boolean = false): Map<Int, Tile>? {
            val cells = cellsOf(to, held.size, oneStrip)?.toSet() ?: return null
            val (inTheWay, staying) = others.entries.sortedBy { it.key }.partition { (slot, tile) -> cellsOf(slot, tile.size, true).orEmpty().any { it in cells } }
            var pins = staying.associate { it.key to it.value } + (to to held)
            for ((slot, tile) in inTheWay.sortedByDescending { it.value.size.cells }) {
                val taken = ownersOf(pins)
                val back = from?.takeIf { place -> cellsOf(place, tile.size, oneStrip)?.none { it in taken } == true }
                pins = pins + ((back ?: freeFor(tile.size, slot, taken, oneStrip) ?: return null) to tile)
            }
            return pins
        }

        /** Home before there are games. The ids are fixed, which is how an untouched one is told from one the player changed. */
        internal val starterPins: Map<Int, Tile> = mapOf(
            0 to starter(ContinueWidget.ID, TileSize.Wide),
            2 to starter(ClockWidget.ID, TileSize.Wide),
            4 to starter(SystemsWidget.ID, TileSize.Small),
            6 to starter(PictureWidget.ID, TileSize.Large),
            8 to starter(PlaytimeWidget.ID, TileSize.Wide),
        )

        private fun starter(widget: String, size: TileSize) = Tile("starter-$widget", widget, size)

        /**
         * What Home looks like the first time there are games: the way back into the last one, the platforms,
         * and a few games to start with, one of them large.
         */
        fun firstPins(platforms: List<ShelfPin>, games: List<GamePin>, continueId: String, id: () -> String = ::newId): Map<Int, Tile> = buildMap {
            put(0, Tile(id(), continueId, TileSize.Wide))
            fun shelf(slot: Int, at: Int) { platforms.getOrNull(at)?.let { put(slot, Tile(id(), ShelfPin.WIDGET, shelf = it)) } }
            fun game(slot: Int, at: Int, size: TileSize = TileSize.Small) { games.getOrNull(at)?.let { put(slot, Tile(id(), GamePin.WIDGET, size, game = it)) } }
            shelf(2, 0)
            shelf(3, 1)
            shelf(4, 2)
            shelf(5, 3)
            game(6, 0, TileSize.Large)
            game(8, 1)
            game(9, 2)
            // A small library leaves room for something else that is worth a look.
            if (platforms.size <= 2) put(4, Tile(id(), ClockWidget.ID, TileSize.Wide))
            if (games.size <= 1) put(8, Tile(id(), PlaytimeWidget.ID, TileSize.Wide))
            // The second page, which stands beside the first one on a wide screen.
            if (platforms.size <= SECTION) return@buildMap
            put(PER_PAGE, Tile(id(), ClockWidget.ID, TileSize.Wide))
            shelf(PER_PAGE + 2, 4)
            shelf(PER_PAGE + 3, 5)
            game(PER_PAGE + 4, 3, TileSize.Large)
            put(PER_PAGE + 6, Tile(id(), SystemsWidget.ID))
            shelf(PER_PAGE + 7, 6)
            put(PER_PAGE + 10, Tile(id(), PlaytimeWidget.ID, TileSize.Wide))
        }
    }
}
