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
        val year = seconds?.let { Instant.ofEpochSecond(it).atZone(ZoneOffset.UTC).year }
        return Candidate(source, id.toString(), listOf(name), isSameSystem = null, year = year, facts = GameFacts(title = name, year = year))
    }

    override suspend fun media(candidateId: String, kinds: Set<MediaKind>, square: Boolean): Answer<List<MediaOption>> {
        val id = candidateId.toLongOrNull() ?: return Answer.Failed(ScrapeProblem.NotFound)
        val found = mutableListOf<MediaOption>()
        for (kind in this.kinds.filter { it in kinds }) {
            val reply = ask {
                addPathSegment(FOLDERS.getValue(kind)).addPathSegment("game").addPathSegment(id.toString())
                addQueryParameter("types", "static").addQueryParameter("nsfw", "false")
                addQueryParameter("humor", "false").addQueryParameter("epilepsy", "false")
                if (kind == MediaKind.Cover) addQueryParameter("dimensions", if (square) "512x512,1024x1024" else "600x900,660x930,342x482")
                if (kind == MediaKind.Hero) addQueryParameter("dimensions", "3840x1240,1920x620,1600x650")
                if (kind == MediaKind.Icon) addQueryParameter("mimes", "image/png")
            }
            when (reply) {
                is Answer.Found -> {
                    val offered = reply.value.mapIndexedNotNull { place, item -> optionOf(kind, place, item) }
                    // The small ones are only 620 lines high, which a screen has to stretch. The sharp ones go first.
                    found += if (kind != MediaKind.Hero) offered
                        else offered.sortedBy { it.height < SHARP_BACKGROUND }.mapIndexed { place, option -> option.copy(rank = place) }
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
        return MediaOption(source, kind, address.toString(), null, item["width"].number ?: 0, item["height"].number ?: 0, place, preview?.toString())
    }

    /** The pictures are public. The key stays with the API. */
    override suspend fun download(option: MediaOption): Answer<ByteArray> {
        val address = option.address.toHttpUrlOrNull()?.takeIf(rules::allows) ?: return Answer.Failed(ScrapeProblem.WrongAddress)
        if (key() == null) return Answer.Failed(ScrapeProblem.NeedsAccount)
        return http.get(address, "image/webp,image/png,image/jpeg", option.kind.mostBytes)
    }

    private suspend fun ask(address: HttpUrl.Builder.() -> Unit): Answer<List<JsonElement>> {
        val key = key() ?: return Answer.Failed(ScrapeProblem.NeedsAccount)
        return http.get(base.newBuilder().apply(address).build(), "application/json", MOST_REPLY, key).then { content ->
            val reply = replyOf(content)
            val data = reply["data"]
            if (reply["success"] != JsonPrimitive(true) || data !is JsonArray) Answer.Failed(ScrapeProblem.BadAnswer)
            else Answer.Found(data)
        }
    }

    companion object {
        /** Where a player finds their own key, once signed in. */
        const val KEY_PAGE = "https://www.steamgriddb.com/profile/preferences/api"
        private const val MOST_REPLY = 2 * 1024 * 1024
        private val FOLDERS = mapOf(MediaKind.Cover to "grids", MediaKind.Hero to "heroes", MediaKind.Logo to "logos", MediaKind.Icon to "icons")
    }
}