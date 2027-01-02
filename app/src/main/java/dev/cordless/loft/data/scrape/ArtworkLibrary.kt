package dev.cordless.loft.data.scrape

import android.net.Uri
import dev.cordless.loft.AppContainer
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.storage.SafFolderTree
import dev.cordless.loft.data.browse.LibraryMarks
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.ui.screens.setup.mediaHomes
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal data class ArtVolume(
    val id: String,
    val cache: MediaCache,
    val runner: ScrapeRuns,
    val settings: MutableStateFlow<ScrapeSettings>,
)

/** The gallery opens the first result, even when the game matcher considers every title unmatched. */
internal fun artworkMatches(query: GameQuery, candidates: List<Candidate>, platform: SystemDef? = null): List<Candidate> {
    val eligible = if (platform == null) candidates else {
        val names = platform.artworkNames()
        candidates.filter { it.titles.firstOrNull()?.platformKey() in names }
    }
    return judge(query, eligible).ranked.map { it.candidate }.distinctBy { it.source to it.id }
}

internal fun combinedMatches(
    query: GameQuery, replies: List<Answer<List<Candidate>>>, platform: SystemDef?,
): Answer<List<Candidate>> {
    if (replies.isEmpty()) return Answer.Failed(ScrapeProblem.NeedsAccount)
    val found = replies.filterIsInstance<Answer.Found<List<Candidate>>>().flatMap { it.value }
    val matches = artworkMatches(query, found, platform)
    if (matches.isEmpty()) replies.filterIsInstance<Answer.Failed>().firstOrNull()?.let { return it }
    return Answer.Found(matches)
}

