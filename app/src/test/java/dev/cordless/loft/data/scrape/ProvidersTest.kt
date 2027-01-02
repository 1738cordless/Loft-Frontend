package dev.cordless.loft.data.scrape

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Against a server on this computer with small replies written by hand. Nothing here reaches a real provider. */
class ProvidersTest {
    private val server = MockWebServer()
    private val accounts = FakeAccounts()
    private val waits = mutableListOf<Long>()
    private var clock = 0L
    private var isOn = true
    private lateinit var grid: SteamGridDb
    private lateinit var scraper: ScreenScraper
    private lateinit var pace: Pace
    private val app = ScreenScraperApp(Secret(FakeAccounts.APP_ID), Secret(FakeAccounts.APP_PASSWORD), "Loft")
    private val query = GameQuery(gameOf("id-of-game", "Legend of Zelda, The - A Link to the Past (USA) (Rev 1)"))
    private val hash = FileHash("0ABC1234", "m".repeat(32), "s".repeat(40), 1048576)

    @Before fun start() {
        server.start()
        pace = Pace(1_200, { clock }, { waits += it; clock += it })
        val rules = HostRules("example.invalid", testHost = server.hostName)
        val http = ScrapeHttp(rules, Dispatchers.IO, pace, isOn = { isOn }, isUnmetered = { true })
        grid = SteamGridDb(http, rules, accounts, server.url("/api/v2/"))
        scraper = scraper(app)
    }

    private fun scraper(app: ScreenScraperApp?): ScreenScraper {
        val rules = HostRules("example.invalid", testHost = server.hostName)
        return ScreenScraper(ScrapeHttp(rules, Dispatchers.IO, pace, isOn = { isOn }, isUnmetered = { true }), rules, pace, accounts, app, mapOf("snes" to 4), base = server.url("/api2/"))
    }

    @After fun stop() = server.close()

    private fun reply(text: String, code: Int = 200) = server.enqueue(MockResponse.Builder().code(code).body(text).build())
    private fun reply(content: ByteArray) = server.enqueue(MockResponse.Builder().body(Buffer().write(content)).build())
    private fun request(): RecordedRequest = server.takeRequest()
    private fun <T> found(answer: Answer<T>): T = (answer as? Answer.Found)?.value ?: error("$answer")
    private fun problem(answer: Answer<*>) = (answer as? Answer.Failed)?.problem

    private fun game(id: Int = 7, system: Int = 4, extra: String = "", medias: String = "") = """{"id":"$id","noms":[
        {"region":"ss","text":"The Legend of Zelda : A Link to the Past"},{"region":"us","text":"The Legend of Zelda: A Link to the Past"}],
        "systeme":{"id":"$system","text":"x"},"dates":[{"region":"jp","text":"1991-11-21"},{"region":"us","text":"1992-04-13"}],
        "synopsis":[{"langue":"fr","text":"Bonjour"},{"langue":"en","text":"Hello"}],"developpeur":{"text":"Dev"},"joueurs":{"text":"1"},
        "genres":[{"noms":[{"langue":"en","text":"Action"}]}],"medias":[$medias]$extra}"""

    private fun media(type: String, address: String, region: String = "us") = """{"type":"$type","region":"$region","url":"$address"}"""
    private fun jeux(vararg games: String, user: String = "{}") = """{"header":{"success":"true"},"response":{"ssuser":$user,"jeux":[${games.joinToString()}]}}"""

    // Nothing is sent unless the player wants it

    @Test fun `without an account there is no request`() = runBlocking {
        accounts.key = null
        accounts.account = null
        for (provider in listOf(grid, scraper)) {
            assertEquals(ScrapeProblem.NeedsAccount, provider.blocker())
            assertEquals(ScrapeProblem.NeedsAccount, problem(provider.search(query)))
            assertEquals(ScrapeProblem.NeedsAccount, problem(provider.media("7", MediaKind.entries.toSet())))
            assertEquals(ScrapeProblem.NeedsAccount, problem(provider.download(MediaOption(provider.source, MediaKind.Cover, server.url("/a.png").toString()))))
        }
        accounts.key = Secret(" ")
        assertEquals(ScrapeProblem.NeedsAccount, grid.blocker())
        assertEquals(0, server.requestCount)
    }

