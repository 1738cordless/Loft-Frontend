package dev.cordless.loft.data.catalog

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

sealed interface CatalogResult {
    data class Valid(val catalog: SystemCatalog) : CatalogResult

    /** The whole file is refused, with every reason, so one bad entry can never half-load. */
    data class Rejected(val reasons: List<String>) : CatalogResult
}

/** Reads and checks systems.json. Pure, so a downloaded copy can go through the same door later. */
object CatalogParser {
    const val SCHEMA_VERSION = 1

    // The slimmest real box is about 0.5 wide per 1 tall and the widest about 1.5.
    private val saneAspects = 0.4f..2f
    private val idShape = Regex("[a-z0-9][a-z0-9-]*")
    private val extensionShape = Regex("[a-z0-9]+")
    private val packageShape = Regex("""[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+""")

    /** A scan opens one folder for each step, for every game. */
    private const val MOST_STEPS = 3

    // Newer files may carry fields this version does not know. Wrong values are still refused.
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): CatalogResult {
        val catalog = try {
            json.decodeFromString(SystemCatalog.serializer(), text)
        } catch (e: SerializationException) {
            return CatalogResult.Rejected(listOf("The file can't be read: ${e.message?.lineSequence()?.first()}"))
        }
        val reasons = problemsIn(catalog)
        return if (reasons.isEmpty()) CatalogResult.Valid(catalog) else CatalogResult.Rejected(reasons)
    }

    private fun problemsIn(catalog: SystemCatalog): List<String> = buildList {
        if (catalog.schemaVersion != SCHEMA_VERSION) {
            add("The file uses format ${catalog.schemaVersion}, and this version of Loft reads format $SCHEMA_VERSION.")
        }
        if (catalog.systems.isEmpty()) add("The file lists no systems.")
        repeated(catalog.systems.map { it.id }).forEach { add("The id \"$it\" is used more than once.") }
        // An id is a folder name too, and names are compared without spaces and dashes.
        repeated(catalog.systems.flatMap { system -> (system.folders + system.id).map(::folderKey).distinct() }).forEach {
            add("The folder \"$it\" belongs to more than one system.")
        }
        catalog.systems.forEach { addAll(problemsIn(it)) }
    }

    private fun problemsIn(system: SystemDef): List<String> = buildList {
        val who = "\"${system.id}\""
        if (!idShape.matches(system.id)) add("The id $who may only use small letters, digits and dashes.")
        if (system.name.isBlank()) add("$who has no name.")
        if (system.shortName.isBlank()) add("$who has no short name.")
        if (system.folders.isEmpty() || system.folders.any(String::isBlank)) add("$who needs at least one folder name.")
        if (system.folders.any { '/' in it || '\\' in it || it == ".." }) add("$who has a folder that is a path, not a name.")
        system.folderGame?.split('/')?.let { steps ->
            if (steps.size > MOST_STEPS || steps.any { it.isBlank() || it == "." || it == ".." || '\\' in it || ':' in it }) {
                add("$who has the folder game \"${system.folderGame}\", which should be a file inside the game's folder.")
            }
        }
        if (system.appFiles && "app" !in system.extensions) add("$who opens .app files but does not list that extension.")
        system.appInstallers.filterNot(packageShape::matches).forEach { add("$who has the store \"$it\", which is not a package name.") }
        system.biosFiles.filter { it.isEmpty() || it != folderKey(it) }.forEach {
            add("$who has the system file \"$it\", which should be in small letters without spaces, dashes or dots.")
        }
        if (system.extensions.isEmpty()) add("$who needs at least one file extension.")
        system.extensions.filterNot(extensionShape::matches).forEach {
            add("$who has the extension \"$it\", which should be small letters and digits without a dot.")
        }
        if (system.coverAspect !in saneAspects) {
            add("$who has a cover shape of ${system.coverAspect}, outside ${saneAspects.start} to ${saneAspects.endInclusive}.")
        }
    }

    private fun repeated(values: List<String>) = values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
}
