package dev.cordless.loft.data.scrape

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Small developer API v1 fixtures. The interceptor answers every request without connecting. */
class IiDbTest {
    private val query = GameQuery(CleanName("Ape Escape 3", setOf(Region.Usa)), "ps2", FileHash("a", "b", "c", 123))
    private val rules = HostRules("iisu.network")
    private var saved: Secret? = Secret(FakeAccounts.KEY)
    private val accounts = object : ScrapeAccounts by FakeAccounts() {
        override suspend fun iiDbKey() = saved
    }
    private var body = ""
    private var status = 200
    private val requests = mutableListOf<Request>()
    private val calls get() = requests.map { it.url }
    private val http = ScrapeHttp(rules, Dispatchers.IO, Pace(0), isUnmetered = { true }, exchange = Interceptor { chain ->
        val request = chain.request()
        requests += request
        val bytes = if (request.url.host == "assets.iisu.network") pngOf() else body.encodeToByteArray()
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("Fixture")
            .body(bytes.toResponseBody()).build()
    })
    private val provider = IiDb(http, rules, accounts, system = { id -> Systems.firstOrNull { it.id == id } })

    private fun <T> found(answer: Answer<T>) = (answer as? Answer.Found)?.value ?: error("$answer")

    @Test fun `only a saved iiDB key permits access and a malformed access response is not success`() = runBlocking {
        saved = null
        assertEquals(ScrapeProblem.NeedsAccount, provider.blocker())
        assertEquals(ScrapeProblem.NeedsAccount, provider.checkKey())
        assertEquals(Answer.Failed(ScrapeProblem.NeedsAccount), provider.search(query))
        assertTrue(calls.isEmpty())
        saved = Secret(FakeAccounts.KEY)
        body = """{"user_id":1,"user_type":"user","tier":{"code":"example","api_tier":1,"requests_per_second":1},"api_key":{"has_api_key":true,"scope":"account"}}"""
        assertNull(provider.checkKey())
        assertEquals("https://iidb-api.iisu.network/api/v1/me/access", calls.single().toString())
        assertEquals("GET", requests.single().method)
        assertEquals(FakeAccounts.KEY, requests.single().header("X-API-Key"))
        assertNull(requests.single().header("Authorization"))
        body = "{}"
        assertEquals(ScrapeProblem.BadAnswer, provider.checkKey())
        status = 401
        assertEquals(ScrapeProblem.AccountRefused, provider.checkKey())
        status = 429
        assertEquals(Answer.Failed(ScrapeProblem.Busy), provider.search(query))
        assertEquals(4, calls.size)
    }

    @Test fun `only the cleaned name is sent and the parent not the release owns the facts and art`() = runBlocking {
        body = """{"match":{"status":"matched","parent":{"id":46185,"name":"Ape Escape 3","year":2005,
            "developer":"SCE Japan Studio","publisher":"Sony"},"game":{"id":5,"title":"Ape Escape III","region":"USA"}},
            "artwork_status":"not_requested"}"""
        val game = found(provider.search(query)).single()
        assertEquals("46185", game.id)
        assertEquals(ArtSource.IiDb, game.source)
        assertEquals(GameFacts(title = "Ape Escape 3", year = 2005, developer = "SCE Japan Studio", publisher = "Sony"), game.facts)
        assertEquals(listOf("Ape Escape 3", "Ape Escape III"), game.titles)
        assertEquals(setOf(Region.Usa), game.regions)
        assertNull(game.isSameSystem)
        assertFalse(game.isByHash)
        val url = calls.single()
        assertEquals("/api/v1/resolve", url.encodedPath)
        assertEquals(setOf("title", "include"), url.queryParameterNames)
        assertEquals(query.name.title, url.queryParameter("title"))
        assertEquals("parent_metadata,game", url.queryParameter("include"))
    }

