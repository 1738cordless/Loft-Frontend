package dev.cordless.loft

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.NamedApp
import dev.cordless.loft.core.launch.readNamedApp
import dev.cordless.loft.core.launch.refIn
import dev.cordless.loft.core.play.forksAmong
import dev.cordless.loft.core.play.gamePlayer
import dev.cordless.loft.core.play.readEmulators
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.core.storage.documentUri
import dev.cordless.loft.data.browse.AddedGames
import dev.cordless.loft.data.browse.FAVOURITES_GROUP
import dev.cordless.loft.data.browse.GameFacts
import dev.cordless.loft.data.browse.GameGroup
import dev.cordless.loft.data.browse.GameVersions
import dev.cordless.loft.data.browse.LibraryBrowser
import dev.cordless.loft.data.browse.LibraryMarks
import dev.cordless.loft.data.browse.RECENT_GROUP
import dev.cordless.loft.data.browse.groupsOf
import dev.cordless.loft.data.browse.versionsOf
import dev.cordless.loft.data.catalog.CatalogParser
import dev.cordless.loft.data.catalog.CatalogResult
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.data.emulators.EmulatorSet
import dev.cordless.loft.data.emulators.extensionOf
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.GameLibrary
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.library.isInstalledApp
import dev.cordless.loft.data.library.isInstalledAppId
import dev.cordless.loft.data.library.withApps
import dev.cordless.loft.data.library.withDisplayNames
import dev.cordless.loft.data.play.DeviceClock
import dev.cordless.loft.data.play.FileDocumentStore
import dev.cordless.loft.data.play.Kept
import dev.cordless.loft.data.play.PlayHistory
import dev.cordless.loft.data.play.PlayTracker
import dev.cordless.loft.data.scrape.ArtworkLibrary
import dev.cordless.loft.ui.screens.androidapps.AppChoices
import dev.cordless.loft.ui.screens.androidapps.appGames
import dev.cordless.loft.ui.screens.setup.LibrarySetup
import dev.cordless.loft.ui.screens.systems.LibraryPrefs
import dev.cordless.loft.ui.screens.systems.prefersSquare
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer

/** Null is loading, not an empty game folder. Nothing in here is sample data. */
internal data class LibrarySnapshot(
    val entries: List<SystemEntry>,
    val moves: Map<String, String>,
    val failed: Boolean,
)

/** What a game that is an Android app opens. */
internal sealed interface AppTarget {
    data class Ready(val ref: AppRef) : AppTarget
    data object NotInstalled : AppTarget

    /** The file is gone, closed to Loft, or says something else than the name of an app. */
    data object Unreadable : AppTarget
}

/** One set of stores and one launch handoff, even with two activities on different displays. */
internal class LibraryHub(private val app: AppContainer) {
    private val context = app.context
    private val catalog = CompletableDeferred<List<SystemDef>>()
    var systems by mutableStateOf(emptyList<SystemDef>())
        private set
    private var places = emptyMap<String, Int>()
    var emulators by mutableStateOf<EmulatorSet?>(null)
        private set
    var emulatorPackages by mutableStateOf(emptySet<String>())
        private set
    val folders = GameLibrary.on(context, app.io) { catalog.await() }
    private val prepared = MutableStateFlow<GameIndex?>(null)
    private val loaded = MutableStateFlow(false)
    private val installed = app.installedApps

    /** What the player said about installed apps. The Android screen and the Android games both go by it. */
    val appChoices = JsonStore(context.filesDir.resolve("android-apps.json"), AppChoices.serializer(), AppChoices(), app.io)

    /** How the player dressed the platforms. Home shows the same colours and marks. */
    val looks = JsonStore(context.filesDir.resolve("systems_look.json"), LibraryPrefs.serializer(), LibraryPrefs(), app.io)

    /** The app behind each game that is one and is installed, by game id. */
    private var appRefs by mutableStateOf(emptyMap<String, AppRef>())

    /** False for the moment it takes to read the list of apps, when an app that is missing may still turn up. */
    var appsReady by mutableStateOf(false)
        private set

    /** [files] are the apps named by files, by game id. Null until they have been read. */
    private class Scanned(val index: GameIndex?, val files: Map<String, NamedApp>?)

    private val scanned = MutableStateFlow<Scanned?>(null)
    val player = gamePlayer(context, app.io, from = { app.host ?: context })
    private val clock = DeviceClock(context)
    private val history = store("history", PlayHistory.serializer(), PlayHistory.SCHEMA_VERSION, PlayHistory())
    val marks = store("marks", LibraryMarks.serializer(), LibraryMarks.SCHEMA_VERSION, LibraryMarks())
    // Keep matching, imports and scan bookkeeping on the original index. Only the browsing view gets aliases.
    val index = combine(prepared, marks.state.map { it.displayNames }.distinctUntilChanged()) { source, names ->
        source?.withDisplayNames(names, catalog.await())
    }.stateIn(app.io, SharingStarted.Eagerly, null)
    val added = store("added", AddedGames.serializer(), AddedGames.SCHEMA_VERSION, AddedGames())
    val plays = PlayTracker(history, clock, app.main)
    val browser = LibraryBrowser(index, plays.history, marks.state, added.state, clock)
    val setup = LibrarySetup(app, folders, catalog)
    val artwork = ArtworkLibrary(app, prepared, marks.state)

