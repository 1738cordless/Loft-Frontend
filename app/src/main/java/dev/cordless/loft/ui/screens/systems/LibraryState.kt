package dev.cordless.loft.ui.screens.systems

import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.input.RepeatTimings
import dev.cordless.loft.data.browse.AddedGames
import dev.cordless.loft.data.browse.GameVersions
import dev.cordless.loft.data.browse.VersionMark
import dev.cordless.loft.data.browse.collectionOf
import dev.cordless.loft.data.browse.groupHue
import dev.cordless.loft.data.browse.RECENT_GROUP
import dev.cordless.loft.data.browse.isGroup
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.NaturalOrder
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.data.play.PlayHistory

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

    /** The letters before and after the one on the badge, while the player jumps from one to the next. */
    var badgeAround by mutableStateOf<Pair<String?, String?>?>(null)
        private set
    private var pressedAt = 0L

    /** The platforms alone, sorted. */
    private val orderedPlatforms: List<SystemEntry> by derivedStateOf {
        when (prefs.sort) {
            SystemSort.Maker -> entries
            SystemSort.Name -> entries.sortedWith(compareBy(NaturalOrder) { it.system.name })
            SystemSort.MostGames -> entries.sortedByDescending { it.games.size }
            null -> {
                val places = prefs.platformOrder.distinct().withIndex().associate { it.value to it.index }
                // Stable sort keeps newly scanned platforms in maker order at the end.
                entries.sortedBy { places[it.system.id] ?: Int.MAX_VALUE }
            }
        }
    }
    val platforms: List<SystemEntry> by derivedStateOf {
        orderedPlatforms.filterNot { it.system.id in prefs.hiddenPlatforms }
    }
    val hiddenPlatforms: List<SystemEntry> by derivedStateOf {
        (groups.filter { it.system.id == RECENT_GROUP } + orderedPlatforms).filter { it.system.id in prefs.hiddenPlatforms }
    }
    val systems: List<SystemEntry> by derivedStateOf {
        // A Home shortcut can still open a hidden shelf. Include it only for that visit.
        val shown = if (level != Level.Systems && openSystemId in prefs.hiddenPlatforms) {
            orderedPlatforms.filter { it.system.id == openSystemId || it.system.id !in prefs.hiddenPlatforms }
        } else platforms
        if (!prefs.groups) shown else groups.filterNot {
            it.system.id in prefs.hiddenPlatforms && (level == Level.Systems || openSystemId != it.system.id)
        } + shown
    }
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
        isGroup(systemId) -> groupHue(systemId)
        else -> placeOf(systemId) ?: entries.indexOfFirst { it.system.id == systemId }.coerceAtLeast(0)
    }

    /** How a system is dressed: its colour, its mark and, if the player chose one, its picture. */
    fun dressOf(system: SystemDef): SystemDress {
        val saved = prefs.of(system.id)
        return SystemDress(hueAt(saved.hue ?: lookIndexOf(system.id)), saved.mark ?: system.mark, saved.cover, prefs.shelf.logoCards)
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
    fun syncFavourites(ids: Set<String>) = keepingPage { liveFavourites = ids }
    fun isFavourite(game: Game): Boolean = game.id in (liveFavourites ?: prefs.of(game.systemId).favourites)

    private var plays by mutableStateOf(PlayHistory(), referentialEqualityPolicy())
    private var added by mutableStateOf(AddedGames(), referentialEqualityPolicy())
    private var versions by mutableStateOf(GameVersions(), referentialEqualityPolicy())
    fun syncPlays(history: PlayHistory) = keepingPage { plays = history }
    fun playOf(gameId: String) = plays.of(gameId)
    fun syncAdded(games: AddedGames) { added = games }
    fun syncVersions(found: GameVersions) = keepingPage { versions = found }

    /** What tells a game apart from the others with its title. */
    fun marksOf(game: Game): List<VersionMark> = versions.of(game.id)

    /** A game can leave the shelf it is on by what is said about it. Its own page never turns into another game's. */
    private inline fun keepingPage(change: () -> Unit) {
        val before = game?.id
        change()
        if (level == Level.Detail && game?.id != before) level = Level.Games
    }

    // Putting a collection in order

    /** What the shelf shows while a game is carried, and until the collection itself says the same. */
    private class Carry(val shelfId: String, val gameId: String, val from: List<String>, val order: List<String>, val isHeld: Boolean = true)
    private var carry by mutableStateOf<Carry?>(null)

    /** The game that is being carried to another place. */
    val carried: String? get() = carry?.takeIf { it.isHeld }?.gameId

    val canLift: Boolean get() = level != Level.Systems && openSystemId.let { collectionOf(it) != null && games(it).size > 1 }

    /** Takes hold of the focused game. A collection in any other order goes back to the player's own, which is the one that can be changed. */
    fun lift(): Boolean {
        val id = openSystemId
        val held = game?.takeIf { canLift } ?: return false
        if (prefs.sortOf(id) != null || prefs.of(id).show != GameShow.All) edit { it.withSort(id, null).with(id) { saved -> saved.copy(show = GameShow.All) } }
        level = Level.Games
        focusGame(id, held.id)
        val order = games(id).map { it.id }
        carry = Carry(id, held.id, order, order)
        return true
    }

    fun carry(action: PadAction): PadResult {
        val now = carry ?: return PadResult.Edge
        val at = now.order.indexOf(now.gameId)
        val next = step(gamesView(now.shelfId), Cursor(at, column), now.order.size, gameColumns, action) ?: return PadResult.Edge
        carry = Carry(now.shelfId, now.gameId, now.from, now.order.moved(at, next.index))
        column = next.column
        return PadResult.Moved
    }

    /** Where the carried game came to stand. */
    data class Placed(val collectionId: String, val gameId: String, val before: String?)

    /** Lets go of the game. Null when it stands where it was. */
    fun drop(): Placed? {
        val now = carry ?: return null
        val collection = collectionOf(now.shelfId)
        if (now.order == now.from || collection == null) {
            carry = null
            return null
        }
        carry = Carry(now.shelfId, now.gameId, now.from, now.order, isHeld = false)
        return Placed(collection, now.gameId, now.order.getOrNull(now.order.indexOf(now.gameId) + 1))
    }

    fun cancelCarry() {
        if (carried != null) carry = null
    }

    private val facts = object : ShelfFacts {
        override fun isFavourite(game: Game) = this@LibraryState.isFavourite(game)
        override fun playOf(gameId: String) = this@LibraryState.playOf(gameId)
        override fun addedOrder(gameId: String) = added.orderOf(gameId)
        override fun hasSeveralVersions(gameId: String) = versions.hasSeveral(gameId)
    }

    /** True while the open shelf has games but shows none of them. */
    fun isFilteredEmpty(systemId: String): Boolean = games(systemId).isEmpty() && !entry(systemId)?.games.isNullOrEmpty()

    fun showAll(systemId: String) = editSystem(systemId) { it.copy(show = GameShow.All) }

    val hasLongList: Boolean
        get() = when (level) {
            Level.Systems -> systems.size
            Level.Games -> system?.let { games(it.system.id).size } ?: 0
            Level.Detail -> 0
        } > LONG_LIST

    /** Reconcile by identity, falling back to the neighbour when the last selected file disappears. */
    fun load(entries: List<SystemEntry>, saved: LibraryPrefs, moves: Map<String, String> = emptyMap()) {
        val oldSystem = focusedSystemId
        val oldIndex = systemIndex
        val oldGame = game?.id
        val oldPosition = if (oldGame == null) 0 else gameIndex(oldSystem)
        shelves.clear()
        carry = null
        this.entries = entries.filter { it.games.isNotEmpty() }
        prefs = saved
        val kept = systems.any { it.system.id == oldSystem }
        focusedSystemId = when {
            kept -> oldSystem
            // The first time, the outline starts on a platform. What stands in front of it is one step away.
            oldSystem.isEmpty() -> (platforms.firstOrNull() ?: systems.firstOrNull())?.system?.id.orEmpty()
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
        val items = if (kept) games(oldSystem) else emptyList()
        if (oldGame != null && items.isNotEmpty()) {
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
        if (loading == Loading.Ready && focusedSystemId.isEmpty() && systems.isNotEmpty()) {
            focusSystem(systems.first().system.id)
        }
        carry?.let { now -> if (!now.isHeld || entry(now.shelfId)?.games.orEmpty().none { it.id == now.gameId }) carry = null }
        if (shelf == null) return
        val left = games(shelf)
        when {
            entry(shelf)?.games.isNullOrEmpty() -> {
                focusedSystemId = systems.getOrNull(minOf(oldIndex, systems.lastIndex))?.system?.id.orEmpty()
                level = Level.Systems
                stayInCross = false
                column = null
            }
            left.isEmpty() -> if (level == Level.Detail) level = Level.Games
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

    fun hidePlatform(id: String) {
        if (id == RECENT_GROUP) {
            if (systems.none { it.system.id == id }) return
        } else if (platforms.none { it.system.id == id }) return
        val index = systemIndex
        val focused = system?.system?.id == id
        edit { it.copy(hiddenPlatforms = it.hiddenPlatforms + id) }
        if (focused) focusNeighbour(index)
    }

    fun restorePlatform(id: String) {
        if (hiddenPlatforms.none { it.system.id == id }) return
        edit { it.copy(hiddenPlatforms = it.hiddenPlatforms - id) }
        if (level == Level.Systems) focusSystem(id)
    }

    private fun focusNeighbour(index: Int) {
        level = Level.Systems
        stayInCross = false
        hideBadge()
        focusSystem(systems.getOrNull(minOf(index, systems.lastIndex))?.system?.id.orEmpty())
        openSystemId = focusedSystemId
    }

    fun choosePlatformSort(sort: SystemSort?) {
        val initial = if (sort == null && prefs.platformOrder.isEmpty()) orderedPlatforms.map { it.system.id } else null
        column = null
        edit { it.copy(sort = sort, platformOrder = initial ?: it.platformOrder) }
    }

    fun movePlatform(id: String, position: Int) {
        if (prefs.sort != null) return
        val visible = platforms.map { it.system.id }.toMutableList()
        val from = visible.indexOf(id)
        if (from < 0 || position !in visible.indices || position == from) return
        // Only refill visible slots, leaving temporarily unavailable platforms in place.
        val slots = (prefs.platformOrder + orderedPlatforms.map { it.system.id }).distinct()
        val present = visible.toSet()
        visible.removeAt(from)
        visible.add(position, id)
        val moved = visible.iterator()
        val order = slots.map { if (it in present) moved.next() else it }
        column = null
        edit { it.copy(platformOrder = order) }
    }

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
            hideBadge()
        }
        val result = when (level) {
            Level.Systems -> moveInSystems(action, isRepeat)
            Level.Games -> moveInGames(action, isRepeat)
            Level.Detail -> PadResult.Edge
        }
        if (isRepeat && result == PadResult.Moved) updateBadge()
        return result
    }

    fun hideBadge() {
        badge = null
        badgeAround = null
    }

    /** L2 and R2 inside a shelf: from letter to letter while it is in the order of names, else a good few games at a time. */
    fun jump(by: Int): PadResult {
        val id = system?.system?.id ?: return PadResult.Ignored
        val list = games(id)
        val at = gameIndex(id)
        val isByName = prefs.sortOf(id).isByName && list.isNotEmpty() && initialOf(list.first().title) != initialOf(list.last().title)
        fun initial(place: Int) = initialOf(list[place].title)
        val next = if (isByName) letterJump(list.size, at, by, ::initial) else pageJump(list.size, at, by * pageOf(id))
        if (next == null) return PadResult.Edge
        focusGame(id, list[next].id)
        badge = if (isByName) initial(next) else (next + 1).toString()
        badgeAround = if (!isByName) null else {
            val here = initial(next)
            val start = (next downTo 0).takeWhile { initial(it) == here }.last()
            list.getOrNull(start - 1)?.let { initialOf(it.title) } to (next until list.size).firstOrNull { initial(it) != here }?.let(::initial)
        }
        return PadResult.Moved
    }

    /** What a jump passes over where letters say nothing: as many rows as are in sight, or ten in a line. */
    private fun pageOf(systemId: String) = if (gamesView(systemId) == LibraryView.Grid) gameColumns * ROWS_IN_SIGHT else IN_A_LINE

    private fun moveInSystems(action: PadAction, isRepeat: Boolean): PadResult = when {
        shelfView == LibraryView.Carousel && action == PadAction.Up && !isRepeat && system != null -> {
            openSystem()
            PadResult.Opened
        }
        shelfView == LibraryView.Cross && action == PadAction.Right && !isRepeat && system != null -> {
            enter()
            stayInCross = true
            PadResult.Opened
        }
        else -> moveTo(step(shelfView, Cursor(systemIndex, column), systems.size, systemColumns, action))
    }

    private fun moveInGames(action: PadAction, isRepeat: Boolean): PadResult {
        val id = system?.system?.id ?: return PadResult.Edge
        val view = gamesView(id)
        if (view == LibraryView.Cross && action == PadAction.Left && !isRepeat) return back()
        val next = step(view, Cursor(gameIndex(id), column), games(id).size, gameColumns, action)
        if (next != null) {
            focusGame(id, games(id)[next.index].id)
            column = next.column
            return PadResult.Moved
        }
        if (view == LibraryView.Carousel && action == PadAction.Down && !isRepeat) return back()
        return PadResult.Edge
    }

    private fun moveTo(next: Cursor?): PadResult {
        next ?: return PadResult.Edge
        focusedSystemId = systems[next.index].system.id
        column = next.column
        return PadResult.Moved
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
        // A swipe or tap on the platform strip keeps the open Cross layout.
        if (level == Level.Games && openSystemId != systemId) {
            stayInCross = gamesView(openSystemId) == LibraryView.Cross
            hideBadge()
        }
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
        // Whoever asks for a game by name gets it, whatever the shelf was told to show.
        if (games(systemId).none { it.id == gameId } && entry(systemId)?.games?.any { it.id == gameId } == true) showAll(systemId)
        focusGame(systemId, gameId)
    }

    fun openSystem() {
        if (system == null) return
        stayInCross = false
        enter()
    }

    /** Comes from another screen, wherever this one was left. */
    fun showShelf(systemId: String) {
        // A collection can be opened from Home while the shelf leaves collections out.
        if (isGroup(systemId) && !prefs.groups) edit { it.copy(groups = true) }
        level = Level.Systems
        focusSystem(systemId)
        stayInCross = false
        if (entry(systemId) != null) enter()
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
        if (level == Level.Games && openSystemId in prefs.hiddenPlatforms) {
            focusNeighbour(systemIndex)
            return PadResult.WentBack
        }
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
        if (clock() - pressedAt < holdBeforeBadge) {
            return
        }
        badge = when (level) {
            Level.Systems -> if (prefs.sort == SystemSort.Name) mark(systems, systemIndex) { it.system.name } else null
            Level.Games -> system?.system?.id?.let { id ->
                if (prefs.sortOf(id).isByName) mark(games(id), gameIndex(id)) { it.title } else null
            }
            Level.Detail -> null
        }
    }

    private fun <T> mark(items: List<T>, index: Int, name: (T) -> String) =
        placeMark(name(items.first()) to name(items.last()), name(items[index]), index)

    private fun shelf(systemId: String): Shelf = shelves.getOrPut(systemId) {
        // The order only depends on these two, so changing a cover size never sorts 500 games again.
        val order = derivedStateOf { prefs.sortOf(systemId) to prefs.of(systemId).show }
        val games = derivedStateOf {
            val selection = order.value
            val list = ordered(entry(systemId)?.games.orEmpty(), selection.first, selection.second, facts)
            val carriedOrder = carry?.takeIf { it.shelfId == systemId }?.order ?: return@derivedStateOf list
            val places = carriedOrder.withIndex().associate { (place, id) -> id to place }
            list.sortedBy { places[it.id] ?: Int.MAX_VALUE }
        }
        var last = 0
        val focus = derivedStateOf {
            val wanted = focusedGameIds[systemId]
            val at = games.value.indexOfFirst { it.id == wanted }
            // A game that left the shelf passes the outline on to the one that took its place.
            if (at >= 0) last = at
            (if (at >= 0) at else last).coerceIn(0, games.value.lastIndex.coerceAtLeast(0))
        }
        Shelf(games, focus)
    }

    companion object {
        const val LONG_LIST = 40
        private const val ROWS_IN_SIGHT = 3
        private const val IN_A_LINE = 10
        private val holdBeforeBadge = RepeatTimings().fastAfter
    }
}