    @Test fun `ambiguous suggestions stay available to pick without an automatic winner`() = runBlocking {
        body = """{"match":{"status":"needs_choice"},"artwork_status":"not_requested","candidate_count":3,
            "candidates_truncated":true,"candidates":[{"id":1,"name":"Ape Escape 3","year":2005,"reason":"name_exact"},
            {"id":2,"name":"Ape Escape 3 Special","reason":"name_prefix"}]}"""
        val choices = found(provider.search(query))
        assertEquals(listOf("1", "2"), choices.map { it.id })
        assertNull(judge(query, choices).chosen)
        body = """{"match":{"status":"not_found"},"artwork_status":"not_requested"}"""
        assertTrue(found(provider.search(query)).isEmpty())
        body = """{"match":{"status":"matched"},"artwork_status":"not_requested"}"""
        assertEquals(Answer.Failed(ScrapeProblem.BadAnswer), provider.search(query))
    }

    @Test fun `wrong release platform and supplemental content cannot win`() = runBlocking {
        val other = GameQuery(query.name, "psx")
        body = """{"match":{"status":"matched","parent":{"id":1,"name":"Ape Escape 3"},
            "game":{"id":3,"platform_name":"PlayStation 2"}},"artwork_status":"not_requested"}"""
        assertNull(judge(other, found(provider.search(other))).chosen)
        body = """{"match":{"status":"matched","parent":{"id":1,"name":"Ape Escape 3"}},
            "content_role":"supplemental","artwork_status":"blocked"}"""
        assertTrue(found(provider.search(query)).isEmpty())
    }

    @Test fun `a wrong sequel or release year still requires a player even when the service says matched`() = runBlocking {
        body = """{"match":{"status":"matched","parent":{"id":46185,"name":"Ape Escape 3","year":2005}},"artwork_status":"not_requested"}"""
        for (name in listOf(CleanName("Ape Escape 2"), CleanName("Ape Escape 3", year = 1999))) {
            val other = GameQuery(name, "ps2")
            assertNull(judge(other, found(provider.search(other))).chosen)
        }
        assertEquals("46185", judge(query, found(provider.search(query))).chosen?.id)
    }

    @Test fun `platform search uses platform IDs and requests the platform icon once for both square roles`() = runBlocking {
        body = """{"query":"PlayStation","normalized_query":"playstation","results":[{"platform_id":7,"name":"PlayStation","tier":"primary","release_year":1994}]}"""
        val platform = found(provider.searchPlatforms(GameQuery(CleanName("PlayStation"), "psx"))).single()
        assertEquals("platform:7", platform.id)
        assertEquals(1994, platform.year)
        assertEquals("/api/v1/search/platforms", calls.single().encodedPath)
        assertEquals("PlayStation", calls.single().queryParameter("q"))
        body = """{"match":{"status":"matched","platform":{"id":7,"name":"PlayStation"}},"artwork_status":"available",
            "artwork":{"platform_icon":[{"id":11,"type":"platform_icon","url":"https://assets.iisu.network/icon.png"}]}}"""
        val wanted = setOf(MediaKind.Cover, MediaKind.Icon)
        assertEquals(wanted, found(provider.media(platform.id, wanted)).map { it.kind }.toSet())
        val url = calls.last()
        assertEquals("/api/v1/resolve/platforms", url.encodedPath)
        assertEquals("7", url.queryParameter("platform_id"))
        assertEquals("recommended", url.queryParameter("artwork"))
        assertEquals("platform_icon", url.queryParameter("slots"))
    }

    @Test fun `square lookups never present portrait art as a square`() = runBlocking {
        body = """{"match":{"status":"matched","parent":{"id":4,"name":"Game"}},"artwork_status":"available","artwork":{
            "boxart":[{"id":1,"type":"boxart","url":"https://assets.iisu.network/box.png"}],
            "icon":[{"id":2,"type":"icon","url":"https://assets.iisu.network/square.png","resolution":"512x512"}]}}"""
        val cover = setOf(MediaKind.Cover)
        assertTrue(found(provider.media("4", cover, square = true)).single().address.endsWith("square.png"))
        assertTrue(found(provider.media("4", cover)).single().address.endsWith("box.png"))
        body = body.replace("512x512", "400x800")
        assertTrue(found(provider.media("4", cover, square = true)).isEmpty())
    }