    // Favourites and play time must not rebuild the whole shelf of covers on every change.
    val snapshot = combine(index, marks.state.map { it.hidden }.distinctUntilChanged(), loaded) { current, hidden, ready ->
        if (!ready || (current == null && prepared.value != null)) return@combine null
        val all = catalog.await()
        LibrarySnapshot(current?.entriesFor(all, hidden).orEmpty(), current?.moves.orEmpty(), all.isEmpty())
    }.flowOn(Dispatchers.Default).stateIn(app.io, SharingStarted.Eagerly, null)

    /** Favourites, what was played last and the player's own collections, as shelves like any platform. */
    val groups = combine(index, plays.history, marks.state, added.state) { current, history, said, new ->
        groupsOf(current?.games.orEmpty(), GameFacts(history, said, new)).map { group ->
            SystemEntry(shelfFor(group), group.games.map { Game(it.id, it.systemId, it.title) }, isSample = false)
        }
    }.distinctUntilChanged().flowOn(Dispatchers.Default).stateIn(app.io, SharingStarted.Eagerly, emptyList())

    /** Games that share a title, and what tells them apart. */
    val versions = prepared.map { it?.let(::versionsOf) ?: GameVersions() }
        .flowOn(Dispatchers.Default).stateIn(app.io, SharingStarted.Eagerly, GameVersions())

    private fun shelfFor(group: GameGroup): SystemDef {
        val name = group.name ?: context.getString(if (group.id == FAVOURITES_GROUP) R.string.group_favourites else R.string.group_recent)
        return SystemDef(
            group.id, name, if (group.id == RECENT_GROUP) context.getString(R.string.group_recent_short) else name,
            folders = emptyList(), extensions = emptyList(), coverAspect = MIXED_SHAPE,
            mark = when (group.id) {
                FAVOURITES_GROUP -> SystemMark.Star
                RECENT_GROUP -> SystemMark.Clock
                else -> SystemMark.Shelf
            },
        )
    }

    /** Which covers to look for, so that they fit the cards of a platform. */
    fun prefersSquareArt(systemId: String): Boolean = systems.any { it.id == systemId } && prefersSquare(cardShapeOf(systemId))

    /** The shape of a platform's cards, width divided by height: its box, or what the player picked. */
    fun cardShapeOf(systemId: String): Float {
        val box = systems.firstOrNull { it.id == systemId }?.coverAspect ?: 1f
        return looks.state.value.of(systemId).look.shape.aspectFor(box)
    }

    /** Where a system is in the catalog. Its colour goes by that. */
    fun placeOf(systemId: String): Int? = places[systemId]

    /** True for a game that opens as an Android app, so there is no emulator to pick for it. */
    fun isApp(gameId: String): Boolean {
        if (isInstalledAppId(gameId)) return true
        val game = index.value?.game(gameId) ?: return false
        return game.namesApp(systems.firstOrNull { it.id == game.systemId })
    }

    /** The installed app a game opens. Null for every other game, and for an app that is not here. */
    fun appOf(gameId: String): AppRef? = appRefs[gameId]

    /** The editor can outlive a scan. Never save a stale edit against a missing or unrelated file. */
    fun originalGame(gameId: String): LibraryGame? = prepared.value?.game(gameId)

    fun setDisplayName(gameId: String, name: String): Boolean {
        val original = originalGame(gameId) ?: return false
        if (original.isInstalledApp || isApp(gameId)) return false
        marks.update { it.withDisplayName(gameId, name.trim().takeUnless { title -> title == original.title }) }
        return true
    }

    /** Looks again right before a launch, because files and apps change while Loft is open. */
    suspend fun appTarget(game: LibraryGame): AppTarget {
        val apps = installed.listed.filterNotNull().first()
        if (game.isInstalledApp) {
            return apps.firstOrNull { it.key == game.file.documentId }?.let { AppTarget.Ready(it.ref) } ?: AppTarget.NotInstalled
        }
        val address = index.value?.launchReference(game.id)?.let { documentUri(it.treeUri, it.documentId).toString() }
        val named = address?.let { readNamedApp(context.contentResolver, it) } ?: return AppTarget.Unreadable
        return named.refIn(apps)?.let(AppTarget::Ready) ?: AppTarget.NotInstalled
    }

