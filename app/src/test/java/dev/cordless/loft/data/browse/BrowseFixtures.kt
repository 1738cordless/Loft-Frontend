package dev.cordless.loft.data.browse

import dev.cordless.loft.data.library.GameFile
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.LibraryGame

internal fun game(id: String, title: String = id, system: String = "psx", missingParts: Int = 0) =
    LibraryGame(id, system, title, GameFile("doc/$id", "$title.chd", 0, 1, 1), missingParts = missingParts)

internal fun indexOf(games: List<LibraryGame>, scannedAt: Long = 1) =
    GameIndex(GameIndex.SCHEMA_VERSION, "content://tree", "Games", scannedAt, true, emptyList(), games, emptyList(), emptyList(), 0)

internal fun List<LibraryGame>.ids() = map { it.id }
