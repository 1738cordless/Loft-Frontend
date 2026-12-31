package dev.cordless.loft.data.library

import dev.cordless.loft.core.storage.TreeDocument
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.catalog.folderKey

/** Folders that only gather system folders. They are looked into, and never listed themselves. */
private val gatherings = hashSetOf(
    "roms", "rom", "games", "game", "myroms", "mygames", "library", "emulation", "retro", "retrogames", "retrogaming",
    "consoles", "console", "handhelds", "handheld", "portables", "computers",
    "nintendo", "sony", "sega", "microsoft", "atari", "snk", "nec", "bandai", "commodore",
)
private val numberedRoms = Regex("roms?[0-9]{1,2}")

/** Folders that are never looked into on the way to a system. All names here are as [folderKey] writes them. */
private val closed = hashSetOf(
    "android", "data", "obb", "emulators", "emulator", "retroarch", "bios", "bioses", "firmware", "firmwares", "keys", "prodkeys", "system",
    "saves", "save", "savedata", "savestates", "savestate", "states", "state", "memcards", "cheats", "cheat", "shaders", "textures", "themes",
    "screenshots", "media", "downloadedmedia", "downloads", "download", "music", "movies", "pictures", "dcim", "documents", "videos",
    "audiobooks", "podcasts", "ringtones", "alarms", "notifications", "recordings", "backup", "backups", "cache", "logs", "temp", "tmp",
    "lost+found", "lostdir", "systemvolumeinformation", "\$recyclebin",
)

/** Folders inside a system that hold what comes with games, and no games. */
private val extras = hashSetOf(
    "bios", "bioses", "firmware", "firmwares", "keys", "prodkeys", "saves", "save", "savedata", "savestates", "savestate", "states", "state",
    "memcards", "cheats", "cheat", "textures", "texturepacks", "shaders", "cache", "shadercache", "update", "updates", "dlc", "dlcs",
    "addcont", "patch", "patches", "media", "downloadedmedia", "images", "videos", "video", "manuals", "manual", "screenshots", "covers",
    "backcovers", "3dboxes", "boxart", "marquees", "titlescreens", "miximages", "fanart", "physicalmedia",
)

internal fun isGathering(folderName: String): Boolean = folderKey(folderName).let { it in gatherings || numberedRoms.matches(it) }

internal fun isClosed(folderName: String): Boolean = folderKey(folderName) in closed

/** Names that belong to a console's own software on any system. */
private val biosNames = hashSetOf(
    "bios", "firmware", "bios7", "bios9", "biosnds7", "biosnds9", "biosdsi7", "biosdsi9", "dsibios7", "dsibios9", "dsifirmware", "dsinand",
    "gbabios", "gbbios", "gbcbios", "sgbbios", "dmgboot", "cgbboot", "boot9", "boot11", "dcboot", "dcflash", "dcnvmem", "disksys",
)
private val biosTag = Regex("""[\[(]bios[\])]""", RegexOption.IGNORE_CASE)
private val biosShape = Regex("""scph[-_ ]?[0-9]{4,5}[a-z]?|syscard[0-9][a-z]?|[a-z0-9_]+_bios""", RegexOption.IGNORE_CASE)

private val updateTag = Regex("""[\[(](?:upd|update)[\])]""", RegexOption.IGNORE_CASE)
private val dlcTag = Regex("""[\[(]dlc[\])]""", RegexOption.IGNORE_CASE)

/** An update or extra content by its number: only a game itself has one that ends in 000. */
internal fun isAddOn(fileName: String): Boolean {
    if ('[' !in fileName && '(' !in fileName) return false
    val ids = titleId.findAll(fileName).map { it.groupValues[1] }.toList()
    val isBase = ids.any { it.endsWith("000") }
    if (ids.isNotEmpty() && !isBase) return true
    val hasUpdate = updateTag.containsMatchIn(fileName)
    val hasDlc = dlcTag.containsMatchIn(fileName)
    // A game that comes in one file with both is still the game.
    return if (hasUpdate && hasDlc) !isBase else hasUpdate || hasDlc
}

/** What counts as a game file in one system. Made once per scan, so nothing is worked out again for every file. */
internal class SystemRules(val system: SystemDef) {
    private val endings = system.extensions.toHashSet()
    private val ownBios = system.biosFiles.toHashSet()

    /** Tracks have other endings than games, so where a list may name them every file is kept. */
    private val keepsAll = ListKind.entries.any { it.ending in endings }

    /** The names on the way to the file that makes a folder one game. */
    val marker: List<String> = system.folderGame?.split('/')?.map(::fold).orEmpty()

    /** Null when the file has no part in any game. */
    fun keep(document: TreeDocument): ScannedFile? {
        val ending = endingOf(document.name)
        val isGame = ending in endings && !isLeftOut(document.name)
        val isBare = system.bareFiles && ending.isEmpty() && isLongNumber(document.name)
        return if (isGame || isBare || keepsAll) ScannedFile(document, ending, isGame, isBare) else null
    }

    fun isLookedInto(folderName: String): Boolean =
        folderKey(folderName) !in extras && !(system.bareFiles && isLeftOutPackage(folderName))

    private fun isLeftOut(fileName: String): Boolean {
        if (system.titleIds && isAddOn(fileName)) return true
        val stem = fileName.substringBeforeLast('.')
        val key = folderKey(stem)
        return key in biosNames || key in ownBios || biosShape.matches(stem) || biosTag.containsMatchIn(stem)
    }
}
