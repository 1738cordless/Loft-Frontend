package dev.cordless.loft.ui.screens.systems

import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.input.RepeatTimings
import dev.cordless.loft.data.browse.FAVOURITES_GROUP
import dev.cordless.loft.data.browse.RECENT_GROUP
import dev.cordless.loft.data.browse.isGroup
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.NaturalOrder
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemEntry

internal enum class Level { Systems, Games, Detail }
internal enum class CollectionScope { Platforms, Games }
internal enum class SelectionScope { Platform, Game, None }

internal enum class Loading { Waiting, Ready, Failed }

/**
 * Everything the Systems screen knows: which level is open, what has focus on each, and how it is
 * shown. The stage and the hands both draw this object. Focus is kept by id, not by position, so it
 * stays on the same game when the view or the order changes.
 */
internal class LibraryState(
    /** Milliseconds, for telling a long hold from a few quick presses. */
    private val clock: () -> Long,
    private val onSave: ((LibraryPrefs) -> LibraryPrefs) -> Unit = {},
    /** A system's place among all that Loft knows, or null when it is not one of those. */
    private val placeOf: (String) -> Int? = { null },
    private val onFavourite: ((String, Boolean) -> Unit)? = null,
) {
    var loading by mutableStateOf(Loading.Waiting)
        private set
    var prefs by mutableStateOf(LibraryPrefs())
        private set
    private var entries by mutableStateOf<List<SystemEntry>>(emptyList())

    /** Shelves that gather games from several platforms. They stand in front, in the order they came. */
    private var groups by mutableStateOf<List<SystemEntry>>(emptyList())

    var level by mutableStateOf(Level.Systems)
        private set
    private var focusedSystemId by mutableStateOf("")
    private val focusedGameIds = mutableStateMapOf<String, String>()

    /** Kept after going back, so the closing animation still has something to show. */
    var openSystemId by mutableStateOf("")
        private set

    /** True while the player travels along the cross, whatever view the next system prefers. */
    private var stayInCross by mutableStateOf(false)

    /** Reported by the layout, since only it knows how many covers fit side by side. */
    var systemColumns by mutableIntStateOf(1)
    var gameColumns by mutableIntStateOf(1)
    private var column: Int? = null

    /** The large letter or number shown while a direction is held for a while. */
    var badge by mutableStateOf<String?>(null)
        private set
    private var pressedAt = 0L

    /** The platforms alone, sorted. */
    val platforms: List<SystemEntry> by derivedStateOf {
        when (prefs.sort) {
            SystemSort.Maker -> entries
            SystemSort.Name -> entries.sortedWith(compareBy(NaturalOrder) { it.system.name })
            SystemSort.MostGames -> entries.sortedByDescending { it.games.size }
        }
    }
    val systems: List<SystemEntry> by derivedStateOf { if (prefs.groups) groups + platforms else platforms }
    val systemIndex: Int by derivedStateOf {
        systems.indexOfFirst { it.system.id == focusedSystemId }.coerceAtLeast(0)
    }
    val system: SystemEntry? get() = systems.getOrNull(systemIndex)

    private class Shelf(val games: State<List<Game>>, val focus: State<Int>)

    private val shelves = HashMap<String, Shelf>()

    fun entry(systemId: String): SystemEntry? = (if (isGroup(systemId)) groups else entries).firstOrNull { it.system.id == systemId }

    /** The platform a game on shelf [systemId] belongs to: the shelf itself, except on one that gathers games. */
    fun platformOf(systemId: String, game: Game): SystemDef? =
        (if (isGroup(systemId)) entry(game.systemId) else entry(systemId))?.system

    /** The same in setup, and whatever else is in the library, so each system keeps its colour. */
    fun lookIndexOf(systemId: String): Int = when {
        systemId == FAVOURITES_GROUP -> FAVOURITES_HUE
        systemId == RECENT_GROUP -> RECENT_HUE
        isGroup(systemId) -> systemId.takeLastWhile(Char::isDigit).toIntOrNull() ?: 0
        else -> placeOf(systemId) ?: entries.indexOfFirst { it.system.id == systemId }.coerceAtLeast(0)
    }

    /** How a system is dressed: its colour, its mark and, if the player chose one, its picture. */
    fun dressOf(system: SystemDef): SystemDress {
        val saved = prefs.of(system.id)
        return SystemDress(hueAt(saved.hue ?: lookIndexOf(system.id)), saved.mark ?: system.mark, saved.cover)
    }

    fun hueOf(systemId: String): Color = hueAt(prefs.of(systemId).hue ?: lookIndexOf(systemId))

    fun games(systemId: String): List<Game> = shelf(systemId).games.value
    fun gameIndex(systemId: String): Int = shelf(systemId).focus.value
    fun game(systemId: String): Game? = games(systemId).getOrNull(gameIndex(systemId))
    val game: Game? get() = system?.let { game(it.system.id) }

    val shelfView: LibraryView get() = prefs.shelfView
    fun gamesView(systemId: String): LibraryView = if (stayInCross) LibraryView.Cross else prefs.viewOf(systemId)

    /** True when the open system is drawn inside the cross of systems rather than on its own. */
    val gamesInShelfCross: Boolean
        get() = shelfView == LibraryView.Cross && gamesView(openSystemId) == LibraryView.Cross

    val collectionScope get() = if (level == Level.Systems) CollectionScope.Platforms else CollectionScope.Games
    val selectionScope get() = when {
        system == null -> SelectionScope.None
        level == Level.Systems -> SelectionScope.Platform
        game != null -> SelectionScope.Game
        else -> SelectionScope.None
    }

    private var liveFavourites by mutableStateOf<Set<String>?>(null)
    fun syncFavourites(ids: Set<String>) { liveFavourites = ids }
    fun isFavourite(game: Game): Boolean = game.id in (liveFavourites ?: prefs.of(game.systemId).favourites)

    val hasLongList: Boolean
        get() = when (level) {
            Level.Systems -> systems.size
            Level.Games -> system?.games?.size ?: 0
            Level.Detail -> 0
        } > LONG_LIST

    /** Reconcile by identity, falling back to the neighbour when the last selected file disappears. */
    fun load(entries: List<SystemEntry>, saved: LibraryPrefs, moves: Map<String, String> = emptyMap()) {
        val oldSystem = focusedSystemId
        val oldIndex = systemIndex
        val oldGame = game?.id
        val oldPosition = if (oldGame == null) 0 else gameIndex(oldSystem)
        shelves.clear()
        this.entries = entries.filter { it.games.isNotEmpty() }
        prefs = saved
        val kept = entry(oldSystem) != null
        focusedSystemId = when {
            kept -> oldSystem
            // The first time, the outline starts on a platform. What stands in front of it is one step away.
            oldSystem.isEmpty() -> platforms.firstOrNull()?.system?.id.orEmpty()
            else -> systems.getOrNull(minOf(oldIndex, systems.lastIndex))?.system?.id.orEmpty()
        }
        openSystemId = focusedSystemId
        if (!kept) {
            level = Level.Systems
            stayInCross = false
        }
        for ((systemId, gameId) in focusedGameIds.toMap()) {
            moves[gameId]?.let { focusedGameIds[systemId] = it }
        }
        if (kept && oldGame != null) {
            val items = games(oldSystem)
            val previous = moves[oldGame] ?: oldGame
            val retained = items.any { it.id == previous }
            focusedGameIds[oldSystem] = if (retained) previous else items[minOf(oldPosition, items.lastIndex)].id
            if (!retained && level == Level.Detail) level = Level.Games
        }
        column = null
        badge = null
        loading = Loading.Ready
    }

    /** A favourite taken away or a game just played changes these alone, so the platforms are left as they are. */
    fun loadGroups(next: List<SystemEntry>) {
        val shelf = focusedSystemId.takeIf(::isGroup)
        val oldIndex = systemIndex
        val oldGame = shelf?.let { game(it)?.id }
        val oldPosition = if (oldGame == null) 0 else gameIndex(shelf)
        groups = next
        if (shelf == null) return
        val left = entry(shelf)?.games.orEmpty()
        when {
            left.isEmpty() -> {
                focusedSystemId = systems.getOrNull(minOf(oldIndex, systems.lastIndex))?.system?.id.orEmpty()
                level = Level.Systems
                stayInCross = false
                column = null
            }
            oldGame != null && left.none { it.id == oldGame } -> {
                focusedGameIds[shelf] = left[minOf(oldPosition, left.lastIndex)].id
                if (level == Level.Detail) level = Level.Games
                column = null
            }
            oldGame != null -> focusedGameIds[shelf] = oldGame
        }
    }

    fun catalogFailed() { loading = Loading.Failed }

    fun edit(change: (LibraryPrefs) -> LibraryPrefs) {
        prefs = change(prefs)
        onSave(change)
    }

    fun editSystem(systemId: String, change: (SystemPrefs) -> SystemPrefs) = edit { it.with(systemId, change) }

    fun chooseView(systemId: String?, view: LibraryView) {
        stayInCross = false
        column = null
        if (systemId == null) {
            edit { it.copy(shelf = it.shelf.copy(view = view)) }
        } else {
            editSystem(systemId) { it.copy(look = it.look.copy(view = view)) }
        }
    }

    fun move(action: PadAction, isRepeat: Boolean): PadResult {
        if (!isRepeat) {
            pressedAt = clock()
            badge = null
        }
        val result = when (level) {
            Level.Systems -> moveInSystems(action)
            Level.Games -> moveInGames(action, isRepeat)
            Level.Detail -> PadResult.Edge
        }
        if (isRepeat && result == PadResult.Moved) updateBadge()
        return result
    }

    fun hideBadge() {
        badge = null
    }

    private fun moveInSystems(action: PadAction): PadResult = when {
        shelfView != LibraryView.Cross -> moveTo(step(shelfView, Cursor(systemIndex, column), systems.size, systemColumns, action))
        action == PadAction.Left -> moveTo(stepLine(Cursor(systemIndex), systems.size, -1))
        action == PadAction.Right -> moveTo(stepLine(Cursor(systemIndex), systems.size, 1))
        action == PadAction.Down && !system?.games.isNullOrEmpty() -> {
            enter()
            stayInCross = true
            PadResult.Moved
        }
        else -> PadResult.Edge
    }

    private fun moveInGames(action: PadAction, isRepeat: Boolean): PadResult {
        val id = system?.system?.id ?: return PadResult.Edge
        val view = gamesView(id)
        if (view == LibraryView.Cross) {
            if (action == PadAction.Left) return travel(-1)
            if (action == PadAction.Right) return travel(1)
        }
        val next = step(view, Cursor(gameIndex(id), column), games(id).size, gameColumns, action)
        if (next != null) {
            focusGame(id, games(id)[next.index].id)
            column = next.column
            return PadResult.Moved
        }
        // Up from the first hanging game climbs back onto the line of systems. A held direction
        // stops first, so nobody overshoots out of the list.
        if (view == LibraryView.Cross && action == PadAction.Up && gamesInShelfCross && !isRepeat) {
            level = Level.Systems
            return PadResult.Moved
        }
        return PadResult.Edge
    }

    private fun moveTo(next: Cursor?): PadResult {
        next ?: return PadResult.Edge
        focusedSystemId = systems[next.index].system.id
        column = next.column
        return PadResult.Moved
    }

    private fun travel(by: Int): PadResult {
        val moved = stepSystem(by)
        if (moved) stayInCross = true
        return if (moved) PadResult.Moved else PadResult.Edge
    }

    /** The system before or after this one, staying on the same level. */
    fun stepSystem(by: Int): Boolean {
        val wasCross = level == Level.Games && gamesView(openSystemId) == LibraryView.Cross
        val next = systems.getOrNull(systemIndex + by) ?: return false
        focusedSystemId = next.system.id
        column = null
        badge = null
        if (level != Level.Systems) {
            openSystemId = focusedSystemId
            stayInCross = wasCross
        }
        return true
    }

    fun focusSystem(systemId: String) {
        focusedSystemId = systemId
        column = null
        if (level != Level.Systems) openSystemId = systemId
    }

    fun focusGame(systemId: String, gameId: String) {
        focusedGameIds[systemId] = gameId
        column = null
    }

    /** Goes to one game, from wherever a finger found it. Only the cross shows games beside systems. */
    fun enterGame(systemId: String, gameId: String) {
        focusSystem(systemId)
        if (level == Level.Systems) {
            enter()
            stayInCross = true
        }
        focusGame(systemId, gameId)
    }

    fun openSystem() {
        if (system == null) return
        stayInCross = false
        enter()
    }

    private fun enter() {
        openSystemId = focusedSystemId
        column = null
        badge = null
        level = Level.Games
    }

    fun openDetail() {
        if (game == null) return
        badge = null
        level = Level.Detail
    }

    fun back(): PadResult {
        level = when (level) {
            Level.Systems -> return PadResult.Ignored
            Level.Games -> Level.Systems
            Level.Detail -> Level.Games
        }
        column = null
        badge = null
        return PadResult.WentBack
    }

    fun toggleFavourite(): PadResult {
        val shelf = system?.system?.id?.takeIf { level != Level.Systems } ?: return PadResult.Ignored
        val game = game ?: return PadResult.Ignored
        val add = !isFavourite(game)
        // Pins focus to this game before the list may be put in a new order.
        focusGame(shelf, game.id)
        if (onFavourite != null) {
            onFavourite(game.id, add)
        } else {
            editSystem(game.systemId) { it.copy(favourites = if (add) it.favourites + game.id else it.favourites - game.id) }
        }
        return if (add) PadResult.ToggledOn else PadResult.ToggledOff
    }

    private fun updateBadge() {
        if (clock() - pressedAt < holdBeforeBadge) return
        badge = when (level) {
            Level.Systems -> if (prefs.sort == SystemSort.Name) mark(systems, systemIndex) { it.system.name } else null
            Level.Games -> system?.system?.id?.let { id ->
                val byName = !isGroup(id) && prefs.of(id).sort != GameSort.FavouritesFirst
                if (byName) mark(games(id), gameIndex(id)) { it.title } else null
            }
            Level.Detail -> null
        }
    }

    private fun <T> mark(items: List<T>, index: Int, name: (T) -> String) =
        placeMark(name(items.first()) to name(items.last()), name(items[index]), index)

    private fun shelf(systemId: String): Shelf = shelves.getOrPut(systemId) {
        // The order only depends on these two, so changing a cover size never sorts 500 games again.
        val order = derivedStateOf {
            val saved = prefs.of(systemId)
            saved.sort to if (saved.sort == GameSort.FavouritesFirst) (liveFavourites ?: saved.favourites) else emptySet()
        }
        val games = derivedStateOf {
            val all = entry(systemId)?.games.orEmpty()
            // What gathers games already has its own order: played last, or the one the player gave it.
            if (isGroup(systemId)) all else sorted(all, order.value.first, order.value.second)
        }
        val focus = derivedStateOf {
            val wanted = focusedGameIds[systemId]
            games.value.indexOfFirst { it.id == wanted }.coerceAtLeast(0)
        }
        Shelf(games, focus)
    }

    private fun sorted(games: List<Game>, sort: GameSort, favourites: Set<String>): List<Game> {
        val byName = games.sortedWith(compareBy(NaturalOrder) { it.title })
        return when (sort) {
            GameSort.Name -> byName
            GameSort.NameReversed -> byName.asReversed()
            GameSort.FavouritesFirst -> byName.sortedByDescending { it.id in favourites }
        }
    }

    companion object {
        const val LONG_LIST = 40
        private const val FAVOURITES_HUE = 4
        private const val RECENT_HUE = 5
        private val holdBeforeBadge = RepeatTimings().fastAfter
    }
}
