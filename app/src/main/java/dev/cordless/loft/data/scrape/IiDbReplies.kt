package dev.cordless.loft.data.scrape

import dev.cordless.loft.data.catalog.SystemDef
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlin.math.abs

private val badReply = Answer.Failed(ScrapeProblem.BadAnswer)
private val JsonElement?.label get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.text
private val JsonElement?.id get() = text?.toIntOrNull()?.takeIf { it > 0 }
private val JsonElement?.year get() = id?.takeIf { it in 1900..2199 }
private val JsonElement?.region: Region?
    get() {
        val name = label?.replace(" ", "") ?: return null
        return Region.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }

private val JsonObject.blocked get() = this["artwork_status"].text == "blocked" || this["content_role"].text == "supplemental"

internal fun iiDbGames(reply: JsonObject, query: GameQuery, system: SystemDef?): Answer<List<Candidate>> {
    if (reply.blocked) return Answer.Found(emptyList())
    val match = reply["match"]
    val games = when (match["status"].text) {
        "not_found" -> return Answer.Found(emptyList())
        "matched" -> listOfNotNull(match["parent"]?.candidate(query, system, match["game"], needsChoice = false))
        "needs_choice" -> reply["candidates"].items.mapNotNull { it.candidate(query, system, null, needsChoice = true) }
        else -> return badReply
    }
    return if (games.isEmpty()) badReply else Answer.Found(games.distinctBy { it.id })
}

private fun JsonElement.candidate(query: GameQuery, system: SystemDef?, release: JsonElement?, needsChoice: Boolean): Candidate? {
    val parent = this["id"].id ?: return null
    val name = this["name"].label?.takeIf { it.length <= 500 } ?: return null
    val titles = listOfNotNull(name, release["title"].label?.takeIf { it.length <= 500 }).distinct()
    val year = this["year"].year
    val facts = GameFacts(
        title = name, year = year, developer = this["developer"].label?.take(GameFacts.LONGEST_TEXT),
        publisher = this["publisher"].label?.take(GameFacts.LONGEST_TEXT),
    )
    // A parent's primary platform alone says nothing about its other releases.
    val platform = release["platform_name"].label ?: this["primary_platform"].label?.takeIf { this["extra_platforms"].text == "0" }
    val sameSystem = if (system != null && platform != null) platform.platformKey() in system.artworkNames() else null
    // Loft's judge treats false as a hard veto but still lists those rows for manual selection.
    // Even an exact title isn't an automatic match when iiDB requires a choice.
    val manual = needsChoice || titles.none { titleSimilarity(query.name.title, it) >= SURE_FROM } ||
        (year != null && query.name.year != null && abs(year - query.name.year) > 1)
    return Candidate(
        ArtSource.IiDb, parent.toString(), titles, isSameSystem = if (manual) false else sameSystem,
        year = year, regions = setOfNotNull(release["region"].region), facts = facts,
    )
}

internal fun iiDbPlatforms(reply: JsonObject): Answer<List<Candidate>> {
    val results = reply["results"] as? JsonArray ?: return badReply
    return Answer.Found(results.mapNotNull { row ->
        val id = row["platform_id"].id ?: return@mapNotNull null
        val name = row["name"].label?.takeIf { it.length <= 200 } ?: return@mapNotNull null
        val year = row["release_year"].year
        Candidate(ArtSource.IiDb, "${IiDb.PLATFORM_PREFIX}$id", listOf(name), isSameSystem = null, year = year,
            facts = GameFacts(title = name, year = year))
    }.distinctBy { it.id })
}

/** Explicit slot order also sets preference when two slots fill one role. */
internal fun iiDbSlots(platform: Boolean, square: Boolean) = if (platform) listOf(
    "platform_icon" to MediaKind.Cover, "platform_icon" to MediaKind.Icon,
    "platform_hero" to MediaKind.Hero, "platform_logo" to MediaKind.Logo,
) else listOf(
    "boxart" to MediaKind.Cover, "iisu_boxart" to MediaKind.Cover,
    "icon" to MediaKind.Icon, "background" to MediaKind.Hero, "logo" to MediaKind.Logo, "screenshot" to MediaKind.Screenshot,
).let { if (square) it.filterNot { slot -> slot.second == MediaKind.Cover } + ("icon" to MediaKind.Cover) else it }

internal fun iiDbPictures(
    reply: JsonObject, id: Int, platform: Boolean, slots: List<Pair<String, MediaKind>>, rules: HostRules,
): Answer<List<MediaOption>> {
    val match = reply["match"]
    if (match["status"].text == "not_found" || reply.blocked) return Answer.Found(emptyList())
    val target = match[if (platform) "platform" else "parent"]
    if (match["status"].text != "matched" || target["id"].id != id) return badReply
    when (reply["artwork_status"].text) {
        "empty" -> return Answer.Found(emptyList())
        "available", "partial" -> Unit
        else -> return badReply
    }
    val art = reply["artwork"] as? JsonObject ?: return badReply
    val options = mutableListOf<MediaOption>()
    for ((slot, kind) in slots) {
        var rank = options.count { it.kind == kind }
        for (item in art[slot].items.take(6)) {
            val type = item["type"].label
            if (slot == "background" && type !in setOf("banner", "hero")) continue
            if (slot != "background" && type != slot) continue
            if (item["id"].id == null || item["is_animated"].isYes || (item["duration_ms"].number ?: 0) > 0) continue
            if (item["mime_type"].label?.startsWith("image/") == false) continue
            if ((item["file_size_bytes"].text?.toLongOrNull() ?: 0L) > kind.mostBytes) continue
            val url = rules.iiDbPicture(item["url"].label) ?: continue
            val thumb = rules.iiDbPicture(item["thumbnail_url"].label)
            val size = item["resolution"].label?.let { resolution.matchEntire(it) }?.groupValues
            if (slot == "icon" && kind == MediaKind.Cover && size != null && !fitsSquare(size[1].toInt(), size[2].toInt())) continue
            options += MediaOption(
                ArtSource.IiDb, kind, url.toString(), item["region"].region,
                width = size?.get(1)?.toInt() ?: 0, height = size?.get(2)?.toInt() ?: 0,
                rank = rank++, thumbnail = thumb?.toString(),
            )
        }
    }
    return Answer.Found(options.distinctBy { it.kind to it.address })
}

private val resolution = Regex("""(\d{1,5})\s*[xX×]\s*(\d{1,5})""")

internal fun HostRules.iiDbPicture(address: String?): HttpUrl? = address?.toHttpUrlOrNull()?.takeIf {
    allows(it) && it.host != "iidb-api.iisu.network"
}
