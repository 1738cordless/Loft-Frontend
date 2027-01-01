package dev.cordless.loft.data.emulators

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URISyntaxException
import java.time.LocalDate
import java.time.format.DateTimeParseException

sealed interface EmulatorCatalogResult {
    data class Valid(val catalog: EmulatorCatalog) : EmulatorCatalogResult

    /** The whole file is refused, with every reason, so one bad entry can never half-load. */
    data class Rejected(val reasons: List<String>) : EmulatorCatalogResult
}

/** Reads and checks emulators.json and the player's own file, which has the same shape. */
object EmulatorCatalogParser {
    const val SCHEMA_VERSION = 1

    private val idShape = Regex("[a-z0-9][a-z0-9-]*")

    // Core names become part of a file path, so nothing that could leave the folder gets through.
    private val coreShape = Regex("[a-z0-9][a-z0-9_-]*")
    private val extensionShape = Regex("[a-z0-9]+")
    private val packageShape = Regex("""[A-Za-z]\w*(\.[A-Za-z]\w*)+""")
    private val classShape = Regex("""[A-Za-z]\w*(\.[A-Za-z_]\w*)+(\$\w+)*""")
    private val actionShape = Regex("""(\{package\}|[A-Za-z]\w*)(\.\w+)+""")
    private val mimeShape = Regex("""[a-z0-9][a-z0-9.+-]*/[a-z0-9][a-z0-9.+-]*""")

    // An address an emulator made up for its own games, such as scummvm:{file.id}.
    private val ownAddress = Regex("""([a-z][a-z0-9+.-]*):\{file\.id\}""")

    // These mean something to Android or a browser, so they can never be an emulator's own.
    private val systemSchemes = setOf(
        "content", "file", "http", "https", "ftp", "intent", "android-app", "android.resource", "package", "market", "javascript", "data",
        "tel", "sms", "smsto", "mms", "mmsto", "mailto", "geo",
    )

    private val ofTheFile = setOf(Placeholder.FileUri, Placeholder.FilePath, Placeholder.FileName, Placeholder.FileBasename)

    // Newer files may carry fields this version does not know. Wrong values are still refused.
    private val json = Json { ignoreUnknownKeys = true }

    /** [isOverride] is for the player's own file, which does not have to say where it learned something. */
    fun parse(text: String, isOverride: Boolean = false): EmulatorCatalogResult {
        val catalog = try {
            json.decodeFromString(EmulatorCatalog.serializer(), text)
        } catch (e: SerializationException) {
            return refused("The file can't be read: ${e.message?.lineSequence()?.first()}")
        } catch (e: IllegalArgumentException) {
            return refused("The file can't be read: ${e.message?.lineSequence()?.first()}")
        }
        val reasons = problemsIn(catalog, isOverride)
        return if (reasons.isEmpty()) EmulatorCatalogResult.Valid(catalog) else EmulatorCatalogResult.Rejected(reasons)
    }

    private fun refused(reason: String) = EmulatorCatalogResult.Rejected(listOf(reason))

    private fun problemsIn(catalog: EmulatorCatalog, isOverride: Boolean): List<String> = buildList {
        if (catalog.schemaVersion != SCHEMA_VERSION) {
            add("The file uses format ${catalog.schemaVersion}, and this version of Loft reads format $SCHEMA_VERSION.")
        }
        if (catalog.catalogVersion.isBlank()) add("The file has no catalog version.")
        if (catalog.emulators.isEmpty() && !isOverride) add("The file lists no emulators.")
        repeated(catalog.emulators.map { it.id }).forEach { add("The id \"$it\" is used more than once.") }
        repeated(catalog.emulators.flatMap { it.packages }).forEach { add("The package \"$it\" is listed more than once.") }
        catalog.emulators.forEach { emulator ->
            addAll(problemsIn(emulator))
            if (!isOverride) addAll(evidenceProblemsIn(emulator))
        }
    }

