package dev.cordless.loft.data.browse

import dev.cordless.loft.data.play.PlayHistory
import kotlin.random.Random

/**
 * One of [games], by chance. Ones that were never played, or not for long, come up more often. What was [shown] just
 * now does not come again before everything else had its turn. Null only when there is nothing to pick from.
 */
fun surprise(games: List<String>, plays: PlayHistory, shown: Collection<String>, now: Long, random: Random = Random.Default): String? {
    val just = shown.toSet()
    val left = games.filter { it !in just }.ifEmpty { games.filter { it != shown.lastOrNull() } }.ifEmpty { games }
    if (left.isEmpty()) return null
    val chances = left.map { chanceOf(it, plays, now) }
    var at = random.nextInt(chances.sum())
    chances.forEachIndexed { place, chance ->
        at -= chance
        if (at < 0) return left[place]
    }
    return left.last()
}

private fun chanceOf(gameId: String, plays: PlayHistory, now: Long): Int {
    val play = plays.of(gameId)
    if (play.times == 0) return 6
    val days = (now - play.lastPlayedBy(now)) / DAY
    return when {
        days >= 60 -> 6
        days >= 14 -> 4
        days >= 3 -> 2
        else -> 1
    }
}

private const val DAY = 86_400_000L