    @Test fun `with fresh settings, the key alone decides whether anything is sent`() = runBlocking {
        isOn = ScrapeSettings().isOn
        accounts.key = null
        assertEquals(ScrapeProblem.NeedsAccount, problem(grid.search(query)))
        assertEquals(0, server.requestCount)
        accounts.key = Secret(FakeAccounts.KEY)
        reply("""{"success":true,"data":[]}""")
        assertEquals(emptyList<Candidate>(), found(grid.search(query)))
        assertEquals(1, server.requestCount)
        accounts.key = null
        assertEquals("removing it stops it again", ScrapeProblem.NeedsAccount, problem(grid.search(query)))
        assertEquals(1, server.requestCount)
        assertEquals("only what SteamGridDB has", emptySet<MediaKind>(), ScrapeSettings().kinds - grid.kinds)
    }

    @Test fun `without an approved program ScreenScraper is not available`() = runBlocking {
        val none = scraper(null)
        assertEquals(ScrapeProblem.NotAvailable, none.blocker())
        assertEquals(ScrapeProblem.NotAvailable, problem(none.search(query)))
        assertEquals(0, server.requestCount)
    }

    @Test fun `turned off means no request at all`() = runBlocking {
        isOn = false
        assertEquals(ScrapeProblem.Off, problem(grid.search(query)))
        assertEquals(ScrapeProblem.Off, problem(scraper.search(query)))
        assertEquals(ScrapeProblem.Off, problem(grid.download(MediaOption(ArtSource.SteamGridDb, MediaKind.Cover, server.url("/a").toString()))))
        assertEquals(0, server.requestCount)
    }

    // SteamGridDB

    @Test fun `icons have a dedicated endpoint and never substitute a game cover`() = runBlocking {
        val icon = MediaKind.entries.single { it.folder == "icon" }
        reply("""{"success":true,"data":[{"url":"${server.url("/a.png")}","width":256,"height":256}]}""")
        assertEquals(icon, found(grid.media("12", setOf(icon))).single().kind)
        assertEquals(1, server.requestCount)
        val location = request().url
        assertEquals("/api/v2/icons/game/12", location.encodedPath)
        assertEquals("image/png", location.queryParameter("mimes"))
        assertEquals("false", location.queryParameter("nsfw"))
    }

    @Test fun `a background that is sharp on a screen goes before a small one`() = runBlocking {
        reply("""{"success":true,"data":[{"url":"${server.url("/small.png")}","width":1920,"height":620},{"url":"${server.url("/sharp.png")}","width":3840,"height":1240}]}""")
        val options = found(grid.media("12", setOf(MediaKind.Hero)))
        assertEquals(listOf(1240, 620), options.map { it.height })
        assertEquals(1240, bestMedia(options, setOf(MediaKind.Hero), emptySet()).getValue(MediaKind.Hero).height)
        assertNull(request().url.queryParameter("dimensions"))
    }

