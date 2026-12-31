package dev.cordless.loft.data.scrape

import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * ScreenScraper's web API, version 2. It wants two things: the player's own account, and an identity it gives
 * to programs it has approved ([app]). Its API only takes them inside the address, so addresses are never
 * logged, and are cleaned of both before anything else sees them.
 *
 * [systems] turns Loft's system ids into ScreenScraper's numbers.
 */
class ScreenScraper(
    private val http: ScrapeHttp,
    private val rules: HostRules,
    private val pace: Pace,
    private val accounts: ScrapeAccounts,
    private val app: ScreenScraperApp?,
    private val systems: Map<String, Int>,
    private val language: String = "en",
    private val base: HttpUrl = "https://api.screenscraper.fr/api2/".toHttpUrl(),
) : ArtProvider {
    override val source = ArtSource.ScreenScraper
    override val kinds: Set<MediaKind> = TYPES.map { it.second }.toSet()

    override suspend fun blocker(): ScrapeProblem? = when {
        account() == null -> ScrapeProblem.NeedsAccount
        app == null || app.id.isBlank || app.password.isBlank -> ScrapeProblem.NotAvailable
        else -> null
    }

    private suspend fun account() = accounts.screenScraper()?.takeUnless { it.user.isBlank || it.password.isBlank }

    override suspend fun search(query: GameQuery): Answer<List<Candidate>> {
        blocker()?.let { return Answer.Failed(it) }
        // Asking about a system it does not know would only use up the player's allowance.
        val system = systems[query.systemId] ?: return Answer.Found(emptyList())
        if (query.hash != null) {
            when (val byHash = byHash(query.name, system, query.hash)) {
                is Answer.Found -> if (byHash.value.isNotEmpty()) return byHash
                is Answer.Failed -> return byHash
            }
        }
        val reply = ask("jeuRecherche.php") {
            addQueryParameter("systemeid", system.toString()).addQueryParameter("recherche", query.name.title)
        }
        return gamesIn(reply) { it["jeux"].items.mapNotNull { game -> candidateOf(game, system, isByHash = false) } }
    }

    /** The name it asks for as "romnom" is the cleaned title too. The real file name is never sent. */
    private suspend fun byHash(name: CleanName, system: Int, hash: FileHash): Answer<List<Candidate>> {
        val reply = ask("jeuInfos.php") {
            addQueryParameter("systemeid", system.toString()).addQueryParameter("romtype", "rom")
            addQueryParameter("romnom", name.title).addQueryParameter("romtaille", hash.size.toString())
            addQueryParameter("crc", hash.crc32).addQueryParameter("md5", hash.md5).addQueryParameter("sha1", hash.sha1)
        }
        return gamesIn(reply) { listOfNotNull(candidateOf(it["jeu"], system, isByHash = true)) }
    }

    override suspend fun media(candidateId: String, kinds: Set<MediaKind>, square: Boolean): Answer<List<MediaOption>> {
        blocker()?.let { return Answer.Failed(it) }
        if (candidateId.toLongOrNull() == null) return Answer.Failed(ScrapeProblem.NotFound)
        return ask("jeuInfos.php") { addQueryParameter("gameid", candidateId) }
            .then { reply -> Answer.Found(mediaIn(reply["jeu"]).filter { it.kind in kinds }) }
    }

    override suspend fun download(option: MediaOption): Answer<ByteArray> {
        blocker()?.let { return Answer.Failed(it) }
        val address = option.address.toHttpUrlOrNull()?.takeIf(rules::allows) ?: return Answer.Failed(ScrapeProblem.WrongAddress)
        // Files served by the API need the account again. Plain files do not, so they do not get it.
        val full = if (address.encodedPath.endsWith(".php")) signed(address.newBuilder()) else address
        return http.get(full, "*/*", option.kind.mostBytes, problemOf = ::problemOf).then { content ->
            // It answers "NOMEDIA" as text instead of with an error.
            if (content.size < 16) Answer.Failed(ScrapeProblem.NotFound) else Answer.Found(content)
        }
    }

    private fun gamesIn(reply: Answer<JsonElement>, read: (JsonElement) -> List<Candidate>): Answer<List<Candidate>> = when (reply) {
        is Answer.Found -> Answer.Found(read(reply.value))
        is Answer.Failed -> if (reply.problem == ScrapeProblem.NotFound) Answer.Found(emptyList()) else reply
    }

    private suspend fun ask(page: String, address: HttpUrl.Builder.() -> Unit): Answer<JsonElement> {
        val url = signed(base.newBuilder().addPathSegment(page).apply(address).addQueryParameter("output", "json"))
        return http.get(url, "application/json", MOST_REPLY, problemOf = ::problemOf).then { content ->
            val response = replyOf(content)["response"] ?: return@then Answer.Failed(ScrapeProblem.BadAnswer)
            // Reading the allowance along with every answer is something ScreenScraper asks of programs.
            val user = response["ssuser"]
            (user["maxrequestspermin"] ?: user["maxrequestsperdmin"]).number?.let(pace::slowTo)
            quotaProblem(user)?.let { return@then Answer.Failed(it) }
            Answer.Found(response)
        }
    }

    private fun quotaProblem(user: JsonElement?): ScrapeProblem? {
        fun isOver(used: String, most: String): Boolean {
            val limit = user[most].number ?: return false
            return limit > 0 && (user[used].number ?: 0) > limit
        }
        return when {
            isOver("requeststoday", "maxrequestsperday") -> ScrapeProblem.QuotaReached
            isOver("requestskotoday", "maxrequestskoperday") -> ScrapeProblem.TooManyUnknown
            else -> null
        }
    }

    private suspend fun signed(address: HttpUrl.Builder): HttpUrl {
        ACCOUNT_FIELDS.forEach(address::removeAllQueryParameters)
        app?.let {
            address.addQueryParameter("devid", it.id.reveal()).addQueryParameter("devpassword", it.password.reveal())
                .addQueryParameter("softname", it.name)
        }
        account()?.let { address.addQueryParameter("ssid", it.user.reveal()).addQueryParameter("sspassword", it.password.reveal()) }
        return address.build()
    }

    private fun candidateOf(game: JsonElement?, system: Int, isByHash: Boolean): Candidate? {
        val id = game["id"].text?.takeIf { it.toLongOrNull() != null } ?: return null
        val names = game["noms"].items.mapNotNull { it["text"].text }.distinct()
        // Its way of saying that the file is known but is not a game.
        if (names.isEmpty() || game["notgame"].isYes || names.any { it.startsWith("ZZZ") }) return null
        val dates = game["dates"].items.mapNotNull { date -> date["text"].text?.take(4)?.toIntOrNull()?.takeIf { it in 1950..2100 } }
        val texts = game["synopsis"].items
        val facts = GameFacts(
            title = names.first(),
            description = (texts.firstOrNull { it["langue"].text == language } ?: texts.firstOrNull { it["langue"].text == "en" })
                ?.get("text").text?.take(GameFacts.LONGEST_TEXT),
            year = dates.minOrNull(),
            developer = game["developpeur"]["text"].text,
            publisher = game["editeur"]["text"].text,
            genres = game["genres"].items.mapNotNull { genre ->
                val words = genre["noms"].items
                (words.firstOrNull { it["langue"].text == language } ?: words.firstOrNull())?.get("text").text
            },
            players = game["joueurs"]["text"].text,
        )
        return Candidate(
            source, id, names,
            isSameSystem = game["systeme"]["id"].number?.let { it == system },
            year = dates.minOrNull(),
            regions = game["noms"].items.mapNotNull { REGIONS[it["region"].text] }.toSet(),
            facts = facts, media = mediaIn(game), isByHash = isByHash,
        )
    }

    private fun mediaIn(game: JsonElement?): List<MediaOption> = game["medias"].items.mapNotNull { item ->
        val rank = TYPES.indexOfFirst { it.first == item["type"].text }.takeIf { it >= 0 } ?: return@mapNotNull null
        val address = item["url"].text?.toHttpUrlOrNull()?.let { url ->
            if (url.isHttps || rules.allows(url)) url else url.newBuilder().scheme("https").build()
        }?.newBuilder()?.apply { ACCOUNT_FIELDS.forEach(::removeAllQueryParameters) }?.build()?.takeIf(rules::allows)
        address?.let { MediaOption(source, TYPES[rank].second, it.toString(), REGIONS[item["region"].text], rank = rank) }
    }

    private fun problemOf(code: Int): ScrapeProblem? = when (code) {
        400 -> ScrapeProblem.BadAnswer
        // Sent while its servers are full, to everyone who has not contributed.
        401 -> ScrapeProblem.ServiceClosed
        // Its documentation gives this one for the program's identity, not the player's.
        403 -> ScrapeProblem.AppRefused
        423 -> ScrapeProblem.ServiceClosed
        426 -> ScrapeProblem.AppRefused
        430 -> ScrapeProblem.QuotaReached
        431 -> ScrapeProblem.TooManyUnknown
        else -> null
    }

    private companion object {
        const val MOST_REPLY = 8 * 1024 * 1024
        val ACCOUNT_FIELDS = listOf("devid", "devpassword", "softname", "ssid", "sspassword")

        /** For kinds with two types, the better one is first. */
        val TYPES = listOf(
            "box-2D" to MediaKind.Cover, "box-2D-back" to MediaKind.BackCover, "box-3D" to MediaKind.Box3d,
            "ss" to MediaKind.Screenshot, "sstitle" to MediaKind.TitleScreen, "wheel-hd" to MediaKind.Logo, "wheel" to MediaKind.Logo,
            "fanart" to MediaKind.Hero, "video-normalized" to MediaKind.Video, "video" to MediaKind.Video, "manuel" to MediaKind.Manual,
        )
        val REGIONS = mapOf(
            "wor" to Region.World, "us" to Region.Usa, "eu" to Region.Europe, "jp" to Region.Japan, "fr" to Region.France,
            "de" to Region.Germany, "sp" to Region.Spain, "it" to Region.Italy, "uk" to Region.UnitedKingdom, "au" to Region.Australia,
            "br" to Region.Brazil, "kr" to Region.Korea, "cn" to Region.China, "tw" to Region.Taiwan, "asi" to Region.Asia,
            "ca" to Region.Canada, "nl" to Region.Netherlands, "pt" to Region.Portugal, "ru" to Region.Russia, "se" to Region.Sweden,
        )
    }
}
