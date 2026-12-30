package dev.cordless.loft.data.scrape

import dev.cordless.loft.core.storage.FolderTree
import dev.cordless.loft.core.storage.StorageException
import dev.cordless.loft.core.storage.StorageProblem
import dev.cordless.loft.core.storage.TreeDocument
import dev.cordless.loft.data.catalog.SystemDef
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.LibraryGame
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.Locale

/** A file the player already has that belongs to a game. [isSure] is false when only the cleaned names agree. */
data class FoundArt(val gameId: String, val systemId: String, val kind: MediaKind, val file: TreeDocument, val isSure: Boolean)

data class FoundCollection(
    val art: List<FoundArt>,
    val facts: Map<String, GameFacts>,
    /** Files in a folder for media that belong to no game in the library. */
    val unmatched: Int,
    /** Entries that point outside the picked folder or to a file that is not there. */
    val refusedPaths: Int,
    val unreadableLists: Int,
    /** False when a folder could not be opened or there was more than Loft reads. */
    val isWhole: Boolean,
)

/**
 * Looks for art in a folder the player picked: a gamelist.xml with the files it names, and folders called
 * covers, screenshots and so on inside a folder named after a system. Uses no network and changes nothing.
 */
class ArtFinder(private val tree: FolderTree, systems: List<SystemDef>) {
    private val systemOfFolder = systems.flatMap { system -> (system.folders + system.id).map { it.lowercase(Locale.ROOT) to system.id } }.toMap()

    private class Place(val folder: TreeDocument, val path: List<String>)
    private class MediaFile(val path: List<String>, val document: TreeDocument)

    suspend fun find(library: GameIndex): FoundCollection {
        val files = mutableListOf<MediaFile>()
        val lists = mutableListOf<MediaFile>()
        val isWhole = walk(files, lists)
        // Everything that can be opened is in here, so a path from a file can never lead anywhere else.
        val byPath = files.associateBy { it.path.joinToString("/").lowercase(Locale.ROOT) }
        val names = LibraryNames(library)
        val art = linkedMapOf<Pair<String, MediaKind>, FoundArt>()
        val facts = mutableMapOf<String, GameFacts>()
        var refused = 0
        var unreadable = 0
        var unmatched = 0

        fun add(game: LibraryGame, kind: MediaKind, file: TreeDocument, isSure: Boolean) {
            val key = game.id to kind
            val known = art[key]
            if (known == null || (isSure && !known.isSure)) art[key] = FoundArt(game.id, game.systemId, kind, file, isSure)
        }

        // Folders say exactly what a file is, so they go before a gamelist.xml.
        for (file in files) {
            currentCoroutineContext().ensureActive()
            val home = homeOf(file.path) ?: continue
            if (!fits(home.kind, file.document.name)) continue
            val match = names.find(home.systemId, home.inner.dropLast(1), fileStem(file.document.name), hasEnding = false)
            if (match == null) unmatched++ else add(match.game, home.kind, file.document, match.isSure)
        }
        for (list in lists) {
            currentCoroutineContext().ensureActive()
            val folder = list.path.dropLast(1)
            val systemId = folder.asReversed().firstNotNullOfOrNull { systemOfFolder[it.lowercase(Locale.ROOT)] } ?: continue
            val entries = read(list.document)?.let(::parseGameList)
            if (entries == null) {
                unreadable++
                continue
            }
            for (entry in entries.entries) {
                val inner = resolve(emptyList(), entry.path, mayBeAbsolute = true) ?: continue
                val match = names.find(systemId, inner.dropLast(1), inner.last(), hasEnding = true) ?: continue
                if (!entry.facts.isEmpty) facts[match.game.id] = facts[match.game.id]?.filledFrom(entry.facts) ?: entry.facts
                for ((kind, address) in entry.media) {
                    val path = resolve(folder, address, mayBeAbsolute = false)
                    val file = path?.let { byPath[it.joinToString("/").lowercase(Locale.ROOT)] }
                    if (file == null || !fits(kind, file.document.name)) refused++ else add(match.game, kind, file.document, match.isSure)
                }
            }
        }
        return FoundCollection(art.values.toList(), facts, unmatched, refused, unreadable, isWhole)
    }

