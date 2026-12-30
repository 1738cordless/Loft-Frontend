package dev.cordless.loft

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.play.gamePlayer
import dev.cordless.loft.core.play.readEmulators
import dev.cordless.loft.data.browse.AddedGames
import dev.cordless.loft.data.browse.LibraryBrowser
import dev.cordless.loft.data.browse.LibraryMarks
import dev.cordless.loft.data.catalog.CatalogParser
import dev.cordless.loft.data.catalog.CatalogResult
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.SystemEntry
import dev.cordless.loft.data.emulators.EmulatorSet
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.GameLibrary
import dev.cordless.loft.data.play.DeviceClock
import dev.cordless.loft.data.play.FileDocumentStore
import dev.cordless.loft.data.play.Kept
import dev.cordless.loft.data.play.PlayHistory
import dev.cordless.loft.data.play.PlayTracker
import dev.cordless.loft.data.scrape.ArtworkLibrary
import dev.cordless.loft.ui.screens.setup.LibrarySetup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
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

/** One set of stores and one launch handoff, even with two activities on different displays. */
internal class LibraryHub(private val app: AppContainer) {
    private val context = app.context
    private val catalog = CompletableDeferred<List<SystemDef>>()
    var systems by mutableStateOf(emptyList<SystemDef>())
        private set
    var emulators by mutableStateOf<EmulatorSet?>(null)
        private set
    var emulatorPackages by mutableStateOf(emptySet<String>())
        private set
    val folders = GameLibrary.on(context, app.io) { catalog.await() }
    private val prepared = MutableStateFlow<GameIndex?>(null)
    val index = prepared.asStateFlow()
    private val loaded = MutableStateFlow(false)
    val player = gamePlayer(context, app.io, from = { app.host ?: context })
    private val clock = DeviceClock(context)
    private val history = store("history", PlayHistory.serializer(), PlayHistory.SCHEMA_VERSION, PlayHistory())
    val marks = store("marks", LibraryMarks.serializer(), LibraryMarks.SCHEMA_VERSION, LibraryMarks())
    val added = store("added", AddedGames.serializer(), AddedGames.SCHEMA_VERSION, AddedGames())
    val plays = PlayTracker(history, clock, app.main)
    val browser = LibraryBrowser(index, plays.history, marks.state, added.state, clock)
    val setup = LibrarySetup(app, folders, catalog)
    val artwork = ArtworkLibrary(app, index, marks.state)

    // Favourites and play time must not rebuild the whole shelf of covers on every change.
    val snapshot = combine(index, marks.state.map { it.hidden }.distinctUntilChanged(), loaded) { current, hidden, ready ->
        if (!ready) return@combine null
        val all = catalog.await()
        LibrarySnapshot(current?.entriesFor(all, hidden).orEmpty(), current?.moves.orEmpty(), all.isEmpty())
    }.flowOn(Dispatchers.Default).stateIn(app.io, SharingStarted.Eagerly, null)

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
                prepared.value = current
                loaded.value = true
            }
        }
        app.main.launch { plays.lastEnded.filterNotNull().collect { player.returned() } }
    }

    private fun <T> store(name: String, serializer: KSerializer<T>, version: Int, empty: T): Kept<T> =
        Kept(FileDocumentStore(context.noBackupFilesDir.resolve("library-$name.json"), serializer, version), empty, app.io) {
            DebugLog.add("Library", "$name store: $it")
        }
}
