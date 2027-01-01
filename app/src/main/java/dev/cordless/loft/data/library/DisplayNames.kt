package dev.cordless.loft.data.library

import dev.cordless.loft.data.catalog.SystemDef

/** A read-only view for browsing and pins. Always start from the untouched scan, never a previous view. */
internal fun GameIndex.withDisplayNames(names: Map<String, String>, systems: List<SystemDef>): GameIndex {
    if (names.isEmpty()) return this
    val shown = games.map { game ->
        val title = names[game.id]
        if (title.isNullOrBlank() || game.isInstalledApp || title == game.title) game else game.copy(title = title, scannedTitle = game.title)
    }
    if (shown == games) return this
    // Keep the same order and warmed lookup that a newly scanned library promises the UI.
    return copy(games = shown.sortedWith(gameOrder(systems))).also { it.game("") }
}