    private suspend fun read(file: TreeDocument): ByteArray? = try {
        tree.read(file.id, MOST_GAME_LIST_BYTES)
    } catch (e: StorageException) {
        if (e.problem == StorageProblem.AccessLost) throw e
        null
    }

    private suspend fun walk(files: MutableList<MediaFile>, lists: MutableList<MediaFile>): Boolean {
        val root = tree.root()
        val waiting = ArrayDeque(listOf(Place(root, listOf(root.name))))
        val seen = hashSetOf(root.id)
        var isWhole = true
        while (waiting.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val place = waiting.removeFirst()
            try {
                tree.list(place.folder.id) { document ->
                    val path = place.path + document.name
                    when {
                        document.isFolder ->
                            if (path.size > MOST_LEVELS) isWhole = false else if (seen.add(document.id)) waiting += Place(document, path)
                        document.name.equals("gamelist.xml", ignoreCase = true) -> lists += MediaFile(path, document)
                        endingOf(document.name) !in MediaEndings -> Unit
                        files.size >= MOST_FILES -> isWhole = false
                        else -> files += MediaFile(path, document)
                    }
                }
            } catch (e: StorageException) {
                if (place.folder === root || e.problem == StorageProblem.AccessLost) throw e
                isWhole = false
            }
        }
        return isWhole
    }

    private class Home(val systemId: String, val kind: MediaKind, val inner: List<String>)

    /** Both "system/covers/Game.png" and "covers/system/Game.png" are in use. What follows is the game's own folder. */
    private fun homeOf(path: List<String>): Home? {
        val folders = path.dropLast(1).map { it.lowercase(Locale.ROOT) }
        val kindAt = folders.indexOfFirst { it in KindFolders }.takeIf { it >= 0 } ?: return null
        val systemAt = folders.indices.lastOrNull { it < kindAt && folders[it] in systemOfFolder }
            ?: (kindAt + 1).takeIf { it < folders.size && folders[it] in systemOfFolder } ?: return null
        return Home(systemOfFolder.getValue(folders[systemAt]), KindFolders.getValue(folders[kindAt]), path.drop(maxOf(kindAt, systemAt) + 1))
    }

    private companion object {
        const val MOST_LEVELS = 12
        const val MOST_FILES = 200_000

        val KindFolders = buildMap {
            fun put(kind: MediaKind, vararg names: String) = names.forEach { put(it, kind) }
            put(MediaKind.Cover, "covers", "cover", "box2dfront", "boxart", "boxfront", "named_boxarts")
            put(MediaKind.Icon, "icons", "icon")
            put(MediaKind.BackCover, "backcovers", "box2dback", "boxback")
            put(MediaKind.Box3d, "3dboxes", "box3d", "3dbox")
            put(MediaKind.Screenshot, "screenshots", "screenshot", "snaps", "named_snaps")
            put(MediaKind.TitleScreen, "titlescreens", "titlescreen", "screenshottitle", "named_titles")
            put(MediaKind.Logo, "marquees", "marquee", "wheel", "wheels", "logos")
            put(MediaKind.Hero, "fanart", "fanarts")
            put(MediaKind.Video, "videos", "video")
            put(MediaKind.Manual, "manuals", "manual")
        }
        val PictureEndings = setOf("png", "jpg", "jpeg", "webp", "gif")
        val VideoEndings = setOf("mp4", "webm", "m4v")
        val MediaEndings = PictureEndings + VideoEndings + "pdf"

        fun endingOf(name: String) = name.substringAfterLast('.', "").lowercase(Locale.ROOT)

        fun fits(kind: MediaKind, name: String) = endingOf(name) in when (kind) {
            MediaKind.Video -> VideoEndings
            MediaKind.Manual -> setOf("pdf")
            else -> PictureEndings
        }
    }
}

