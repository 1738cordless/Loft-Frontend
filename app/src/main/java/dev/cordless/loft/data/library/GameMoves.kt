package dev.cordless.loft.data.library

/**
 * Which games of [after] are games of [before] whose file got another name or place: old id to new id. The id
 * comes from where a file is, so without this a renamed game would lose its favourite, play time and art.
 *
 * Only what can be told apart for certain counts. Being wrong would hand one game's history to another.
 */
internal fun movedGames(before: GameIndex?, after: GameIndex): Map<String, String> {
    if (before == null) return emptyMap()
    val gone = before.games.filter { after.game(it.id) == null }.toMutableList()
    val new = after.games.filter { before.game(it.id) == null }.toMutableList()
    if (gone.isEmpty() || new.isEmpty()) return emptyMap()
    val moves = mutableMapOf<String, String>()

    // Discs that got a playlist are now part of it. When a playlist goes, its first disc stands for the set.
    val sets = new.flatMap { set -> set.parts.map { (set.systemId to it.documentId) to set.id } }.toMap()
    gone.forEach { old -> sets[old.systemId to old.file.documentId]?.let { moves[old.id] = it } }
    val singles = new.associateBy { it.systemId to it.file.documentId }
    gone.forEach { old -> old.parts.firstOrNull()?.let { singles[old.systemId to it.documentId] }?.let { moves.putIfAbsent(old.id, it.id) } }

    // The same file under a platform the player picked for its folder.
    val files = new.groupBy { after.treeOf(it.file) to it.file.documentId }
    gone.forEach { old -> files[before.treeOf(old.file) to old.file.documentId]?.singleOrNull()?.let { moves.putIfAbsent(old.id, it.id) } }

    fun pair(isSame: (LibraryGame, LibraryGame) -> Boolean = { _, _ -> true }, keyOf: (GameIndex, LibraryGame) -> Any?) {
        gone.removeAll { it.id in moves }
        val taken = moves.values.toSet()
        new.removeAll { it.id in taken }
        val candidates = new.groupBy { keyOf(after, it) }
        gone.groupBy { keyOf(before, it) }.forEach { (key, olds) ->
            val old = olds.singleOrNull() ?: return@forEach
            val match = key?.let { candidates[it] }?.singleOrNull() ?: return@forEach
            if (isSame(old, match)) moves[old.id] = match.id
        }
    }
    // Shortcuts are all the same size, and the emulator renames them. The number in the name is what counts.
    pair { _, game -> game.shortcutId()?.let { listOf(game.systemId, it) } }
    gone.removeAll { it.shortcutId() != null }
    new.removeAll { it.shortcutId() != null }
    pair { _, game -> game.sizes()?.let { listOf(game.systemId, it, game.ownName(), game.file.modified) } }
    pair { _, game -> game.sizes()?.let { listOf(game.systemId, it, game.ownName()) } }
    // What is left would go by size and date, and these files are nearly all alike in both.
    gone.removeAll { isShortcut(it.file.name, appFiles = true) || it.isNamedByFolder() }
    new.removeAll { isShortcut(it.file.name, appFiles = true) || it.isNamedByFolder() }
    pair(isSame = { old, match -> old.sizes()!!.sum() >= RARELY_THE_SAME || shareWord(old.title, match.title) }) { index, game ->
        val folder = index.folders.getOrNull(game.file.folder)?.documentId
        val sizes = game.sizes()
        if (folder == null || sizes == null || game.file.modified <= 0) null
        else listOf(game.systemId, sizes, game.file.modified, folder, game.file.name.substringAfterLast('.').lowercase())
    }
    return moves
}

/** Cartridges come in a few fixed sizes. Two disc images of exactly the same size are the same disc. */
private const val RARELY_THE_SAME = 64L * 1024 * 1024

private fun LibraryGame.shortcutId(): String? = if (isShortcut(file.name)) titleIdOf(file.name) else null

/** True for a folder that is one game. Its file is called the same in every game, such as PARAM.SFO. */
private fun LibraryGame.isNamedByFolder(): Boolean = title != titleOf(file.name) && !isLongNumber(file.name) && !isShortcut(file.name)

/** What tells the game's file from others. */
private fun LibraryGame.ownName(): String = if (isNamedByFolder()) "$title/${file.name}" else file.name

/** Null when a size is not known. */
private fun LibraryGame.sizes(): List<Long>? = (listOf(file) + parts).map { it.size }.takeIf { sizes -> sizes.all { it > 0 } }

private val tags = Regex("""[(\[][^)\]]*[)\]]""")
private val wordBreak = Regex("""[^\p{L}\p{N}]+""")

private fun shareWord(a: String, b: String): Boolean = wordsOf(a).any(wordsOf(b)::contains)

private fun wordsOf(title: String): Set<String> =
    title.replace(tags, " ").lowercase().split(wordBreak).filterTo(mutableSetOf()) { it.length > 2 && it != "the" && it != "and" }