    private fun problemsIn(emulator: EmulatorDef): List<String> = buildList {
        val who = "\"${emulator.id}\""
        if (!idShape.matches(emulator.id)) add("The id $who may only use small letters, digits and dashes.")
        if (emulator.name.isBlank()) add("$who has no name.")
        if (emulator.packages.isEmpty()) add("$who needs at least one package.")
        emulator.packages.filterNot(packageShape::matches).forEach { add("$who has the package \"$it\", which is not a package name.") }
        if (!isSecureLink(emulator.officialSource)) add("$who needs an official page that starts with https.")
        if (emulator.cores.isEmpty()) {
            addAll(coverageProblems(who, emulator.systems, emulator.extensions))
        } else {
            if (emulator.systems.isNotEmpty() || emulator.extensions.isNotEmpty()) {
                add("$who has cores, so systems and extensions belong to those.")
            }
            repeated(emulator.cores.map { it.id }).forEach { add("$who has the core \"$it\" more than once.") }
            emulator.cores.forEach { core ->
                val whoCore = "$who core \"${core.id}\""
                if (!coreShape.matches(core.id)) add("$whoCore may only use small letters, digits, dashes and underscores.")
                if (core.name.isBlank()) add("$whoCore has no name.")
                addAll(coverageProblems(whoCore, core.systems, core.extensions))
            }
        }
        if (emulator.profiles.isEmpty()) add("$who has no way to start a game.")
        repeated(emulator.profiles.map { it.id }).forEach { add("$who has the profile \"$it\" more than once.") }
        emulator.profiles.forEach { addAll(problemsIn(who, emulator, it)) }
        if (emulator.profiles.isNotEmpty()) {
            emulator.extensions.filter { extension -> emulator.profiles.none { it.opens(extension) } }
                .forEach { add("$who opens \"$it\", but no profile is for it.") }
        }
    }

    private fun coverageProblems(who: String, systems: List<String>, extensions: List<String>) = buildList {
        if (systems.isEmpty()) add("$who needs at least one system.")
        systems.filterNot(idShape::matches).forEach { add("$who has the system \"$it\", which is not a system id.") }
        // Nothing at all stands for a file without an ending.
        extensions.filterNot { it.isEmpty() || extensionShape.matches(it) }.forEach {
            add("$who has the extension \"$it\", which should be small letters and digits without a dot.")
        }
        (repeated(systems) + repeated(extensions)).forEach { add("$who lists \"$it\" more than once.") }
    }