/**
 * The folders and name [address] stands for, seen from [from], or null when it leaves the picked folder.
 * [from] starts with the picked folder itself. A game's own path is only compared, so it may be absolute.
 */
internal fun resolve(from: List<String>, address: String, mayBeAbsolute: Boolean): List<String>? {
    val clean = address.replace('\\', '/')
    val isAbsolute = clean.startsWith("/") || clean.startsWith("~") || clean.startsWith("%") || Regex("^[A-Za-z][A-Za-z0-9+.-]*:").containsMatchIn(clean)
    if ((isAbsolute && !mayBeAbsolute) || '\u0000' in clean) return null
    val path = from.toMutableList()
    for (part in clean.split('/')) {
        when (part) {
            "", ".", "~" -> Unit
            // The first name is the picked folder. Going above it is where the player's permission ends.
            ".." -> if (path.size <= 1) return null else path.removeAt(path.lastIndex)
            else -> path += part
        }
    }
    return path.takeIf { it.isNotEmpty() }
}

/** Finds the game a file name belongs to. */
internal class LibraryNames(library: GameIndex) {
    class Match(val game: LibraryGame, val isSure: Boolean)
    private class Named(val game: LibraryGame, val folders: List<String>)

    private val byName = HashMap<String, MutableList<Named>>()
    private val byStem = HashMap<String, MutableList<Named>>()
    private val byTitle = HashMap<String, MutableList<Named>>()

    init {
        for (game in library.games) {
            for (file in listOf(game.file) + game.parts) {
                val named = Named(game, foldersOf(library, file.folder))
                add(byName, key(game.systemId, file.name), named)
                add(byStem, key(game.systemId, fileStem(file.name)), named)
            }
            add(byTitle, titleKeyOf(game.systemId, game.title), Named(game, emptyList()))
        }
    }

    fun find(systemId: String, folders: List<String>, name: String, hasEnding: Boolean): Match? {
        val exact = (if (hasEnding) byName else byStem)[key(systemId, name)]
        if (exact != null) return pick(exact, folders.map { it.lowercase(Locale.ROOT) })?.let { Match(it, true) }
        // The player may have renamed the game or its art since. Two games that could be meant are no match.
        val title = if (hasEnding) fileStem(name) else name
        return byTitle[titleKeyOf(systemId, title)]?.map { it.game }?.distinct()?.singleOrNull()?.let { Match(it, false) }
    }

    private fun pick(found: List<Named>, folders: List<String>): LibraryGame? {
        found.map { it.game }.distinct().singleOrNull()?.let { return it }
        return (folders.size downTo 1).firstNotNullOfOrNull { count ->
            found.filter { it.folders.takeLast(count) == folders.takeLast(count) }.map { it.game }.distinct().singleOrNull()
        }
    }

    private fun foldersOf(library: GameIndex, folder: Int): List<String> =
        generateSequence(library.folders.getOrNull(folder)) { it.parent?.let(library.folders::getOrNull) }
            .take(MOST_PARENTS).map { it.name.lowercase(Locale.ROOT) }.toList().asReversed()

    private fun add(map: HashMap<String, MutableList<Named>>, key: String, named: Named) {
        map.getOrPut(key) { mutableListOf() } += named
    }

    private fun key(systemId: String, name: String) = "$systemId/${name.lowercase(Locale.ROOT)}"

    private fun titleKeyOf(systemId: String, title: String): String {
        val name = cleanName(title)
        val key = titleKey(name.title)
        return "$systemId/${key.joined}/${key.numbers}/${name.disc ?: 0}"
    }

    private companion object {
        const val MOST_PARENTS = 32
    }
}