/** The cache lives on the selected volume. Account, matches, queue and ROM index stay private. */
internal class ArtworkLibrary(
    private val app: AppContainer,
    private val index: StateFlow<GameIndex?>,
    private val marks: StateFlow<LibraryMarks>,
) {
    private val context = app.context
    private val account = app.artAccount
    private val rules = HostRules("steamgriddb.com")
    private val http = ScrapeHttp(
        rules, Dispatchers.IO, Pace(500),
        isOn = { account.canScrape },
        isUnmetered = { activeConnection(context) == Connection.Free },
    )
    private val grid = SteamGridDb(http, rules, account.artAccess)
    private val iiAccount = app.iiDbAccount
    private val iiRules = HostRules("iisu.network")
    private val iiHttp = ScrapeHttp(
        iiRules, Dispatchers.IO, Pace(1000),
        isOn = { iiAccount.canScrape },
        isUnmetered = { activeConnection(context) == Connection.Free },
    )
    private val iiDb = IiDb(iiHttp, iiRules, iiAccount.artAccess) { id -> app.library.systems.firstOrNull { it.id == id } }
    private val providers = listOf<ArtProvider>(iiDb, grid)

    private fun provider(source: ArtSource): ArtProvider? = when (source) {
        ArtSource.IiDb -> iiDb.takeIf { iiAccount.canScrape }
        ArtSource.SteamGridDb -> grid.takeIf { account.canScrape }
        else -> null
    }
    private val root = context.noBackupFilesDir.resolve("art")
    val memory = ScrapeMemory(root.resolve("matches.json"), Dispatchers.IO)
    private val active = MutableStateFlow<ArtVolume?>(null)
    val volume = active.asStateFlow()
    private val offline = MutableStateFlow(false)
    val unavailable = offline.asStateFlow()
    private val lock = Mutex()
    private val converter = AndroidPictureConverter()
    private val loaded = app.io.async { memory.load() }
    private var requests = SupervisorJob()
    private val previews = context.cacheDir.resolve("art-previews")

    init {
        account.beforeKeyChange = {
            withContext(Dispatchers.IO) {
                lock.withLock {
                    requests.cancelAndJoin()
                    requests = SupervisorJob()
                    active.value?.let {
                        it.settings.value = ScrapeSettings(isOn = false)
                        it.runner.cancel()
                    }
                }
            }
        }
        iiAccount.beforeKeyChange = account.beforeKeyChange
        app.io.launch {
            loaded.await()
            previews.listFiles()?.filter { it.isFile && it.extension == "webp" }?.forEach { it.delete() }
            app.settings.awaitLoaded()
            app.settings.state.map { it.mediaVolume }.distinctUntilChanged().collect { mount(it) }
        }
        app.io.launch {
            loaded.await()
            index.filterNotNull().collect { current ->
                if (current.moves.isNotEmpty()) lock.withLock {
                    active.value?.let { volume ->
                        val running = volume.runner.progress.value.state in runningStates
                        if (running) volume.runner.pause()
                        volume.cache.moved(current.moves)
                        memory.moved(current.moves)
                        if (running && app.canScrape) volume.runner.resume()
                    } ?: memory.moved(current.moves)
                }
            }
        }
    }

    fun refreshStorage() {
        app.io.launch {
            app.settings.awaitLoaded()
            loaded.await()
            mount(app.settings.state.value.mediaVolume)
        }
    }

    private suspend fun mount(id: String) = lock.withLock {
        if (app.settings.state.value.mediaVolume != id) return@withLock
        val folder = mediaHomes(context).entries.firstOrNull { it.key.id == id }?.value
        val old = active.value
        if (old?.id == id && folder?.isDirectory == true) return@withLock
        active.value = null
        requests.cancelAndJoin()
        requests = SupervisorJob()
        old?.runner?.pause()
        old?.cache?.flush()
        offline.value = false
        if (folder == null || (!folder.isDirectory && !folder.mkdirs()) || !folder.canWrite()) {
            offline.value = true
            return@withLock
        }
        try {
            val cache = MediaCache(folder, converter, Dispatchers.IO, mostBytes = {
                app.settings.state.value.mediaLimitMb.coerceIn(256, 32768) * 1024L * 1024
            })
            cache.load()
            index.value?.moves?.takeIf { it.isNotEmpty() }?.let { cache.moved(it) }
            val policy = MutableStateFlow(ScrapeSettings(isOn = false))
            val finder = GameArtFinder(providers, cache, memory, { policy.value }, isSquare = app.library::prefersSquareArt,
                detailsEnabled = { iiAccount.canScrape })
            val runner = ScrapeRunner(
                app.io, root.resolve("queue-$id"), Dispatchers.IO, finder, cache, memory,
                library = {
                    val hidden = marks.value.hidden
                    index.value?.let { current ->
                        if (hidden.isEmpty()) current else current.copy(games = current.games.filterNot { it.id in hidden })
                    }
                },
                connection = connectionOf(context), settings = policy,
            )
            // Never start traffic because the launcher started. A previous queue needs Resume.
            runner.restore()
            active.value = ArtVolume(id, cache, runner, policy)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            offline.value = true
            DebugLog.add("Artwork", "Artwork storage is unavailable")
        }
    }

    suspend fun start(scope: RunScope, selection: Set<MediaKind>, onlyMissing: Boolean): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val store = active.value ?: return@withLock false
            val kinds = requestedArt(selection)
            if (!app.canScrape || kinds.isEmpty() || index.value == null || store.runner.progress.value.state in runningStates) {
                return@withLock false
            }
            store.settings.value = ScrapeSettings(isOn = true, kinds = kinds)
            store.runner.start(scope, onlyMissing)
            true
        }
    }

    suspend fun resume() = withContext(Dispatchers.IO) {
        lock.withLock {
            val store = active.value ?: return@withLock
            if (!app.canScrape || index.value == null) return@withLock
            store.settings.value = store.settings.value.copy(isOn = true)
            store.runner.resume()
        }
    }

    suspend fun pause() = withContext(Dispatchers.IO) { lock.withLock { active.value?.runner?.pause() } }
    suspend fun cancel() = withContext(Dispatchers.IO) { lock.withLock { active.value?.runner?.cancel() } }

    /** Pictures that are still coming in are stopped first, or they would fill the room again. */
    suspend fun clear(systemId: String?, withPlayers: Boolean) = withContext(Dispatchers.IO) {
        lock.withLock {
            val store = active.value ?: return@withLock
            if (store.runner.progress.value.state in runningStates) store.runner.pause()
            store.cache.clear(systemId, withPlayers)
        }
    }

    /** After the player made less room for pictures. */
    suspend fun trim() = withContext(Dispatchers.IO) { lock.withLock { active.value?.cache?.trim() } }

    /** Manual requests have two owners: leaving a page or changing the key cancels the transfer. */
    private suspend fun <T> request(block: suspend (ArtVolume) -> Answer<T>): Answer<T> {
        val work = lock.withLock {
            if (!app.canScrape) return Answer.Failed(ScrapeProblem.NeedsAccount)
            val store = active.value ?: return Answer.Failed(ScrapeProblem.NoSpace)
            CoroutineScope(requests + Dispatchers.IO).async {
                if (activeConnection(context) != Connection.Free) return@async Answer.Failed(ScrapeProblem.Offline)
                try {
                    block(store)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    Answer.Failed(ScrapeProblem.BadAnswer)
                }
            }
        }
        return try {
            work.await()
        } catch (e: CancellationException) {
            if (!currentCoroutineContext().isActive) throw e
            Answer.Failed(ScrapeProblem.Off)
        } finally {
            work.cancel()
        }
    }

    suspend fun search(target: ArtworkTarget, title: String, automatic: Boolean = title == target.title): Answer<List<Candidate>> = request {
        val name = cleanName(title.trim().take(150))
        if (name.title.isBlank()) return@request Answer.Found(emptyList())
        // Editing a console query changes the provider search, never the accepted console IDs.
        // A user collection has no console identity; it can still use a manually chosen title.
        val collection = dev.cordless.loft.data.browse.isGroup(target.systemId)
        if (target.platform && collection && automatic) return@request Answer.Found(emptyList())
        val platform = if (target.platform && !collection) {
            app.library.systems.firstOrNull { it.id == target.systemId } ?: return@request Answer.Found(emptyList())
        } else null
        val query = GameQuery(name, target.systemId)
        coroutineScope {
            val pending = providers.filter { provider(it.source) != null }.map { service ->
                async { if (service === iiDb && platform != null) iiDb.searchPlatforms(query) else service.search(query) }
            }
            combinedMatches(query, pending.map { it.await() }, platform)
        }
    }

    suspend fun options(target: ArtworkTarget, candidate: Candidate, kinds: Set<MediaKind>): Answer<List<MediaOption>> = request {
        val wanted = requestedArt(kinds)
        val service = provider(candidate.source) ?: return@request Answer.Failed(ScrapeProblem.NeedsAccount)
        val isSquare = target.platform || app.library.prefersSquareArt(target.systemId)
        if (target.platform) return@request service.media(candidate.id, wanted, isSquare)
        service.media(candidate.id, wanted, isSquare).then { first ->
            // The other shape only where there is none that fits the platform's cards.
            if (MediaKind.Cover !in wanted || first.any { it.kind == MediaKind.Cover }) Answer.Found(first)
            else service.media(candidate.id, setOf(MediaKind.Cover), !isSquare).then { Answer.Found(first + it) }
        }
    }

    /** Make the grid copy locally if the focused original is already here. */
    suspend fun preview(option: MediaOption, original: ByteArray? = null): Answer<File> = request {
        val service = provider(option.source) ?: return@request Answer.Failed(ScrapeProblem.NeedsAccount)
        val pictureBytes = if (original != null) Answer.Found(original) else if (service === iiDb) iiDb.preview(option) else grid.preview(option)
        pictureBytes.then { content ->
            val shape = shapeOf(content)?.takeIf { it.isPicture } ?: return@then Answer.Failed(ScrapeProblem.BadAnswer)
            val picture = converter.convert(content, shape, PREVIEW_SIDE) ?: return@then Answer.Failed(ScrapeProblem.BadAnswer)
            currentCoroutineContext().ensureActive()
            previews.mkdirs()
            val file = previews.resolve("${UUID.randomUUID()}.webp")
            file.writeBytes(picture.webp)
            Answer.Found(file)
        }
    }

    /** One focused original shared by both panels and the save operation. */
    suspend fun original(option: MediaOption): Answer<ByteArray> = request {
        val service = provider(option.source) ?: return@request Answer.Failed(ScrapeProblem.NeedsAccount)
        service.download(option).then { bytes ->
            if (shapeOf(bytes)?.isPicture == true) Answer.Found(bytes) else Answer.Failed(ScrapeProblem.BadAnswer)
        }
    }

    suspend fun select(target: ArtworkTarget, candidate: Candidate, option: MediaOption, original: ByteArray? = null): Answer<CachedMedia> = request { store ->
        if (candidate.source != option.source) return@request Answer.Failed(ScrapeProblem.BadAnswer)
        val service = provider(option.source) ?: return@request Answer.Failed(ScrapeProblem.NeedsAccount)
        val picture = if (original == null) service.download(option) else Answer.Found(original)
        picture.then { content ->
            currentCoroutineContext().ensureActive()
            save(store, target, option.kind, content).also { result ->
                if (result is Answer.Found) {
                    memory.rememberPlayers(target.id, SavedMatch(
                        candidate.source, candidate.id, candidate.titles.firstOrNull(), Certainty.Player, System.currentTimeMillis(),
                    ))
                    memory.addFacts(target.id, candidate.facts, first = true)
                    memory.flush()
                }
            }
        }
    }

    private val sharpened = MutableStateFlow<Pair<Int, Int>?>(null)

    /** How many backgrounds have been looked at and how many there are, while [sharpen] is at work. */
    val sharpening = sharpened.asStateFlow()

    /** Backgrounds an earlier Loft made smaller, and that SteamGridDB can give again. */
    fun toSharpen(): List<CachedMedia> = active.value?.cache?.state?.value?.values.orEmpty().filter {
        account.canScrape && it.needsHeroCheck && memory.state.value.match(it.gameId, grid.source)?.candidateId != null
    }

    /** Fetches the very same backgrounds once more, as large as they come. One that can't be told for sure stays as it is. */
    fun sharpen() {
        val all = toSharpen()
        if (all.isEmpty() || sharpened.value != null) return
        sharpened.value = 0 to all.size
        app.io.launch {
            try {
                all.forEachIndexed { done, media ->
                    request { store -> fetchAgain(store, media) }
                    sharpened.value = done + 1 to all.size
                }
            } finally {
                sharpened.value = null
                active.value?.cache?.flush()
            }
        }
    }

    private suspend fun fetchAgain(store: ArtVolume, media: CachedMedia): Answer<Unit> {
        val id = memory.state.value.match(media.gameId, grid.source)?.candidateId ?: return Answer.Failed(ScrapeProblem.NotFound)
        val mine = converter.sketch(store.cache.fileOf(media).readBytes()) ?: return Answer.Failed(ScrapeProblem.BadAnswer)
        return grid.media(id, setOf(MediaKind.Hero)).then { options ->
            var sawAll = true
            for (option in options) {
                currentCoroutineContext().ensureActive()
                // A similar but smaller upload is not an upgrade to the player's background.
                val detail = cropLines(option.width, option.height)
                val saved = cropLines(media.width, media.height)
                if (detail > 0 && (detail < saved || media.isFine && detail == saved)) continue
                val seen = grid.preview(option) as? Answer.Found
                if (seen == null) {
                    sawAll = false
                    continue
                }
                val sketch = converter.sketch(seen.value)
                if (sketch == null) {
                    sawAll = false
                    continue
                }
                if (apart(mine, sketch) > SAME_PICTURE) continue
                // Without a separate thumbnail we already have the original.
                val original = if (option.thumbnail == null) seen else grid.download(option)
                return@then original.then { content ->
                    val shape = shapeOf(content)
                    val full = converter.sketch(content)
                    if (shape == null || cropLines(shape.width, shape.height) < saved ||
                        full == null || apart(mine, full) > SAME_PICTURE
                    ) {
                        Answer.Failed(ScrapeProblem.BadAnswer)
                    } else {
                        val put = store.cache.put(media.gameId, media.systemId, MediaKind.Hero, content, media.source, repairing = media)
                        if (put is PutResult.Stored) Answer.Found(Unit) else Answer.Failed(ScrapeProblem.BadAnswer)
                    }
                }
            }
            if (sawAll) store.cache.settle(media)
            Answer.Failed(ScrapeProblem.NotFound)
        }
    }

    /** Read a single selected picture once. We never need write or persisted access to the original. */
    suspend fun local(target: ArtworkTarget, kind: MediaKind, uri: Uri): Answer<CachedMedia> = withContext(Dispatchers.IO) {
        val store = active.value ?: return@withContext Answer.Failed(ScrapeProblem.NoSpace)
        if (uri.scheme != "content" || kind !in availableArt) return@withContext Answer.Failed(ScrapeProblem.BadAnswer)
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    if (output.size() + n > kind.mostBytes) return@withContext Answer.Failed(ScrapeProblem.TooLarge)
                    output.write(buffer, 0, n)
                }
                output.toByteArray()
            } ?: return@withContext Answer.Failed(ScrapeProblem.NotFound)
            lock.withLock {
                if (active.value !== store) Answer.Failed(ScrapeProblem.NoSpace) else save(store, target, kind, bytes)
            }
        } catch (_: IOException) {
            Answer.Failed(ScrapeProblem.NotFound)
        } catch (_: SecurityException) {
            Answer.Failed(ScrapeProblem.NotFound)
        }
    }

    private suspend fun save(store: ArtVolume, target: ArtworkTarget, kind: MediaKind, content: ByteArray): Answer<CachedMedia> =
        when (val result = store.cache.put(target.id, target.systemId, kind, content, ArtSource.Player)) {
            is PutResult.Stored -> Answer.Found(result.media)
            PutResult.NoSpace -> Answer.Failed(ScrapeProblem.NoSpace)
            else -> Answer.Failed(ScrapeProblem.BadAnswer)
        }

    suspend fun import(uri: Uri, progress: (Int, Int) -> Unit): ImportResult = withContext(Dispatchers.IO) {
        val current = index.value ?: return@withContext ImportResult(0, 0, 0, ScrapeProblem.NotFound)
        val store = active.value ?: return@withContext ImportResult(0, 0, 0, ScrapeProblem.NoSpace)
        val tree = SafFolderTree(context.contentResolver, uri)
        val found = ArtFinder(tree, app.library.systems).find(current)
        if (active.value !== store) return@withContext ImportResult(0, 0, 0, ScrapeProblem.NoSpace)
        ArtImporter(tree, store.cache, memory).import(found, onProgress = progress)
    }

    companion object {
        val runningStates = setOf(RunState.Running, RunState.WaitingForNetwork, RunState.WaitingForWifi)
        private const val PREVIEW_SIDE = 480

        /** Two copies of one picture in other sizes stay well below this, and two pictures of one game well above. */
        private const val SAME_PICTURE = 9f
    }
}