    private fun problemsIn(owner: String, emulator: EmulatorDef, profile: LaunchProfile): List<String> = buildList {
        val who = "$owner profile \"${profile.id}\""
        if (!idShape.matches(profile.id)) add("$who may only use small letters, digits and dashes.")
        if (!classShape.matches(profile.activity)) add("$who needs the full name of its activity, not \"${profile.activity}\".")
        val validAction = profile.action?.let(actionShape::matches) ?: (profile.handover == Handover.GameId &&
            profile.data == null && profile.mimeType == null && profile.categories.isEmpty())
        if (!validAction) add("$who has the action \"${profile.action}\", which is not an action.")
        profile.categories.filterNot(actionShape::matches).forEach { add("$who has the category \"$it\", which is not a category.") }
        if (profile.mimeType != null && !mimeShape.matches(profile.mimeType)) {
            add("$who has the type \"${profile.mimeType}\", which is not a file type.")
        }

        val flags = profile.flags.map { it to LaunchFlag.of(it) }
        flags.filter { it.second == null }.forEach { add("$who asks for the flag \"${it.first}\", which Loft does not allow.") }
        repeated(profile.flags).forEach { add("$who has the flag \"$it\" more than once.") }
        if (flags.any { it.second == LaunchFlag.ClearTask } && flags.none { it.second == LaunchFlag.NewTask }) {
            add("$who uses CLEAR_TASK, which only works together with NEW_TASK.")
        }

        profile.extras.forEach { (key, extra) ->
            if (key.isBlank() || '{' in key || '}' in key) add("$who has an extra without a plain name.")
            if (!fitsType(extra)) add("$who has the extra \"$key\", whose value does not fit its type.")
        }
        if (profile.data != null && profile.data != Placeholder.FileUri.text && !isOwnAddress(profile.data)) {
            add("$who may only have ${Placeholder.FileUri.text} or an id in an address of its own as its data.")
        }

        repeated(profile.extensions).forEach { add("$who lists \"$it\" more than once.") }
        if (emulator.cores.isEmpty()) {
            (profile.extensions - emulator.extensions.toSet()).forEach { add("$who is for \"$it\", which $owner does not open.") }
        } else if (profile.extensions.isNotEmpty()) {
            add("$who has cores, so extensions belong to those.")
        }

        val templates = profile.templates
        templates.flatMap(Placeholder::unknownIn).distinct().forEach { add("$who has $it, which is not a known placeholder.") }
        val used = templates.flatMap(Placeholder::usedIn).toSet()
        if (Placeholder.Core in used && emulator.cores.isEmpty()) add("$who uses {core}, but $owner has no cores.")
        if (Placeholder.Core !in used && emulator.cores.isNotEmpty()) add("$who never says which core to use.")

        if (Placeholder.FileId in used && profile.handover != Handover.GameId) add("$who uses {file.id}, which only goes with gameId.")
        if (Placeholder.GameFolder in used && profile.handover != Handover.FilePath) add("$who uses {game.folder}, which only goes with filePath.")
        when (profile.handover) {
            Handover.ContentUri -> {
                if (Placeholder.FilePath in used) add("$who hands over an address, so it can't use {file.path}.")
                if (!profile.grantReadUri) add("$who hands over an address without permission to read it.")
                if (Placeholder.FileUri !in used && profile.clip != ClipContent.Discs) add("$who never hands over the game.")
            }
            Handover.FilePath -> {
                if (Placeholder.FileUri in used) add("$who hands over a path, so it can't use {file.uri}.")
                if (profile.grantReadUri) add("$who hands over a path, so there is no address to allow.")
                if (Placeholder.FilePath !in used && Placeholder.GameFolder !in used) add("$who never hands over the game.")
                if (profile.clip != ClipContent.Game) add("$who hands over a path, so it can't send discs along.")
            }
            Handover.GameId -> {
                (used intersect ofTheFile).forEach { add("$who hands over an id, so it can't use ${it.text}.") }
                if (profile.grantReadUri || profile.clip != ClipContent.Game) add("$who hands over an id, so there is no address to allow.")
                if (Placeholder.FileId !in used) add("$who never hands over the game.")
            }
        }
    }

    private fun evidenceProblemsIn(emulator: EmulatorDef): List<String> = buildList {
        val who = "\"${emulator.id}\""
        val evidence = emulator.evidence
        evidence.sources.filterNot(::isSecureLink).forEach { add("$who has a source that is not an https link.") }
        if (emulator.status == EvidenceStatus.Unverified) {
            if (emulator.notes.isBlank()) add("$who is unverified and does not say why.")
        } else {
            if (evidence.sources.isEmpty()) add("$who claims to be checked but names no source.")
            if (evidence.revision.isBlank()) add("$who claims to be checked but not which version.")
            if (!isDate(evidence.checkedOn)) add("$who claims to be checked but not when.")
        }
    }

    private fun fitsType(extra: ExtraDef): Boolean = when (extra.type) {
        ExtraType.Text -> true
        ExtraType.Texts -> extra.value.split(',').none(String::isBlank)
        ExtraType.YesNo -> extra.value.toBooleanStrictOrNull() != null
        // Whether the id is a number is only known once it is read.
        ExtraType.Whole -> extra.value.toIntOrNull() != null || extra.value == Placeholder.FileId.text
        ExtraType.BigWhole -> extra.value.toLongOrNull() != null || extra.value == Placeholder.FileId.text
        ExtraType.Address -> extra.value == Placeholder.FileUri.text
    }

    private fun isOwnAddress(data: String): Boolean = ownAddress.matchEntire(data)?.let { it.groupValues[1] !in systemSchemes } == true

    private fun isSecureLink(link: String): Boolean = try {
        val uri = URI(link)
        uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null
    } catch (_: URISyntaxException) {
        false
    }

    private fun isDate(text: String): Boolean = try {
        LocalDate.parse(text)
        true
    } catch (_: DateTimeParseException) {
        false
    }

    private fun repeated(values: List<String>) = values.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
}