    init {
        app.io.launch {
            // Read the device clock's boot identity off the UI thread before the first handoff.
            clock.now()
            val definitions = try {
                val result = CatalogParser.parse(context.assets.open("catalog/systems.json").use { it.readBytes().decodeToString() })
                (result as? CatalogResult.Valid)?.catalog?.systems.orEmpty()
            } catch (_: java.io.IOException) {
                emptyList()
            }
            if (definitions.isEmpty()) DebugLog.add("Library", "Could not load the platform catalog")
            val set = try {
                readEmulators(context).set
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                DebugLog.add("Library", "Could not load the emulator catalog")
                null
            }
            withContext(Dispatchers.Main.immediate) {
                places = definitions.withIndex().associate { (place, system) -> system.id to place }
                systems = definitions
                emulators = set
                emulatorPackages = set?.packages.orEmpty().toSet()
            }
            catalog.complete(definitions)
            marks.awaitLoaded()
            history.awaitLoaded()
            added.awaitLoaded()
            folders.state.filter { it.isLoaded }.map { it.index }.distinctUntilChanged().collect { current ->
                if (current != null) {
                    val moves = current.moves
                    if (moves.isNotEmpty()) {
                        marks.update { it.withMoves(moves) }
                        withContext(Dispatchers.Main.immediate) { plays.moved(moves) }
                        player.changePicks { it.withMoves(moves) }
                    }
                    val ids = current.games.map { it.id }
                    current.game(ids.firstOrNull().orEmpty()) // warm the lazy ID lookup on IO
                    added.update { it.withMoves(moves).withScan(ids, current.scannedAt) }
                }
                scanned.value = Scanned(current, files = null)
                scanned.value = Scanned(current, namedApps(current, definitions))
            }
        }
        app.io.launch {
            val definitions = catalog.await()
            appChoices.awaitLoaded()
            combine(scanned.filterNotNull(), installed.listed, appChoices.state, ::Triple).collect { (scan, apps, choices) ->
                publish(scan, apps, choices, definitions)
            }
        }
        app.main.launch { plays.lastEnded.filterNotNull().collect { player.returned() } }
    }

    /** Builds of emulators under names of their own join the list of emulators as soon as they are installed. */
    private suspend fun findForks(apps: List<InstalledApp>) {
        val set = emulators ?: return
        val names = apps.associate { it.ref.packageName to it.ref.label } - context.packageName
        val next = set.withForks(context.packageManager.forksAmong(names, set.doors))
        if (next === set) return
        DebugLog.add("Library", "emulators found by what they are: ${next.packages.size - set.packages.size}")
        withContext(Dispatchers.Main.immediate) {
            emulators = next
            emulatorPackages = next.packages.toSet()
        }
    }

    /**
     * Installed games join as soon as they are known. Until then scanned games are shown on their own, but an
     * empty library is not: it would flash up as a mistake.
     */
    private suspend fun publish(scan: Scanned, apps: List<InstalledApp>?, choices: AppChoices, definitions: List<SystemDef>) {
        if (apps == null || scan.files == null) {
            if (!loaded.value && !scan.index?.games.isNullOrEmpty()) {
                prepared.value = scan.index
                loaded.value = true
            }
            return
        }
        findForks(apps)
        val named = scan.files.mapNotNull { (id, app) -> app.refIn(apps)?.let { id to it } }.toMap()
        val games = appGames(definitions, apps, choices, emulatorPackages, context.packageName)
        val next = withApps(scan.index, definitions, games, named.values)
        if (next != null) {
            next.game("") // warm the lazy ID lookup on IO
            added.update { it.withScan(next.games.map(LibraryGame::id), clock.now().wall) }
        }
        withContext(Dispatchers.Main.immediate) { appRefs = named + games.associate { it.id to it.ref } }
        prepared.value = next
        loaded.value = true
        appsReady = true
    }

    /** Reads the small files that name an app, for the systems that have them. */
    private suspend fun namedApps(current: GameIndex?, definitions: List<SystemDef>): Map<String, NamedApp> {
        current ?: return emptyMap()
        return definitions.filter { it.appFiles }.flatMap { system -> current.gamesOf(system.id).filter { it.namesApp(system) } }.mapNotNull { game ->
            current.launchReference(game.id)?.let { readNamedApp(context.contentResolver, documentUri(it.treeUri, it.documentId).toString()) }?.let { game.id to it }
        }.toMap()
    }

    private fun LibraryGame.namesApp(system: SystemDef?) = system?.appFiles == true && extensionOf(file.name) == APP_FILE

    private fun <T> store(name: String, serializer: KSerializer<T>, version: Int, empty: T): Kept<T> =
        Kept(FileDocumentStore(context.noBackupFilesDir.resolve("library-$name.json"), serializer, version), empty, app.io) {
            DebugLog.add("Library", "$name store: $it")
        }

    private companion object {
        const val APP_FILE = "app"

        /** Between the tall and the square boxes that stand side by side on a shelf with games from everywhere. */
        const val MIXED_SHAPE = 0.8f
    }
}
