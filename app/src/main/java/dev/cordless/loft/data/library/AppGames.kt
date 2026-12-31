package dev.cordless.loft.data.library

import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.data.catalog.NaturalOrder
import dev.cordless.loft.data.catalog.SystemDef

/** An app on this device that is listed as a game of a system, without any file in a folder. */
internal data class AppGame(val systemId: String, val ref: AppRef) {
    /** Never the id of a file: those are only digits and letters up to f. */
    val id get() = APP_ID + gameId(OWN_AUTHORITY, "${ref.packageName}/${ref.activity}", systemId)
}

private const val APP_ID = "app-"

// No provider can be called this, as a colon is not allowed there.
private const val OWN_AUTHORITY = "loft:app"
private const val NO_FOLDER = -1

/** Also true for the id of an app that has been removed since. */
fun isInstalledAppId(gameId: String): Boolean = gameId.startsWith(APP_ID)

/** Such a game has no file, so [LibraryGame.file] only repeats its name. */
val LibraryGame.isInstalledApp: Boolean get() = isInstalledAppId(id)

/**
 * What was scanned and the [apps] together, in the usual order. An app that one of the [named] files already opens is
 * not listed twice: the player's own file wins. Null when nothing was ever scanned and there are no apps either.
 */
internal fun withApps(scanned: GameIndex?, systems: List<SystemDef>, apps: List<AppGame>, named: Collection<AppRef> = emptyList()): GameIndex? {
    val taken = named.mapTo(mutableSetOf()) { it.packageName to it.activity }
    val new = apps.filter { it.ref.packageName to it.ref.activity !in taken }.distinctBy { it.id }.map(::gameOf)
    if (new.isEmpty()) return scanned
    val base = scanned ?: nothingScanned
    val order = systems.withIndex().associate { (place, system) -> system.id to place }
    return base.copy(
        games = (base.games + new).sortedWith(compareBy<LibraryGame> { order[it.systemId] }.thenBy(NaturalOrder) { it.title }.thenBy { it.id }),
    )
}

private fun gameOf(app: AppGame) = LibraryGame(
    id = app.id, systemId = app.systemId, title = app.ref.label,
    file = GameFile("${app.ref.packageName}/${app.ref.activity}", "${app.ref.label}.app", NO_FOLDER, size = -1, modified = -1),
)

private val nothingScanned = GameIndex(
    GameIndex.SCHEMA_VERSION, treeUri = "", folderName = "", scannedAt = 0, isFullScan = true, folders = emptyList(),
    games = emptyList(), unknownFolders = emptyList(), issues = emptyList(), issueCount = 0,
)
