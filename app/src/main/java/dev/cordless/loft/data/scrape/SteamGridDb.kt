package dev.cordless.loft.data.scrape

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.Instant
import java.time.ZoneOffset

/**
 * SteamGridDB's public API, version 2, with the player's own key. It knows no systems, so its matches can
 * only go by title and year.
 */
class SteamGridDb(
    private val http: ScrapeHttp,
    private val rules: HostRules,
    private val accounts: ScrapeAccounts,
    private val base: HttpUrl = "https://www.steamgriddb.com/api/v2/".toHttpUrl(),
) : ArtProvider {
    override val source = ArtSource.SteamGridDb
    override val kinds = setOf(MediaKind.Cover, MediaKind.Hero, MediaKind.Logo, MediaKind.Icon)

    override suspend fun blocker(): ScrapeProblem? = if (key() == null) ScrapeProblem.NeedsAccount else null

    private suspend fun key() = accounts.steamGridDbKey()?.takeUnless { it.isBlank }

    /** Asks one small question with the saved key, for "Check key". Null when it works. The art search has to be on. */
    suspend fun checkKey(): ScrapeProblem? {
        val reply = ask { addPathSegments("search/autocomplete").addPathSegment("Tetris") }
        return (reply as? Answer.Failed)?.problem
    }

    override suspend fun search(query: GameQuery): Answer<List<Candidate>> =
        when (val reply = ask { addPathSegments("search/autocomplete").addPathSegment(query.name.title) }) {
            is Answer.Found -> Answer.Found(reply.value.mapNotNull(::candidateOf))
            is Answer.Failed -> if (reply.problem == ScrapeProblem.NotFound) Answer.Found(emptyList()) else reply
        }

    private fun candidateOf(item: JsonElement): Candidate? {
        val id = item["id"].number ?: return null
        val name = item["name"].text ?: return null
        val seconds = item["release_date"].text?.toLongOrNull()?.takeIf { it > 0 && it < 10_000_000_000 }
        val date = seconds?.let { Instant.ofEpochSecond(it).atZone(ZoneOffset.UTC).toLocalDate() }
        val facts = GameFacts(title = name, year = date?.year, releaseDate = date?.toString())
        return Candidate(source, id.toString(), listOf(name), isSameSystem = null, year = date?.year, facts = facts)
    }

    override suspend fun media(candidateId: String, kinds: Set<MediaKind>, square: Boolean): Answer<List<MediaOption>> {
        val id = candidateId.toLongOrNull() ?: return Answer.Failed(ScrapeProblem.NotFound)
        val found = mutableListOf<MediaOption>()
        for (kind in this.kinds.filter { it in kinds }) {
            val reply = ask(allPages = kind == MediaKind.Hero) {
                addPathSegment(FOLDERS.getValue(kind)).addPathSegment("game").addPathSegment(id.toString())
                addQueryParameter("types", "static").addQueryParameter("nsfw", "false")
                addQueryParameter("humor", "false").addQueryParameter("epilepsy", "false")
                if (kind == MediaKind.Cover) addQueryParameter("dimensions", if (square) "512x512,1024x1024" else "600x900,660x930,342x482")
                if (kind == MediaKind.Icon) addQueryParameter("mimes", "image/png")
            }
            when (reply) {
                is Answer.Found -> {
                    val offered = reply.value.mapIndexedNotNull { place, item -> optionOf(kind, place, item) }
                    // Keep all choices. Provider order breaks ties between equally large originals.
                    found += if (kind != MediaKind.Hero) offered
                        else offered.sortedByDescending { cropLines(it.width, it.height) }
                            .mapIndexed { place, option -> option.copy(rank = place) }
                }
                is Answer.Failed -> if (reply.problem != ScrapeProblem.NotFound) return reply
            }
        }
        return Answer.Found(found)
    }

    private fun optionOf(kind: MediaKind, place: Int, item: JsonElement): MediaOption? {
        if (item["nsfw"].isYes || item["humor"].isYes || item["epilepsy"].isYes) return null
        val preview = item["thumb"].text?.toHttpUrlOrNull()?.takeIf(rules::allows)
        val address = item["url"].text?.toHttpUrlOrNull()?.takeIf(rules::allows) ?: return null
        if (kind == MediaKind.Hero && address == preview) return null
        return MediaOption(source, kind, address.toString(), null, item["width"].number ?: 0, item["height"].number ?: 0, place, preview?.toString())
    }

    /** Only previews and visual comparisons may use the thumbnail. */
    internal suspend fun preview(option: MediaOption): Answer<ByteArray> =
        option.thumbnail?.let { picture(it, option.kind) } ?: download(option)

    override suspend fun download(option: MediaOption): Answer<ByteArray> {
        if (option.kind != MediaKind.Hero) return picture(option.address, option.kind)
        if (option.address == option.thumbnail) return Answer.Failed(ScrapeProblem.WrongAddress)
        return picture(option.address, option.kind).then { bytes ->
            val shape = shapeOf(bytes)
            if (shape == null || !shape.isPicture || shape.width < option.width || shape.height < option.height)
                Answer.Failed(ScrapeProblem.BadAnswer)
            else Answer.Found(bytes)
        }
    }

    /** The pictures are public. The key stays with the API. */
    private suspend fun picture(url: String, kind: MediaKind): Answer<ByteArray> {
        val address = url.toHttpUrlOrNull()?.takeIf(rules::allows) ?: return Answer.Failed(ScrapeProblem.WrongAddress)
        if (key() == null) return Answer.Failed(ScrapeProblem.NeedsAccount)
        return http.get(address, "image/webp,image/png,image/jpeg", kind.mostBytes)
    }

    private suspend fun ask(allPages: Boolean = false, address: HttpUrl.Builder.() -> Unit): Answer<List<JsonElement>> {
        val key = key() ?: return Answer.Failed(ScrapeProblem.NeedsAccount)
        val url = base.newBuilder().apply(address).build()
        val items = mutableListOf<JsonElement>()
        var page = 0
        var remaining = MOST_REPLY
        while (true) {
            val next = if (page == 0) url else url.newBuilder().addQueryParameter("page", page.toString()).build()
            val content = when (val result = http.get(next, "application/json", remaining, key)) {
                is Answer.Failed -> return result
                is Answer.Found -> result.value
            }
            val reply = replyOf(content)
            val data = reply["data"]
            if (reply["success"] != JsonPrimitive(true) || data !is JsonArray) return Answer.Failed(ScrapeProblem.BadAnswer)
            items.addAll(data)
            val total = reply["total"].number ?: break
            if (!allPages || data.isEmpty() || items.size >= total || reply["page"].number != page) break
            // Keep the original reply budget across pages, even for a broken total.
            remaining -= content.size
            if (remaining <= 0) return Answer.Failed(ScrapeProblem.TooLarge)
            page++
        }
        return Answer.Found(items)
    }

    companion object {
        /** Where a player finds their own key, once signed in. */
        const val KEY_PAGE = "https://www.steamgriddb.com/profile/preferences/api"
        private const val MOST_REPLY = 2 * 1024 * 1024
        private val FOLDERS = mapOf(MediaKind.Cover to "grids", MediaKind.Hero to "heroes", MediaKind.Logo to "logos", MediaKind.Icon to "icons")
    }
}