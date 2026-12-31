package dev.cordless.loft.data.browse

import dev.cordless.loft.data.catalog.folderKey
import dev.cordless.loft.data.library.GameIndex
import dev.cordless.loft.data.library.LibraryGame
import dev.cordless.loft.data.scrape.CleanName
import dev.cordless.loft.data.scrape.NameMark
import dev.cordless.loft.data.scrape.Region
import dev.cordless.loft.data.scrape.cleanName
import dev.cordless.loft.data.scrape.titleKey

/** One thing that tells a game apart from the others with its title. The words for it belong to the screen. */
sealed interface VersionMark {
    data class Disc(val number: Int) : VersionMark
    data class Place(val region: Region) : VersionMark
    data class Language(val code: String) : VersionMark
    data class Revision(val name: String) : VersionMark
    data class Kind(val mark: NameMark) : VersionMark
    data class Folder(val name: String) : VersionMark
    data class Format(val ending: String) : VersionMark
}

/** The games on each platform that share a title, and what tells every one of them apart. */
class GameVersions(
    private val marks: Map<String, List<VersionMark>> = emptyMap(),
    /** Games that are really there more than once. The discs of one set are not. */
    private val several: Set<String> = emptySet(),
) {
    fun hasSeveral(gameId: String) = gameId in several

    /** Empty for a game whose title is the only one of its kind. */
    fun of(gameId: String): List<VersionMark> = marks[gameId].orEmpty()
}

private class Dump(val game: LibraryGame, val name: CleanName, val folder: String)

/** Reads the name of every file, so it is never called on the main thread. */
fun versionsOf(index: GameIndex): GameVersions {
    val marks = HashMap<String, List<VersionMark>>()
    val several = HashSet<String>()
    index.games.groupBy { it.systemId }.values.forEach { platform ->
        platform.map { Dump(it, cleanName(it.title), index.folders.getOrNull(it.file.folder)?.name.orEmpty()) }
            .groupBy { titleKey(it.name.title).let { key -> key.joined to key.numbers } }.values
            .filter { it.size > 1 }
            .forEach { twins ->
                twins.forEach { marks[it.game.id] = marksOf(it, twins) }
                // Discs that agree on everything but their number are one version together.
                val versions = twins.distinctBy { if (it.name.disc == null) it.game.id else it.name.copy(disc = null) to it.folder }
                if (versions.size > 1) twins.mapTo(several) { it.game.id }
            }
    }
    return GameVersions(marks, several)
}

/** Only what differs is worth saying, and the first thing that tells all of them apart is enough. */
private fun marksOf(dump: Dump, twins: List<Dump>): List<VersionMark> {
    val name = dump.name
    // From what matters most to what matters least. Once every one of them has its own answer the rest is left unsaid.
    var told = twins.map { emptyList<Any?>() }
    val said = mutableListOf<VersionMark>()
    fun tell(of: (CleanName) -> Any?, marks: () -> List<VersionMark>) {
        if (told.distinct().size == twins.size || twins.distinctBy { of(it.name) }.size == 1) return
        told = told.mapIndexed { place, before -> before + of(twins[place].name) }
        said += marks()
    }
    tell({ it.disc }) { listOfNotNull(name.disc?.let(VersionMark::Disc)) }
    tell({ it.regions }) { name.regions.map(VersionMark::Place) }
    tell({ it.languages }) { name.languages.take(MOST_LANGUAGES).map(VersionMark::Language) }
    tell({ it.revision }) { listOfNotNull(name.revision?.let(VersionMark::Revision)) }
    tell({ it.marks }) { name.marks.map(VersionMark::Kind) }
    val alike = twins.filter { it !== dump && it.name.sameTagsAs(name) }
    if (alike.isEmpty()) return said
    val ending = dump.game.file.name.substringAfterLast('.', "").uppercase()
    return said + listOfNotNull(
        // The platform's own folder is where a game is expected, so only the other one is worth a word.
        VersionMark.Folder(dump.folder).takeIf { alike.any { it.folder != dump.folder } && folderKey(dump.folder) != folderKey(dump.game.systemId) },
        VersionMark.Format(ending).takeIf { ending.isNotEmpty() && alike.any { it.folder == dump.folder } },
    )
}

private fun CleanName.sameTagsAs(other: CleanName) =
    disc == other.disc && regions == other.regions && languages == other.languages && revision == other.revision && marks == other.marks

/** A release in eight languages says nothing by naming them all. */
private const val MOST_LANGUAGES = 2
