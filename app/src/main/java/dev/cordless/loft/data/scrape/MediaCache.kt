package dev.cordless.loft.data.scrape

import dev.cordless.loft.core.settings.LoftJson
import dev.cordless.loft.core.storage.replaceFile
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.CoroutineContext

@Serializable
data class CachedMedia(
    val gameId: String,
    val systemId: String,
    val kind: MediaKind,
    /** Seen from the cache's own folder. */
    val path: String,
    val bytes: Long,
    val width: Int = 0,
    val height: Int = 0,
    val source: ArtSource = ArtSource.Unknown,
    val addedAt: Long = 0,
    val usedAt: Long = 0,
    /** Smaller than looks good. Kept only when the player's own files have nothing better. */
    val isLowQuality: Boolean = false,
    /** The average colour as 0xRRGGBB, and how bright the picture is from 0 to 1. Null when not measured. */
    val colour: Int? = null,
    val brightness: Float? = null,
    /** Which part of it shows where it is cut to fit. */
    val framing: Framing = Framing(),
    /** Kept as it came, or as close to that as can be. False for backgrounds that an earlier Loft made smaller. */
    val isFine: Boolean = false,
    val checkedHero: Boolean = false,
) {
    val isPlayers get() = source == ArtSource.Player
}

// Old versions marked even a small download fine. A full-bleed crop needs vertical pixels too.
internal val CachedMedia.needsHeroCheck: Boolean get() = kind == MediaKind.Hero &&
    source != ArtSource.Folder && !checkedHero && (!isFine || height < 1080 || width < 1920)

data class MediaKey(val gameId: String, val kind: MediaKind)

sealed interface PutResult {
    /** [removed] had to make room. */
    data class Stored(val media: CachedMedia, val removed: List<CachedMedia>) : PutResult

    /** There is a picture the player chose, and only the player replaces that. */
    data object KeptPlayers : PutResult
    data object NotMedia : PutResult
    data object TooSmall : PutResult
    data object NoSpace : PutResult
}

/** A picture made to fit. */
class ConvertedPicture(
    val webp: ByteArray, val width: Int, val height: Int, val colour: Int? = null, val brightness: Float? = null,
    val format: MediaFormat = MediaFormat.WebP,
)

interface PictureConverter {
    /** Null when it can't be decoded. Never makes a picture larger than it was. */
    fun convert(content: ByteArray, shape: MediaShape, longestSide: Int): ConvertedPicture?

    /** The same for a picture that fills a whole screen: nothing is lost that does not have to be. */
    fun keep(content: ByteArray, shape: MediaShape, longestSide: Int): ConvertedPicture? = convert(content, shape, longestSide)
}

/**
 * Loft's own copies of game art: one file for each game and kind. Looking something up only reads memory, so
 * the screen can ask at any time. Everything else belongs on [io] and waits its turn.
 */
