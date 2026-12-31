package dev.cordless.loft.data.scrape

/** Room that pictures take. The [own] ones were chosen by the player and are only cleared when asked for by name. */
data class ArtRoom(val bytes: Long = 0, val files: Int = 0, val ownBytes: Long = 0, val own: Int = 0) {
    /** What goes when nothing is said about the player's own. */
    val clearableBytes get() = bytes - ownBytes
    val clearable get() = files - own

    operator fun plus(media: CachedMedia) = ArtRoom(
        bytes + media.bytes, files + 1, if (media.isPlayers) ownBytes + media.bytes else ownBytes, if (media.isPlayers) own + 1 else own,
    )
}

data class ArtUse(val total: ArtRoom = ArtRoom(), /** The platform with the most first. */ val systems: List<Pair<String, ArtRoom>> = emptyList()) {
    fun of(systemId: String?): ArtRoom = if (systemId == null) total else systems.firstOrNull { it.first == systemId }?.second ?: ArtRoom()
}

fun artUse(media: Collection<CachedMedia>): ArtUse {
    val rooms = mutableMapOf<String, ArtRoom>()
    media.forEach { rooms[it.systemId] = (rooms[it.systemId] ?: ArtRoom()) + it }
    return ArtUse(
        media.fold(ArtRoom()) { room, one -> room + one },
        rooms.toList().sortedWith(compareByDescending<Pair<String, ArtRoom>> { it.second.bytes }.thenBy { it.first }),
    )
}
