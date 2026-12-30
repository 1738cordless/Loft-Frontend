package dev.cordless.loft.data.scrape

/** Platform artwork never aliases the first game, nor does selecting it start a whole-system run. */
internal data class ArtworkTarget(val systemId: String, val title: String, val gameId: String? = null) {
    val id get() = gameId ?: platformArtId(systemId)
    val platform get() = gameId == null
}

internal fun platformArtId(systemId: String) = "platform-$systemId"

internal val availableArt = listOf(MediaKind.Cover, MediaKind.Icon, MediaKind.Logo, MediaKind.Hero)

internal fun requestedArt(selected: Set<MediaKind>): Set<MediaKind> = availableArt.intersect(selected)