    @Test fun `batch ranks usable crop detail across pages while manual choices retain their original`() = runBlocking {
        val chosen = server.url("/hero/first.png?version=2")
        val thumb = server.url("/thumb/first.png")
        reply("""{"success":true,"page":0,"total":4,"limit":2,"data":[
            {"url":"$chosen","thumb":"$thumb","width":1600,"height":650},
            {"url":"${server.url("/wide.png")}","width":1920,"height":620}]}""")
        reply("""{"success":true,"page":1,"total":4,"limit":2,"data":[
            {"url":"${server.url("/best.png")}","width":3840,"height":1240},
            {"url":"$thumb","thumb":"$thumb","width":3840,"height":1240}]}""")
        val kinds = setOf(MediaKind.Hero)
        val options = found(grid.media("12", kinds))
        assertEquals(listOf(3840, 1600, 1920), options.map { it.width })
        assertEquals(620, cropLines(1920, 620))
        assertEquals(1080, cropLines(1920, 1080))
        assertEquals(720, cropLines(1280, 2160))
        assertEquals(3840, bestMedia(options.reversed(), kinds, emptySet()).getValue(MediaKind.Hero).width)
        assertNull(request().url.queryParameter("dimensions"))
        assertEquals("1", request().url.queryParameter("page"))
        val manual = options.single { it.width == 1600 }
        assertEquals(thumb.toString(), manual.thumbnail)
        reply(pngOf(800, 325))
        assertArrayEquals(pngOf(800, 325), found(grid.preview(manual)))
        assertEquals(thumb, request().url)
        reply(pngOf(1600, 650))
        assertArrayEquals(pngOf(1600, 650), found(grid.download(manual)))
        assertEquals(chosen, request().url)
        reply(pngOf(800, 325))
        assertEquals(ScrapeProblem.BadAnswer, problem(grid.download(manual)))
    }

    @Test fun `covers for a platform are asked for as squares`() = runBlocking {
        repeat(2) { reply("""{"success":true,"data":[]}""") }
        found(grid.media("12", setOf(MediaKind.Cover), square = true))
        found(grid.media("12", setOf(MediaKind.Cover)))
        assertEquals("512x512,1024x1024", request().url.queryParameter("dimensions"))
        assertEquals("600x900,660x930,342x482", request().url.queryParameter("dimensions"))
    }

    @Test fun `a response explicitly marked unsafe is not offered even if a filter was ignored`() = runBlocking {
        reply("""{"success":true,"data":[{"url":"${server.url("/unsafe.png")}","nsfw":true}]}""")
        assertTrue(found(grid.media("12", setOf(MediaKind.Hero))).isEmpty())
    }

    @Test fun `SteamGridDB gets the clean title and nothing about the file or device`() = runBlocking {
        reply("""{"success":true,"data":[{"id":12,"name":"The Legend of Zelda: A Link to the Past","release_date":690681600,"types":[],"verified":true},{"name":"no id"}]}""")
        val candidate = found(grid.search(query)).single()
        assertEquals("12", candidate.id)
        assertEquals(1991, candidate.year)
        assertEquals("1991-11-21", candidate.facts.releaseDate)
        assertNull(candidate.isSameSystem)
        val request = request()
        assertEquals("/api/v2/search/autocomplete/The%20Legend%20of%20Zelda:%20A%20Link%20to%20the%20Past", request.target)
        assertEquals("Bearer ${FakeAccounts.KEY}", request.headers["Authorization"])
        assertEquals("Loft", request.headers["User-Agent"])
        assertEquals(setOf("user-agent", "accept", "authorization", "accept-encoding", "host", "connection"), request.headers.names().map { it.lowercase() }.toSet())
    }

    @Test fun `SteamGridDB pictures are listed for the kinds asked for`() = runBlocking {
        reply("""{"success":true,"data":[{"id":1,"url":"${server.url("/grid/a.png")}","width":600,"height":900},{"id":2,"url":"https://elsewhere.invalid/b.png"}]}""")
        reply("""{"success":true,"data":[]}""")
        val options = found(grid.media("12", setOf(MediaKind.Cover, MediaKind.Logo, MediaKind.Video)))
        assertEquals(listOf(server.url("/grid/a.png").toString()), options.map { it.address })
        assertEquals(600 to 900, options.single().let { it.width to it.height })
        val grids = request().url
        assertEquals("/api/v2/grids/game/12", grids.encodedPath)
        assertEquals(listOf("static", "false", "false", "false"), listOf("types", "nsfw", "humor", "epilepsy").map(grids::queryParameter))
        assertEquals("/api/v2/logos/game/12", request().url.encodedPath)
    }

