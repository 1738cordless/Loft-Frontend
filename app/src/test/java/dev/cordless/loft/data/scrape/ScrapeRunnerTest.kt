package dev.cordless.loft.data.scrape

import dev.cordless.loft.data.library.LibraryGame
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScrapeRunnerTest {
    /** Knows every game by its exact title, except the ones in [answers]. */
    private class FakeProvider(override val source: ArtSource = ArtSource.ScreenScraper) : ArtProvider {
        override val kinds = setOf(MediaKind.Cover, MediaKind.Hero)
        val answers = mutableMapOf<String, Answer<List<Candidate>>>()
        val searches = mutableListOf<GameQuery>()
        var downloads = 0
        var hasSquares = true
        var mediaAsked = mutableListOf<String>()
        var blocker: ScrapeProblem? = null
        var gate: CompletableDeferred<Unit>? = null
        val waiting = CompletableDeferred<Unit>()
        var downloadAnswer: () -> Answer<ByteArray> = { Answer.Found(pngOf()) }

        override suspend fun blocker() = blocker
        override suspend fun search(query: GameQuery): Answer<List<Candidate>> {
            searches += query
            gate?.let { waiting.complete(Unit); it.await() }
            return answers[query.name.title] ?: Answer.Found(listOf(Candidate(source, "id ${query.name.title}", listOf(query.name.title), true, facts = GameFacts(query.name.title))))
        }
        override suspend fun media(candidateId: String, kinds: Set<MediaKind>, square: Boolean): Answer<List<MediaOption>> {
            mediaAsked += candidateId
            if (square && !hasSquares) return Answer.Found(emptyList())
            return Answer.Found(kinds.map { MediaOption(source, it, "https://x.invalid/$candidateId") })
        }
        override suspend fun download(option: MediaOption): Answer<ByteArray> = downloadAnswer().also { downloads++ }
    }

    @get:Rule val folder = TemporaryFolder()
    private val provider = FakeProvider()
    private val connection = MutableStateFlow(Connection.Free)
    private val settings = MutableStateFlow(ScrapeSettings(isOn = true, kinds = setOf(MediaKind.Cover)))
    private val games = (1..30).map { gameOf("g$it", "Game Number $it") }.toTypedArray<LibraryGame>()
    private var limit = Long.MAX_VALUE
    private var hasher: FileHasher? = null
    private var hasLibrary = true
    private var wantsSquares = false

    /** Everything one process would hold. */
    private inner class Process(vararg providers: ArtProvider = arrayOf(provider)) {
        val job = Job()
        val cache = MediaCache(folder.root.resolve("media"), KeepingConverter, Dispatchers.IO, { limit })
        val memory = ScrapeMemory(folder.root.resolve("notes.json"), Dispatchers.IO)
        val finder = GameArtFinder(providers.toList(), cache, memory, { settings.value }, hasher, isSquare = { wantsSquares })
        val runner = ScrapeRunner(
            CoroutineScope(job + Dispatchers.IO), folder.root, Dispatchers.IO, finder, cache, memory,
            { if (hasLibrary) libraryOf(*games) else null }, connection, settings,
        )

        suspend fun until(state: RunState) = withTimeout(10_000) { runner.progress.first { it.state == state } }
        suspend fun open() = apply { cache.load(); memory.load(); runner.restore() }
    }

    private lateinit var process: Process

    @Before fun start() { process = Process() }
    @After fun stop() = runBlocking { process.job.cancelAndJoin() }

    @Test fun `iiDB fills missing facts once without requesting replacement images`() = runBlocking {
        val ii = FakeProvider(ArtSource.IiDb)
        val batch = Process(ii, provider).open()
        try {
            val title = cleanName(game.title).title
            val details = GameFacts(title, year = 1998, developer = "Studio", publisher = "Press")
            ii.answers[title] = Answer.Found(listOf(Candidate(ii.source, "42", listOf(title), true, facts = details)))
            batch.memory.addFacts(game.id, GameFacts(developer = "Local"))
            batch.cache.put(game.id, game.systemId, MediaKind.Cover, pngOf(), ArtSource.Player)
            batch.runner.start(RunScope.Game(game.id))
            assertEquals(1, batch.until(RunState.Finished).total)
            assertEquals(1, batch.runner.progress.value.detailsUpdated)
            assertEquals(0, batch.runner.progress.value.stored)
            assertEquals(details.copy(developer = "Local"), batch.memory.state.value.facts[game.id])
            assertEquals(ArtSource.Player, batch.cache.find(game.id, MediaKind.Cover)?.source)
            assertTrue(ii.mediaAsked.isEmpty() && provider.searches.isEmpty())
            assertFalse(batch.finder.needsDetails(game))
        } finally { batch.job.cancelAndJoin() }
    }

    @Test fun `batch upgrades smaller automatic heroes but never a manual pick`() = runBlocking {
        val grid = FakeProvider(ArtSource.SteamGridDb)
        val game = games.first()
        val hero = MediaKind.Hero
        val batch = Process(grid).open()
        try {
            val option = MediaOption(grid.source, hero, "https://x.invalid/full", width = 3840, height = 1240)
            val title = cleanName(game.title).title
            grid.answers[title] = Answer.Found(listOf(Candidate(grid.source, "12", listOf(title), true, media = listOf(option))))
            grid.downloadAnswer = { Answer.Found(pngOf(1920, 620)) }
            batch.cache.put(game.id, game.systemId, hero, pngOf(1920, 1050), grid.source)
            batch.finder.find(game, setOf(hero))
            assertEquals(1050, batch.cache.find(game.id, hero)?.height)
            grid.downloadAnswer = { Answer.Found(pngOf(3840, 1240)) }
            batch.cache.put(game.id, game.systemId, hero, pngOf(1600, 650), grid.source)
            batch.finder.find(game, setOf(hero))
            assertEquals(1240, batch.cache.find(game.id, hero)?.height)
            batch.cache.put(game.id, game.systemId, hero, pngOf(1600, 650), ArtSource.Player)
            batch.finder.find(game, setOf(hero), onlyMissing = false)
            assertEquals(1600, batch.cache.find(game.id, hero)?.width)
            assertEquals(2, grid.downloads)
        } finally {
            batch.job.cancelAndJoin()
        }
    }

    @Test fun `a run finds everything and says how far it is`() = runBlocking {
        process.runner.start(RunScope.Everything)
        val end = process.until(RunState.Finished)
        assertEquals(RunProgress(RunState.Finished, done = 30, total = 30, stored = 30, detailsUpdated = 30), end)
        assertEquals(30, process.cache.state.value.size)
        assertEquals("Game Number 3", process.memory.state.value.facts["g3"]?.title)
    }

    @Test fun `only what is missing is looked for`() = runBlocking {
        process.cache.put("g1", "snes", MediaKind.Cover, pngOf(), ArtSource.Folder)
        process.runner.start(RunScope.Everything)
        assertEquals(29, process.until(RunState.Finished).total)
        process.runner.start(RunScope.Everything)
        assertEquals(0, process.until(RunState.Finished).total)
        assertEquals(29, provider.searches.size)
    }

    @Test fun `on a platform with square cards an old poster makes way for a square cover`() = runBlocking {
        wantsSquares = true
        for ((id, source) in listOf("g1" to ArtSource.SteamGridDb, "g2" to ArtSource.Player, "g3" to ArtSource.Folder)) process.cache.put(id, "snes", MediaKind.Cover, pngOf(), source)
        process.cache.put("g4", "snes", MediaKind.Cover, pngOf(512, 512), ArtSource.SteamGridDb)
        provider.downloadAnswer = { Answer.Found(pngOf(512, 512, mark = 7)) }
        process.runner.start(RunScope.Everything)
        // The player's own, the one from their folder and the one that is square already stay.
        assertEquals(27, process.until(RunState.Finished).total)
        assertEquals(512, process.cache.find("g1", MediaKind.Cover)!!.width)
        assertEquals(600, process.cache.find("g2", MediaKind.Cover)!!.width)
        assertEquals(600, process.cache.find("g3", MediaKind.Cover)!!.width)
        process.runner.start(RunScope.Everything)
        assertEquals(0, process.until(RunState.Finished).total)
    }

    @Test fun `where there is no square cover the poster stays and is not asked about again`() = runBlocking {
        wantsSquares = true
        provider.hasSquares = false
        process.cache.put("g1", "snes", MediaKind.Cover, pngOf(mark = 5), ArtSource.SteamGridDb)
        process.runner.start(RunScope.Everything)
        assertEquals(30, process.until(RunState.Finished).total)
        assertEquals("the poster that was there is not fetched twice", 29, provider.downloads)
        process.runner.start(RunScope.Everything)
        assertEquals(0, process.until(RunState.Finished).total)
    }

    @Test fun `a square download timeout leaves the poster eligible for an immediate retry`() = runBlocking {
        wantsSquares = true
        val covers = setOf(MediaKind.Cover)
        process.cache.put(game.id, game.systemId, MediaKind.Cover, pngOf(400, 800), ArtSource.SteamGridDb)
        provider.downloadAnswer = { Answer.Failed(ScrapeProblem.TimedOut) }
        process.finder.find(game, covers)
        assertEquals(1, provider.downloads)
        assertEquals(covers, process.finder.missing(game, covers))
        provider.downloadAnswer = { Answer.Found(pngOf(512, 512)) }
        process.finder.find(game, covers)
        assertEquals(2, provider.downloads)
        assertEquals(512, process.cache.find(game.id, MediaKind.Cover)?.width)
    }

    @Test fun `another source returning no squares cannot hide a lookup failure`() = runBlocking {
        wantsSquares = true
        val ii = FakeProvider(ArtSource.IiDb).apply { hasSquares = false }
        provider.answers[cleanName(game.title).title] = Answer.Failed(ScrapeProblem.ServerTrouble)
        val batch = Process(ii, provider).open()
        try {
            batch.finder.find(game, setOf(MediaKind.Cover))
            assertEquals(1, ii.downloads)
            assertFalse(game.id in batch.memory.state.value.noSquare)
        } finally { batch.job.cancelAndJoin() }
    }

    @Test fun `a square from the second source beats a poster from the first`() = runBlocking {
        wantsSquares = true
        val ii = FakeProvider(ArtSource.IiDb).apply { hasSquares = false }
        val grid = FakeProvider(ArtSource.SteamGridDb).apply { downloadAnswer = { Answer.Found(pngOf(512, 512)) } }
        val batch = Process(ii, grid).open()
        try {
            batch.finder.find(game, setOf(MediaKind.Cover))
            assertEquals(0, ii.downloads)
            assertEquals(grid.source, batch.cache.find(game.id, MediaKind.Cover)?.source)
            assertFalse(game.id in batch.memory.state.value.noSquare)
        } finally { batch.job.cancelAndJoin() }
    }

    @Test fun `a missed iiDB details match expires or can be retried but a rejection stays`() = runBlocking {
        val ii = FakeProvider(ArtSource.IiDb)
        val batch = Process(ii).open()
        try {
            batch.cache.put(game.id, game.systemId, MediaKind.Cover, pngOf(), ArtSource.Player)
            val missed = SavedMatch(ii.source, null, null, Certainty.Unmatched, 0L)
            batch.memory.remember(game.id, missed)
            assertTrue(batch.finder.needsDetails(game))
            batch.memory.remember(game.id, missed.copy(at = System.currentTimeMillis()))
            assertFalse(batch.finder.needsDetails(game))
            batch.runner.start(RunScope.Game(game.id))
            assertEquals(1, batch.until(RunState.Finished).detailsUpdated)
            assertEquals(1, ii.searches.size)
            assertTrue(ii.mediaAsked.isEmpty())
            batch.finder.chooseNone(game, ii.source)
            batch.finder.find(game, setOf(MediaKind.Cover), isAsked = true)
            assertEquals(1, ii.searches.size)
        } finally { batch.job.cancelAndJoin() }
    }

    @Test fun `one system or one game`() = runBlocking {
        process.runner.start(RunScope.System("psx"))
        assertEquals(0, process.until(RunState.Finished).total)
        process.runner.start(RunScope.Game("g4"))
        assertEquals(1, process.until(RunState.Finished).total)
        assertEquals(listOf("Game Number 4"), provider.searches.map { it.name.title })
    }

    @Test fun `everything again leaves the player's pictures`() = runBlocking {
        process.cache.put("g1", "snes", MediaKind.Cover, pngOf(mark = 5), ArtSource.Player)
        process.cache.put("g2", "snes", MediaKind.Cover, pngOf(mark = 5), ArtSource.Folder)
        process.runner.start(RunScope.Everything, onlyMissing = false)
        process.until(RunState.Finished)
        assertTrue(process.cache.find("g1", MediaKind.Cover)!!.isPlayers)
        assertEquals(ArtSource.ScreenScraper, process.cache.find("g2", MediaKind.Cover)!!.source)
        assertEquals(29, provider.downloads)
    }

    @Test fun `off or without an account it stops before asking`() = runBlocking {
        settings.value = settings.value.copy(isOn = false)
        process.runner.start(RunScope.Everything)
        assertEquals(ScrapeProblem.Off, process.until(RunState.Stopped).problem)
        settings.value = settings.value.copy(isOn = true)
        provider.blocker = ScrapeProblem.NeedsAccount
        process.runner.resume()
        withTimeout(5_000) { process.runner.progress.first { it.problem == ScrapeProblem.NeedsAccount } }
        assertEquals(0, provider.searches.size)
    }

    @Test fun `a used up allowance stops the run, and it goes on at the same game`() = runBlocking {
        provider.answers["Game Number 5"] = Answer.Failed(ScrapeProblem.QuotaReached)
        process.runner.start(RunScope.Everything)
        val stopped = process.until(RunState.Stopped)
        assertEquals(listOf(4, ScrapeProblem.QuotaReached, ArtSource.ScreenScraper), listOf(stopped.done, stopped.problem, stopped.source))
        provider.answers.clear()
        process.runner.resume()
        assertEquals(30, process.until(RunState.Finished).stored)
        assertEquals(31, provider.searches.size)
    }

    @Test fun `one bad answer is skipped, many in a row stop it`() = runBlocking {
        provider.answers["Game Number 2"] = Answer.Failed(ScrapeProblem.BadAnswer)
        (10..14).forEach { provider.answers["Game Number $it"] = Answer.Failed(ScrapeProblem.ServerTrouble) }
        process.runner.start(RunScope.Everything)
        val stopped = process.until(RunState.Stopped)
        assertEquals(ScrapeProblem.ServerTrouble, stopped.problem)
        assertEquals(6, stopped.failed)
    }

    @Test fun `pause, resume and cancel`() = runBlocking {
        provider.gate = CompletableDeferred()
        process.runner.start(RunScope.Everything)
        provider.waiting.await()
        process.runner.pause()
        assertEquals(RunState.Paused, process.runner.progress.value.state)
        assertEquals(0, process.runner.progress.value.done)
        provider.gate = null
        process.runner.resume()
        process.until(RunState.Finished)
        process.runner.cancel()
        assertEquals(RunProgress(), process.runner.progress.value)
        assertFalse(folder.root.resolve("run.json").exists())
        process.runner.resume()
        assertEquals(RunState.Idle, process.runner.progress.value.state)
    }

    @Test fun `a run carries on after the process was killed`() = runBlocking {
        provider.answers["Game Number 25"] = Answer.Found(emptyList())
        val gate = CompletableDeferred<Unit>()
        provider.downloadAnswer = { if (provider.downloads == 22) provider.gate = gate; Answer.Found(pngOf()) }
        process.runner.start(RunScope.Everything)
        provider.waiting.await()
        // Killed: nothing gets the chance to save anything.
        process.job.cancelAndJoin()
        provider.gate = null
        provider.downloadAnswer = { Answer.Found(pngOf()) }
        process = Process().open()
        val end = process.until(RunState.Finished)
        assertEquals(30 to 30, end.done to end.total)
        assertEquals(29, process.cache.state.value.size)
        assertEquals("none was fetched twice", 29, provider.downloads)
        assertEquals(1, end.needsReview)
    }

    @Test fun `a paused run stays paused after a restart`() = runBlocking {
        provider.gate = CompletableDeferred()
        process.runner.start(RunScope.Everything)
        provider.waiting.await()
        process.runner.pause()
        process = Process().open()
        assertEquals(RunState.Paused, process.runner.progress.value.state)
        assertEquals(1, provider.searches.size)
    }

    @Test fun `a run does not go on by itself once everything is turned off`() = runBlocking {
        provider.gate = CompletableDeferred()
        process.runner.start(RunScope.Everything)
        provider.waiting.await()
        process.job.cancelAndJoin()
        settings.value = settings.value.copy(isOn = false)
        process = Process().open()
        assertEquals(RunState.Stopped to ScrapeProblem.Off, process.runner.progress.value.let { it.state to it.problem })
        assertEquals(1, provider.searches.size)
    }

    @Test fun `pausing keeps the reason of a run that had already stopped`() = runBlocking {
        provider.answers["Game Number 1"] = Answer.Failed(ScrapeProblem.QuotaReached)
        process.runner.start(RunScope.Everything)
        process.until(RunState.Stopped)
        process.runner.pause()
        assertEquals(RunState.Stopped, process.runner.progress.value.state)
    }

    @Test fun `damaged saved runs are forgotten`() = runBlocking {
        folder.root.resolve("run.json").writeText("{")
        process = Process().open()
        assertEquals(RunState.Idle, process.runner.progress.value.state)
    }

    @Test fun `it waits for a connection the player allows`() = runBlocking {
        connection.value = Connection.None
        process.runner.start(RunScope.Everything)
        process.until(RunState.WaitingForNetwork)
        connection.value = Connection.Metered
        process.until(RunState.WaitingForWifi)
        assertEquals(0, provider.searches.size)
        settings.value = settings.value.copy(mayUseMobileData = true)
        process.until(RunState.Finished)
        Unit
    }

    @Test fun `a library that can't be read pauses instead of skipping`() = runBlocking {
        process.runner.start(RunScope.Everything)
        process.until(RunState.Finished)
        process.cache.clear()
        provider.gate = CompletableDeferred()
        process.runner.start(RunScope.Everything)
        process.runner.pause()
        hasLibrary = false
        process.runner.resume()
        assertEquals(0, process.until(RunState.Paused).done)
    }

    @Test fun `it stops when the library does not fit`() = runBlocking {
        limit = 1_000
        process.runner.start(RunScope.Everything)
        val stopped = process.until(RunState.Stopped)
        assertEquals(ScrapeProblem.CacheFull, stopped.problem)
        assertTrue(stopped.done < 15)
    }

    // One game

    private val game = games[0]
    private fun offer(id: String, title: String) = Candidate(ArtSource.ScreenScraper, id, listOf(title), true, facts = GameFacts(title))

    @Test fun `an unsure match is used but marked, and its facts are not`() = runBlocking {
        provider.answers["Game Number 1"] = Answer.Found(listOf(offer("x", "Game Number 1 Deluxe")))
        assertEquals(GameOutcome.Done(1, needsReview = true), process.finder.find(game, setOf(MediaKind.Cover)))
        assertEquals(Certainty.Check, process.memory.state.value.match("g1", ArtSource.ScreenScraper)?.certainty)
        assertNull(process.memory.state.value.facts["g1"])
    }

    @Test fun `a game nobody knows is left alone for a while, unless the player asks`() = runBlocking {
        provider.answers["Game Number 1"] = Answer.Found(listOf(offer("x", "Something Else")))
        val kinds = setOf(MediaKind.Cover)
        assertEquals(GameOutcome.Done(0, needsReview = true), process.finder.find(game, kinds))
        process.finder.find(game, kinds)
        assertEquals(1, provider.searches.size)
        process.finder.find(game, kinds, isAsked = true)
        assertEquals(2, provider.searches.size)
        assertEquals(0, provider.downloads)
    }

    @Test fun `the player's choice wins, replaces the art and survives a restart`() = runBlocking {
        process.finder.find(game, setOf(MediaKind.Cover))
        process.finder.choose(game, offer("mine", "My Pick"), setOf(MediaKind.Cover))
        assertEquals("mine", provider.mediaAsked.last())
        assertEquals("My Pick", process.memory.state.value.facts["g1"]?.title)
        process.memory.remember("g1", SavedMatch(ArtSource.ScreenScraper, "other", "Other", Certainty.Sure, 5))
        val again = Process().open()
        assertEquals("mine", again.memory.state.value.match("g1", ArtSource.ScreenScraper)?.candidateId)
        assertFalse("g1" in again.memory.state.value.needsReview)
        again.finder.find(game, setOf(MediaKind.Cover), onlyMissing = false)
        assertEquals("mine", provider.mediaAsked.last())
        assertEquals("no new search", 1, provider.searches.size)
        again.memory.forget("g1", ArtSource.ScreenScraper)
        again.finder.find(game, setOf(MediaKind.Cover), onlyMissing = false)
        assertEquals(2, provider.searches.size)
    }

    @Test fun `none of these is a choice too`() = runBlocking {
        process.finder.chooseNone(game, ArtSource.ScreenScraper)
        assertEquals(GameOutcome.Done(0, needsReview = false), process.finder.find(game, setOf(MediaKind.Cover), isAsked = true))
        assertEquals(0, provider.searches.size)
    }

    @Test fun `the next provider fills what the first one lacks`() = runBlocking {
        val second = FakeProvider(ArtSource.SteamGridDb)
        provider.downloadAnswer = { if (provider.downloads == 0) Answer.Found(pngOf(50, 50)) else Answer.Found(pngOf(1920, 620)) }
        val both = Process(provider, second)
        assertEquals(2, (both.finder.find(game, setOf(MediaKind.Cover, MediaKind.Hero)) as GameOutcome.Done).stored)
        assertEquals(ArtSource.SteamGridDb, both.cache.find("g1", MediaKind.Cover)?.source)
        assertEquals(ArtSource.ScreenScraper, both.cache.find("g1", MediaKind.Hero)?.source)
    }

    @Test fun `a provider without an account is passed over when another one is ready`() = runBlocking {
        provider.blocker = ScrapeProblem.NeedsAccount
        val second = FakeProvider(ArtSource.SteamGridDb)
        assertEquals(1, (Process(provider, second).finder.find(game, setOf(MediaKind.Cover)) as GameOutcome.Done).stored)
        assertEquals(0, provider.searches.size)
        assertEquals(1, (Process(provider, second).finder.candidates(game) as Answer.Found).value.size)
    }

    @Test fun `a fingerprint is only made when both switches are on`() = runBlocking {
        var made = 0
        hasher = object : FileHasher {
            override suspend fun hash(game: LibraryGame) = FileHash("0", "0", "0", 1).also { made++ }
        }
        val finder = Process().finder
        for ((hash, size) in listOf(false to false, true to false, false to true)) {
            settings.value = settings.value.copy(mayShareFileHash = hash, mayShareFileSize = size)
            finder.candidates(game)
        }
        assertEquals(0, made)
        assertTrue(provider.searches.all { it.hash == null })
        settings.value = settings.value.copy(mayShareFileHash = true, mayShareFileSize = true)
        finder.candidates(game)
        assertEquals("0", provider.searches.last().hash?.crc32)
    }

    @Test fun `the key is the only switch, and everything beyond that waits for the player`() {
        val fresh = ScrapeSettings()
        assertEquals(listOf(true, false, false, false), listOf(fresh.isOn, fresh.mayUseMobileData, fresh.mayShareFileHash, fresh.mayShareFileSize))
    }
}
