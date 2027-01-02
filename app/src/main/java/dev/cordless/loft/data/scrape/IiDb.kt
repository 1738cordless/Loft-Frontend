package dev.cordless.loft.data.scrape

import dev.cordless.loft.data.catalog.SystemDef
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** iiDB developer API v1. Only a cleaned title or an ID returned by iiDB leaves Loft. */
internal class IiDb(
    private val http: ScrapeHttp,
    private val rules: HostRules,
    private val accounts: ScrapeAccounts,
    private val system: (String) -> SystemDef? = { null },
) : ArtProvider {
    override val source = ArtSource.IiDb
    override val kinds = setOf(MediaKind.Cover, MediaKind.Icon, MediaKind.Hero, MediaKind.Logo, MediaKind.Screenshot)

    private suspend fun key() = accounts.iiDbKey()?.takeUnless { it.isBlank }

    override suspend fun blocker() = if (key() == null) ScrapeProblem.NeedsAccount else null

    /** The access reply can include account details. Never keep or report its contents. */
    suspend fun checkKey(): ScrapeProblem? = when (val answer = ask("me/access")) {
        is Answer.Failed -> answer.problem
        is Answer.Found -> when (answer.value["api_key"]["has_api_key"]) {
            JsonPrimitive(true) -> null
            JsonPrimitive(false) -> ScrapeProblem.AccountRefused
            else -> ScrapeProblem.BadAnswer
        }
    }

    override suspend fun search(query: GameQuery): Answer<List<Candidate>> {
        val title = query.name.title
        if (title.isBlank() || title.length > 500) return Answer.Found(emptyList())
        return ask("resolve") {
            addQueryParameter("title", title)
            addQueryParameter("include", "parent_metadata,game")
        }.then { iiDbGames(it, query, system(query.systemId)) }
    }

    suspend fun searchPlatforms(query: GameQuery): Answer<List<Candidate>> {
        val title = query.name.title
        if (title.isBlank()) return Answer.Found(emptyList())
        return ask("search/platforms") {
            addQueryParameter("q", title)
            addQueryParameter("limit", "25")
        }.then { iiDbPlatforms(it) }
    }

    override suspend fun media(candidateId: String, kinds: Set<MediaKind>, square: Boolean): Answer<List<MediaOption>> {
        val platform = candidateId.startsWith(PLATFORM_PREFIX)
        val digits = candidateId.removePrefix(PLATFORM_PREFIX)
        val id = digits.toIntOrNull()?.takeIf { it > 0 && it.toString() == digits }
            ?: return Answer.Failed(ScrapeProblem.NotFound)
        val slots = iiDbSlots(platform, square).filter { it.second in kinds }
        if (slots.isEmpty()) return Answer.Found(emptyList())
        return ask(if (platform) "resolve/platforms" else "assets/parents/$id") {
            if (platform) {
                addQueryParameter("platform_id", id.toString())
                addQueryParameter("artwork", "recommended")
            }
            // Omitting slots would also request non-picture assets.
            addQueryParameter("slots", slots.map { it.first }.distinct().joinToString(","))
            addQueryParameter("candidates_per_slot", "6")
            addQueryParameter("include", "asset_metadata")
        }.then { iiDbPictures(it, id, platform, slots, rules) }
    }

    suspend fun preview(option: MediaOption) = picture(option, option.thumbnail ?: option.address)

    override suspend fun download(option: MediaOption) = picture(option, option.address)

    private suspend fun picture(option: MediaOption, address: String): Answer<ByteArray> {
        if (option.source != source || option.kind !in kinds) return Answer.Failed(ScrapeProblem.WrongAddress)
        val url = rules.iiDbPicture(address) ?: return Answer.Failed(ScrapeProblem.WrongAddress)
        blocker()?.let { return Answer.Failed(it) }
        return http.get(url, "image/webp,image/png,image/jpeg", option.kind.mostBytes).then { bytes ->
            if (shapeOf(bytes)?.isPicture == true) Answer.Found(bytes) else Answer.Failed(ScrapeProblem.BadAnswer)
        }
    }

    private suspend fun ask(path: String, params: HttpUrl.Builder.() -> Unit = {}): Answer<JsonObject> {
        val secret = key() ?: return Answer.Failed(ScrapeProblem.NeedsAccount)
        val url = API.newBuilder().addPathSegments(path).apply(params).build()
        return http.get(url, "application/json", MOST_REPLY, iidbKey = secret).then { content ->
            val reply = replyOf(content) ?: return@then Answer.Failed(ScrapeProblem.BadAnswer)
            Answer.Found(reply)
        }
    }

    companion object {
        const val PLATFORM_PREFIX = "platform:"
        private val API = "https://iidb-api.iisu.network/api/v1/".toHttpUrl()
        private const val MOST_REPLY = 2 * 1024 * 1024
    }
}