    @Test fun `the key does not go along with a picture`() = runBlocking {
        reply(pngOf())
        assertArrayEquals(pngOf(), found(grid.download(MediaOption(ArtSource.SteamGridDb, MediaKind.Cover, server.url("/a.png").toString()))))
        assertNull(request().headers["Authorization"])
    }

    @Test fun `a key can be checked without any game`() = runBlocking {
        reply("""{"success":true,"data":[]}""")
        assertNull(grid.checkKey())
        assertEquals("/api/v2/search/autocomplete/Tetris", request().target)
        reply("""{"success":false}""", 401)
        assertEquals(ScrapeProblem.AccountRefused, grid.checkKey())
        accounts.key = null
        assertEquals(ScrapeProblem.NeedsAccount, grid.checkKey())
        assertEquals(2, server.requestCount)
    }

    @Test fun `SteamGridDB refusals have their reason`() = runBlocking {
        reply("""{"success":false}""", 401)
        assertEquals(ScrapeProblem.AccountRefused, problem(grid.search(query)))
        reply("""{"success":false}""", 404)
        assertEquals(emptyList<Candidate>(), found(grid.search(query)))
        reply("<html>hello</html>")
        assertEquals(ScrapeProblem.BadAnswer, problem(grid.search(query)))
        reply("""{"success":false,"errors":["x"]}""")
        assertEquals(ScrapeProblem.BadAnswer, problem(grid.search(query)))
        reply("", 500)
        assertEquals(ScrapeProblem.ServerTrouble, problem(grid.search(query)))
    }

    // ScreenScraper