    @Test fun `explicit picture slots preserve recommendation order and exclude foreign or mislabeled assets`() = runBlocking {
        body = """{"match":{"status":"matched","parent":{"id":4,"name":"Game"}},"artwork_status":"partial","artwork":{
            "boxart":[{"id":1,"type":"boxart","url":"https://assets.iisu.network/box.png","region":"Japan"}],
            "icon":[{"id":2,"type":"icon","url":"https://assets.iisu.network.example.org/icon.png"}],
            "background":[{"id":3,"type":"banner","url":"https://assets.iisu.network/banner.png","resolution":"1920 x 1080",
            "thumbnail_url":"https://assets.iisu.network/small.webp"},{"id":4,"type":"hero","url":"https://assets.iisu.network/hero.png"}],
            "logo":[{"id":5,"type":"logo","url":"https://assets.iisu.network/logo.png"}],
            "screenshot":[{"id":6,"type":"screenshot","url":"https://assets.iisu.network/shot.jpg"},
            {"id":7,"type":"soundbite","url":"https://assets.iisu.network/not-a-picture"}]}}"""
        val art = found(provider.media("4", provider.kinds))
        val url = calls.single()
        assertEquals("/api/v1/assets/parents/4", url.encodedPath)
        assertEquals("asset_metadata", url.queryParameter("include"))
        assertEquals(setOf("boxart", "iisu_boxart", "icon", "background", "logo", "screenshot"), url.queryParameter("slots")!!.split(',').toSet())
        assertEquals(Region.Japan, art.single { it.kind == MediaKind.Cover }.region)
        assertFalse(art.any { it.kind == MediaKind.Icon })
        assertEquals(1, art.count { it.kind == MediaKind.Logo })
        assertEquals(1, art.count { it.kind == MediaKind.Screenshot })
        val backgrounds = art.filter { it.kind == MediaKind.Hero }
        assertEquals(listOf(0, 1), backgrounds.map { it.rank })
        assertEquals(1920 to 1080, backgrounds.first().let { it.width to it.height })
        assertEquals("https://assets.iisu.network/small.webp", backgrounds.first().thumbnail)
        assertEquals(Answer.Failed(ScrapeProblem.BadAnswer), provider.media("5", provider.kinds))
        assertEquals(Answer.Failed(ScrapeProblem.NotFound), provider.media("platform:../4", provider.kinds))
        assertEquals(Answer.Failed(ScrapeProblem.NotFound), provider.media("+4", provider.kinds))
        assertTrue(found(provider.media("4", setOf(MediaKind.Video))).isEmpty())
        assertEquals(2, calls.size)
    }

    @Test fun `public preview and original requests do not carry either credential`() = runBlocking {
        val base = "https://assets.iisu.network"
        val option = MediaOption(provider.source, MediaKind.Cover, "$base/full", thumbnail = "$base/small")
        assertArrayEquals(pngOf(), found(provider.preview(option)))
        assertArrayEquals(pngOf(), found(provider.download(option)))
        assertEquals(listOf("/small", "/full"), calls.map { it.encodedPath })
        requests.forEach {
            assertNull(it.header("X-API-Key"))
            assertNull(it.header("Authorization"))
        }
        assertEquals(Answer.Failed(ScrapeProblem.WrongAddress), provider.download(option.copy(address = "https://iidb-api.iisu.network/api/v1/me/access")))
        assertEquals(Answer.Failed(ScrapeProblem.WrongAddress), provider.preview(option.copy(thumbnail = "http://assets.iisu.network/small")))
        saved = null
        assertEquals(Answer.Failed(ScrapeProblem.NeedsAccount), provider.download(option))
        assertEquals(2, requests.size)
    }
}
