package dev.cordless.loft.data.scrape

import kotlinx.serialization.Serializable
import kotlin.math.abs

@Serializable
enum class Certainty {
    /** The player picked it, or said there is none. Nothing replaces it but another pick. */
    Player,
    Sure,

    /** Used, but shown to the player for a look. */
    Check,

    /** Nothing was good enough. */
    Unmatched,
}

data class Scored(val candidate: Candidate, val score: Double)

/** [ranked] holds the best first, for the player to pick from. */
data class Verdict(val ranked: List<Scored>, val certainty: Certainty) {
    /** Only what may be used without asking. */
    val chosen: Candidate? get() = ranked.firstOrNull()?.candidate?.takeIf { certainty != Certainty.Unmatched }
}

const val SURE_FROM = 0.9
const val CHECK_FROM = 0.6
private const val UNKNOWN_SYSTEM = 0.95
private const val TIE = 0.02

fun matchScore(query: GameQuery, candidate: Candidate): Double {
    if (candidate.isSameSystem == false) return 0.0
    if (candidate.isByHash) return 1.0
    val wanted = TitleKeys(query.name.title)
    val title = candidate.titles.maxOfOrNull { titleSimilarity(wanted, TitleKeys(it)) } ?: 0.0
    if (title < CHECK_FROM) return title
    var score = if (candidate.isSameSystem == null) title * UNKNOWN_SYSTEM else title
    val year = query.name.year
    if (year != null && candidate.year != null) {
        // A re-release or a late region can be a year off.
        when (abs(year - candidate.year)) {
            0 -> score += 0.03
            1 -> Unit
            else -> score -= 0.12
        }
    }
    val regions = query.name.regions
    if (regions.isNotEmpty() && candidate.regions.isNotEmpty() && Region.World !in regions && Region.World !in candidate.regions) {
        score += if (regions.any { it in candidate.regions }) 0.02 else -0.03
    }
    // A matching year or region may break a tie. It never turns a near miss into a sure one.
    return score.coerceIn(0.0, if (title <= MOST_FOR_NEARLY) MOST_FOR_NEARLY else 1.0)
}

fun judge(query: GameQuery, candidates: List<Candidate>): Verdict {
    val ranked = candidates.map { Scored(it, matchScore(query, it)) }.sortedByDescending { it.score }
    val best = ranked.firstOrNull() ?: return Verdict(emptyList(), Certainty.Unmatched)
    // Two different games with the same name, and nothing here that tells them apart.
    val isTie = ranked.drop(1).any { it.candidate.id != best.candidate.id && best.score - it.score < TIE }
    return Verdict(
        ranked,
        when {
            best.score >= SURE_FROM && !isTie -> Certainty.Sure
            best.score >= CHECK_FROM -> Certainty.Check
            else -> Certainty.Unmatched
        },
    )
}

/** The best one of each kind: right region first, then large enough, then the provider's own order. */
fun bestMedia(options: List<MediaOption>, kinds: Set<MediaKind>, regions: Set<Region>): Map<MediaKind, MediaOption> =
    options.filter { it.kind in kinds }.groupBy { it.kind }.mapValues { (kind, offered) ->
        offered.minWith(
            compareBy<MediaOption> { it.width > 0 && minOf(it.width, it.height) < kind.leastSide }
                .thenBy { regionRank(it.region, regions) }
                .thenBy { it.rank },
        )
    }

private val UsualRegions = listOf(Region.World, Region.Usa, Region.Europe, Region.Japan)

private fun regionRank(region: Region?, wanted: Set<Region>): Int = when (region) {
    null -> 1
    in wanted -> 0
    in UsualRegions -> 2 + UsualRegions.indexOf(region)
    else -> 2 + UsualRegions.size
}