    @Test fun `ScreenScraper is asked by clean title and system`() = runBlocking {
        reply(jeux(game(), game(8, system = 1), game(9, extra = ""","notgame":"true"""")))
        val candidates = found(scraper.search(query))
        assertEquals(listOf("7" to true, "8" to false), candidates.map { it.id to it.isSameSystem })
        assertEquals(1991, candidates[0].year)
        assertEquals("Hello", candidates[0].facts.description)
        assertEquals(listOf("Action"), candidates[0].facts.genres)
        assertEquals(Certainty.Sure, judge(query, candidates).certainty)
        val url = request().url
        assertEquals("/api2/jeuRecherche.php", url.encodedPath)
        assertEquals("The Legend of Zelda: A Link to the Past", url.queryParameter("recherche"))
        assertEquals("4", url.queryParameter("systemeid"))
        assertEquals(
            setOf("systemeid", "recherche", "output", "devid", "devpassword", "softname", "ssid", "sspassword"), url.queryParameterNames,
        )
    }

    @Test fun `accounts are taken out of media addresses and only put back for the request`() = runBlocking {
        val address = server.url("/api2/mediaJeu.php?devid=a&devpassword=b&softname=c&ssid=d&sspassword=e&jeuid=7&media=box-2D(us)").toString()
        reply(jeux(game(medias = listOf(media("box-2D", address), media("bezel-16-9", address), media("ss", "https://other.invalid/a.png")).joinToString())))
        val option = found(scraper.search(query)).single().media!!.single()
        assertEquals(MediaKind.Cover, option.kind)
        assertEquals(Region.Usa, option.region)
        assertEquals(setOf("jeuid", "media"), option.address.toHttpUrl().queryParameterNames)
        reply(pngOf())
        found(scraper.download(option))
        request()
        val url = request().url
        assertEquals(FakeAccounts.USER, url.queryParameter("ssid"))
        assertEquals("box-2D(us)", url.queryParameter("media"))
        // A plain file needs no account, so it gets none.
        reply(pngOf())
        found(scraper.download(option.copy(address = server.url("/medias/a.png").toString())))
        assertEquals(emptySet<String>(), request().url.queryParameterNames)
        reply("NOMEDIA")
        assertEquals(ScrapeProblem.NotFound, problem(scraper.download(option)))
    }

    @Test fun `a fingerprint is asked first, and the real file name is not in it`() = runBlocking {
        reply("""{"response":{"jeu":${game()}}}""")
        val byHash = GameQuery(query.name, "snes", hash)
        assertTrue(found(scraper.search(byHash)).single().isByHash)
        val url = request().url
        assertEquals("/api2/jeuInfos.php", url.encodedPath)
        assertEquals(listOf(hash.crc32, hash.md5, hash.sha1, "1048576"), listOf("crc", "md5", "sha1", "romtaille").map(url::queryParameter))
        assertEquals("The Legend of Zelda: A Link to the Past", url.queryParameter("romnom"))
        reply("Erreur : Rom/Iso/Dossier non trouv\u00e9e !", 404)
        reply(jeux(game()))
        assertFalse(found(scraper.search(byHash)).single().isByHash)
    }

    @Test fun `a system ScreenScraper has no number for costs no request`() = runBlocking {
        assertEquals(emptyList<Candidate>(), found(scraper.search(GameQuery(query.name, "unknown"))))
        assertEquals(0, server.requestCount)
    }

    @Test fun `ScreenScraper's own codes`() = runBlocking {
        for ((code, expected) in listOf(
            400 to ScrapeProblem.BadAnswer, 401 to ScrapeProblem.ServiceClosed, 403 to ScrapeProblem.AppRefused, 423 to ScrapeProblem.ServiceClosed,
            426 to ScrapeProblem.AppRefused, 430 to ScrapeProblem.QuotaReached, 431 to ScrapeProblem.TooManyUnknown,
        )) {
            reply("Erreur", code)
            assertEquals("$code", expected, problem(scraper.search(query)))
        }
        reply("Erreur", 404)
        assertEquals(emptyList<Candidate>(), found(scraper.search(query)))
    }

    @Test fun `the allowance in the answer is respected`() = runBlocking {
        reply(jeux(game(), user = """{"requeststoday":"20001","maxrequestsperday":"20000"}"""))
        assertEquals(ScrapeProblem.QuotaReached, problem(scraper.search(query)))
        reply(jeux(game(), user = """{"requestskotoday":2001,"maxrequestskoperday":2000}"""))
        assertEquals(ScrapeProblem.TooManyUnknown, problem(scraper.search(query)))
        reply(jeux(game(), user = """{"maxrequestsperdmin":"20","requeststoday":"1","maxrequestsperday":"20000"}"""))
        found(scraper.search(query))
        assertEquals(3_000, pace.gap)
        pace.slowTo(100_000)
        assertEquals("never faster than Loft's own pace", 1_200, pace.gap)
    }

    @Test fun `a stray comma does not spoil the answer`() = runBlocking {
        reply("""{"response":{"jeux":[${game()},],}}""")
        assertEquals(1, found(scraper.search(query)).size)
    }

    // The connection

    @Test fun `requests keep their distance`() = runBlocking {
        repeat(3) { reply("""{"success":true,"data":[]}""") }
        repeat(3) { grid.search(query) }
        assertEquals(listOf(1_200L, 1_200L), waits)
    }

    @Test fun `busy means waiting longer each time, then giving up`() = runBlocking {
        repeat(4) { reply("", 429) }
        assertEquals(ScrapeProblem.Busy, problem(grid.search(query)))
        assertEquals(4, server.requestCount)
        assertEquals(listOf(5_000L, 10_000L, 20_000L), waits.filter { it >= 5_000 })
    }

    @Test fun `the server's own waiting time is used, unless it is too long`() = runBlocking {
        server.enqueue(MockResponse.Builder().code(429).addHeader("Retry-After", "42").build())
        reply("""{"success":true,"data":[]}""")
        found(grid.search(query))
        assertTrue(42_000L in waits)
        server.enqueue(MockResponse.Builder().code(429).addHeader("Retry-After", "7200").build())
        assertEquals(ScrapeProblem.Busy, problem(grid.search(query)))
        assertEquals(3, server.requestCount)
    }

    @Test fun `redirects are only followed inside, and never with the key to another place`() = runBlocking {
        server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "http://192.0.2.1/x").build())
        assertEquals(ScrapeProblem.WrongAddress, problem(grid.search(query)))
        assertEquals(1, server.requestCount)
        MockWebServer().use { other ->
            other.start()
            other.enqueue(MockResponse.Builder().body("""{"success":true,"data":[]}""").build())
            server.enqueue(MockResponse.Builder().code(302).addHeader("Location", other.url("/moved").toString()).build())
            found(grid.search(query))
            assertNull(other.takeRequest().headers["Authorization"])
        }
        repeat(10) { server.enqueue(MockResponse.Builder().code(302).addHeader("Location", "/again").build()) }
        assertEquals(ScrapeProblem.ServerTrouble, problem(grid.search(query)))
    }

    @Test fun `too much is cut off, with or without a length`() = runBlocking {
        val option = MediaOption(ArtSource.SteamGridDb, MediaKind.Cover, server.url("/a.png").toString())
        server.enqueue(MockResponse.Builder().addHeader("Content-Length", "99999999").build())
        assertEquals(ScrapeProblem.TooLarge, problem(grid.download(option)))
        server.enqueue(MockResponse.Builder().chunkedBody(Buffer().write(ByteArray(MediaKind.Cover.mostBytes + 1)), 65_536).build())
        assertEquals(ScrapeProblem.TooLarge, problem(grid.download(option)))
    }

    @Test fun `only https on the provider's domain is allowed`() {
        val rules = HostRules("steamgriddb.com")
        fun allows(address: String) = rules.allows(address.toHttpUrl())
        assertTrue(allows("https://www.steamgriddb.com/api"))
        assertTrue(allows("https://cdn2.steamgriddb.com/a.png"))
        assertTrue(allows("https://steamgriddb.com/"))
        assertFalse(allows("http://www.steamgriddb.com/api"))
        assertFalse(allows("https://steamgriddb.com.evil.invalid/"))
        assertFalse(allows("https://evilsteamgriddb.com/"))
        assertFalse(allows("https://www.steamgriddb.com:8443/"))
        assertFalse(allows("https://user:pass@www.steamgriddb.com/"))
        assertFalse(allows("https://localhost/"))
    }

    @Test fun `no account ever shows up in text`() = runBlocking {
        val seen = mutableListOf<Any?>(accounts.key, accounts.account, app, grid, scraper, app.id, ScreenScraperAccount(Secret(FakeAccounts.USER), Secret(FakeAccounts.PASSWORD)))
        reply(jeux(game(medias = media("ss", server.url("/api2/mediaJeu.php?ssid=${FakeAccounts.USER}&sspassword=${FakeAccounts.PASSWORD}&devid=${FakeAccounts.APP_ID}&devpassword=${FakeAccounts.APP_PASSWORD}&jeuid=1").toString()))))
        seen += scraper.search(query)
        reply("", 430)
        seen += scraper.search(query)
        server.close()
        seen += scraper.search(query)
        seen += grid.search(query)
        val text = seen.joinToString("\n")
        FakeAccounts.All.forEach { assertFalse(it, it in text) }
        assertEquals(ScrapeProblem.Offline, (seen.last() as Answer.Failed).problem)
    }

    @Test fun `known fingerprints`() {
        val hash = hashOf("123456789".toByteArray())
        assertEquals("CBF43926", hash.crc32)
        assertEquals("25f9e794323b453885f5181f1b624d0b", hash.md5)
        assertEquals("f7c3bc1d808e04732adf679965ccc34ca7ae3441", hash.sha1)
        assertEquals(9L, hash.size)
    }

    @Test fun `packed games and lists are not fingerprinted`() = runBlocking {
        val tree = FakeTree(mapOf("doc-a" to "123456789".toByteArray()))
        assertEquals("CBF43926", TreeFileHasher(tree).hash(gameOf("a", "A"))?.crc32)
        assertNull(TreeFileHasher(tree).hash(gameOf("a", "A", ending = "zip")))
        assertNull(TreeFileHasher(tree).hash(gameOf("gone", "Gone")))
    }
}