class MediaCache(
    private val folder: File,
    private val converter: PictureConverter,
    private val io: CoroutineContext,
    private val mostBytes: () -> Long,
    private val now: () -> Long = System::currentTimeMillis,
) {
    @Serializable
    private data class SavedIndex(val schemaVersion: Int, val media: List<CachedMedia>)

    private val turn = Mutex()
    private val current = MutableStateFlow<Map<MediaKey, CachedMedia>>(emptyMap())
    private val used = ConcurrentHashMap<MediaKey, Long>()
    private val opacity = Collections.synchronizedMap(object : LinkedHashMap<Pair<String, Long>, Boolean>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, Long>, Boolean>) = size > 64
    })
    private var unsaved = 0

    /** Changes whenever art comes or goes. Empty until [load] is done. */
    val state: StateFlow<Map<MediaKey, CachedMedia>> = current.asStateFlow()

    fun find(gameId: String, kind: MediaKind): CachedMedia? = current.value[MediaKey(gameId, kind)]

    /** Unlike a display read, an editor must see any crop already submitted by Back. */
    internal suspend fun forEditing(gameId: String, kind: MediaKind) = turn.withLock { find(gameId, kind) }

    /** The address of the file, without checking the disk. */
    fun fileOf(media: CachedMedia): File = folder.resolve(media.path)

    /** Both displays can revisit the same hero. Never reopen it on a warm hit or hold the map lock during IO. */
    internal suspend fun isSolid(media: CachedMedia): Boolean {
        val version = media.path to media.addedAt
        opacity[version]?.let { return it }
        return withContext(io) {
            opacity[version]?.let { return@withContext it }
            try {
                val header = ByteArray(32)
                fileOf(media).inputStream().use { input ->
                    if (input.read(header) != header.size) return@withContext false
                }
                isSolidPicture(header).also { opacity[version] = it }
            } catch (_: IOException) {
                false
            }
        }
    }

    /** Call it when a picture is shown, so it is not the first to go when space runs out. */
    fun markUsed(gameId: String, kind: MediaKind) {
        used[MediaKey(gameId, kind)] = now()
    }

    /** Shows another part of a picture at once. It is kept with the next [flush]. */
    suspend fun frame(gameId: String, kind: MediaKind, framing: Framing, expected: CachedMedia? = null) = change {
        val key = MediaKey(gameId, kind)
        current.value[key]?.let {
            // The quality checker can update flags without changing the underlying file.
            if (expected == null || (it.path == expected.path && it.addedAt == expected.addedAt && it.framing == expected.framing)) {
                current.value += key to it.copy(framing = framing)
            }
        }
    }

    /** A picture that was looked for again and is as good as it gets, so nobody has to look a second time. */
    suspend fun settle(expected: CachedMedia) = change {
        val key = MediaKey(expected.gameId, expected.kind)
        if (current.value[key] == expected) {
            current.value += key to expected.copy(isFine = true, checkedHero = true)
            unsaved++
        }
    }

    fun sizeOfSystems(): Map<String, Long> =
        current.value.values.groupBy { it.systemId }.mapValues { (_, media) -> media.sumOf { it.bytes } }

    /**
     * The files are the truth and the index only knows more about them. After a crash, files it missed are
     * taken in again, and [PLAYERS] in the name still says which ones the player picked.
     */
    suspend fun load() = change {
        val saved = readIndex().associateBy { it.path }
        val found = mutableMapOf<MediaKey, CachedMedia>()
        folder.listFiles().orEmpty().filter { it.isDirectory && isSafe(it.name) }.forEach { system ->
            for (kind in MediaKind.entries) system.resolve(kind.folder).listFiles().orEmpty().forEach { file ->
                val path = "${system.name}/${kind.folder}/${file.name}"
                val media = saved[path]?.takeIf { it.bytes == file.length() } ?: adopted(file, path, system.name, kind)
                if (media == null) {
                    file.delete()
                } else {
                    val key = MediaKey(media.gameId, kind)
                    val known = found[key]
                    if (known == null || (media.isPlayers && !known.isPlayers)) {
                        known?.let { fileOf(it).delete() }
                        found[key] = media
                    } else {
                        file.delete()
                    }
                }
            }
        }
        current.value = found
    }

    private fun readIndex(): List<CachedMedia> = try {
        val index = LoftJson.decodeFromString(SavedIndex.serializer(), indexFile.readText())
        if (index.schemaVersion == SCHEMA_VERSION) index.media else emptyList()
    } catch (_: IOException) {
        emptyList()
    } catch (_: IllegalArgumentException) {
        emptyList()
    }

    private fun adopted(file: File, path: String, systemId: String, kind: MediaKind): CachedMedia? {
        val (gameId, players) = FileName.matchEntire(file.name)?.destructured ?: return null
        if (file.length() !in 1..kind.mostBytes) return null
        val head = try {
            file.inputStream().use { input -> ByteArray(HEAD).let { it.copyOf(maxOf(0, input.read(it))) } }
        } catch (_: IOException) {
            return null
        }
        val shape = shapeOf(head) ?: return null
        val source = if (players.isEmpty()) ArtSource.Unknown else ArtSource.Player
        return CachedMedia(gameId, systemId, kind, path, file.length(), shape.width, shape.height, source, file.lastModified(), file.lastModified())
    }

    /** Checks, converts and stores [content]. A picture the player chose goes with [ArtSource.Player]. */
    suspend fun put(gameId: String, systemId: String, kind: MediaKind, content: ByteArray, source: ArtSource, repairing: CachedMedia? = null, upgradeOnly: Boolean = false): PutResult = change {
        require(isSafe(gameId) && isSafe(systemId)) { "Not an id" }
        val key = MediaKey(gameId, kind)
        val before = current.value[key]
        // A slow repair must not overwrite a new selection or a framing edit.
        if (repairing != null && before != repairing) return@change PutResult.KeptPlayers
        if (before?.isPlayers == true && source != ArtSource.Player) return@change PutResult.KeptPlayers
        if (content.size > kind.mostBytes) return@change PutResult.NotMedia
        val shape = shapeOf(content)?.takeIf { fits(kind, it.format) } ?: return@change PutResult.NotMedia
        val isSmall = kind.isPicture && minOf(shape.width, shape.height) < kind.leastSide
        if (isSmall && source in DOWNLOADS) return@change PutResult.TooSmall

        val picture = if (!kind.isPicture) null else {
            val side = kind.longestSide
            val background = kind == MediaKind.Hero || kind == MediaKind.Screenshot
            (if (background) converter.keep(content, shape, side) else converter.convert(content, shape, side)) ?: return@change PutResult.NotMedia
        }
        if (kind == MediaKind.Hero && before != null && picture != null && (upgradeOnly || repairing != null)) {
            val retained = cropLines(picture.width, picture.height)
            val previous = cropLines(before.width, before.height)
            if (retained < previous || (upgradeOnly && retained == previous)) return@change PutResult.TooSmall
        }
        val bytes = picture?.webp ?: content
        val name = gameId + (if (source == ArtSource.Player) PLAYERS else "") + "." + (picture?.format ?: shape.format).ending
        val path = "$systemId/${kind.folder}/$name"
        try {
            replaceFile(folder.resolve(path)) { it.write(bytes) }
        } catch (_: IOException) {
            return@change PutResult.NoSpace
        }
        if (before != null && before.path != path) fileOf(before).delete()
        val time = now()
        val media = CachedMedia(
            gameId, systemId, kind, path, bytes.size.toLong(), picture?.width ?: 0, picture?.height ?: 0, source, time, time,
            isSmall, picture?.colour, picture?.brightness, framing = repairing?.framing ?: Framing(),
            isFine = true, checkedHero = repairing != null,
        )
        if (kind == MediaKind.Hero || kind == MediaKind.Screenshot) opacity[path to time] = isSolidPicture(bytes)
        used.remove(key)
        current.value += key to media
        val removed = makeRoom(key)
        unsaved++
        if (unsaved >= SAVE_EVERY || source == ArtSource.Player) save()
        PutResult.Stored(media, removed)
    }

    /** The longest unused goes first. The player's own pictures and the one that was just stored stay. */
    private fun makeRoom(keep: MediaKey): List<CachedMedia> {
        var size = current.value.values.sumOf { it.bytes }
        val limit = mostBytes()
        if (size <= limit) return emptyList()
        val removed = current.value.values.filter { !it.isPlayers && it.key != keep }.sortedBy { lastUse(it) }.takeWhile { media ->
            (size > limit).also { if (it) size -= media.bytes }
        }
        remove(removed)
        return removed
    }

    /** Applies the size limit, for when the player makes it smaller. */
    suspend fun trim() = change {
        makeRoom(MediaKey("", MediaKind.Cover))
        save()
    }

    /** Removes the art of one system, or of all. The player's own pictures only go when [withPlayers] is asked for. */
    suspend fun clear(systemId: String? = null, withPlayers: Boolean = false) = change {
        remove(current.value.values.filter { (systemId == null || it.systemId == systemId) && (withPlayers || !it.isPlayers) })
        save()
    }

    /** Follows files that got another name or place, by [moves] from old id to new id. A picture the player chose wins. */
    suspend fun moved(moves: Map<String, String>) = change {
        val leaving = current.value.values.filter { it.gameId in moves }
        if (leaving.isEmpty()) return@change
        for (media in leaving) {
            val id = moves.getValue(media.gameId)
            if (!isSafe(id)) continue
            val there = current.value[MediaKey(id, media.kind)]
            if (there != null && (there.isPlayers || !media.isPlayers)) {
                remove(listOf(media))
                continue
            }
            val path = media.path.substringBeforeLast('/') + "/" + id + media.path.substringAfterLast('/').removePrefix(media.gameId)
            try {
                Files.move(fileOf(media).toPath(), folder.resolve(path).toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (_: IOException) {
                continue
            }
            if (there != null && there.path != path) fileOf(there).delete()
            val next = media.copy(gameId = id, path = path, usedAt = lastUse(media))
            used.remove(media.key)
            current.value = current.value - media.key + (next.key to next)
        }
        save()
    }

    suspend fun remove(gameId: String, kind: MediaKind) = change {
        remove(listOfNotNull(current.value[MediaKey(gameId, kind)]))
        save()
    }

    /** Writes down what is only in memory yet. Losing it costs nothing but knowing where a picture came from. */
    suspend fun flush() = change { save() }

    private fun remove(media: List<CachedMedia>) {
        if (media.isEmpty()) return
        current.value -= media.map { it.key }.toSet()
        media.forEach { fileOf(it).delete(); used.remove(it.key) }
    }

    private fun save() {
        val media = current.value.values.map { it.copy(usedAt = lastUse(it)) }
        try {
            replaceFile(indexFile) { it.write(LoftJson.encodeToString(SavedIndex.serializer(), SavedIndex(SCHEMA_VERSION, media)).encodeToByteArray()) }
            unsaved = 0
        } catch (_: IOException) {
            // The next save tries again, and load() can do without it.
        }
    }

    // Stopping half way would leave a file the index does not know.
    private suspend fun <T> change(block: () -> T): T = turn.withLock { withContext(io + NonCancellable) { block() } }

    private fun lastUse(media: CachedMedia) = maxOf(media.usedAt, used[media.key] ?: 0)
    private val CachedMedia.key get() = MediaKey(gameId, kind)
    private val indexFile get() = folder.resolve("index.json")

    private companion object {
        const val SCHEMA_VERSION = 1
        const val SAVE_EVERY = 50
        const val HEAD = 256 * 1024
        const val PLAYERS = ".own"
        val FileName = Regex("""([a-z0-9-]+)((?:\.own)?)\.[a-z0-9]+""")
        val DOWNLOADS = setOf(ArtSource.SteamGridDb, ArtSource.ScreenScraper, ArtSource.IiDb)

        /** Ids become file names, so nothing that could be a path may pass. */
        fun isSafe(id: String) = id.length in 1..64 && id.all { it in 'a'..'z' || it in '0'..'9' || it == '-' }

        fun fits(kind: MediaKind, format: MediaFormat) = when (kind) {
            MediaKind.Video -> format == MediaFormat.Mp4 || format == MediaFormat.WebM
            MediaKind.Manual -> format == MediaFormat.Pdf
            else -> format <= MediaFormat.Gif
        }
    }
}
