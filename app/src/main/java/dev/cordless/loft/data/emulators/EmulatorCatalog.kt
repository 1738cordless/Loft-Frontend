package dev.cordless.loft.data.emulators

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** emulators.json. Everything Loft knows about an emulator is in it, so a fix never needs a new version of Loft. */
@Serializable
data class EmulatorCatalog(val schemaVersion: Int, val catalogVersion: String, val emulators: List<EmulatorDef>)

@Serializable
data class EmulatorDef(
    val id: String,
    val name: String,
    /** Builds of the same emulator, such as a store one and a downloaded one. The first installed one is used. */
    val packages: List<String>,
    /** The project's own page. Never a mirror. */
    val officialSource: String,
    val status: EvidenceStatus = EvidenceStatus.Unverified,
    val systems: List<String> = emptyList(),
    /** The endings it opens this way. Empty when that is not known, which leaves it to the emulator. */
    val extensions: List<String> = emptyList(),
    /** Only for an emulator that is a home for others. Then [systems] and [extensions] belong to the cores. */
    val cores: List<CoreDef> = emptyList(),
    /** In the order they are tried. A later one is only used when Android finds no match for the one before. */
    val profiles: List<LaunchProfile>,
    val evidence: Evidence = Evidence(),
    val notes: String = "",
    /**
     * True when other builds and forks keep the door this one has, under package names of their own. Any installed
     * app with that very activity is then an emulator of this kind, see [EmulatorSet.withForks].
     */
    val findsForks: Boolean = false,
    /** The entry a build that was found on the device goes by. Never written in a file. */
    @Transient val forkOf: String? = null,
)

/** An app on this device that has the door of an emulator Loft knows, under a package name it does not know. */
data class FoundFork(val emulatorId: String, val packageName: String, val label: String)

@Serializable
data class CoreDef(val id: String, val name: String, val systems: List<String>, val extensions: List<String> = emptyList())

/** One way to start a game. Texts may hold the placeholders in [Placeholder]. */
@Serializable
data class LaunchProfile(
    val id: String,
    /** The endings this way is for, out of the emulator's own. Empty means all of them, "" a file without an ending. */
    val extensions: List<String> = emptyList(),
    /** The full class name. The package comes from the build that is installed, so no other app can answer. */
    val activity: String,
    /** An explicit null means component and game ID only, with no Android action. */
    val action: String?,
    val data: String? = null,
    val mimeType: String? = null,
    val categories: List<String> = emptyList(),
    val extras: Map<String, ExtraDef> = emptyMap(),
    /** Names from [LaunchFlag]. Kept as text so that an unknown one is reported and not just unreadable. */
    val flags: List<String> = emptyList(),
    val handover: Handover,
    val grantReadUri: Boolean = false,
    val clip: ClipContent = ClipContent.Game,
) {
    fun opens(extension: String) = extensions.isEmpty() || extension in extensions

    /** Everything that may hold a placeholder. */
    internal val templates get() = listOfNotNull(data, action) + categories + extras.values.map { it.value }
}

@Serializable
data class ExtraDef(val type: ExtraType, val value: String)

@Serializable
enum class ExtraType {
    @SerialName("string") Text,

    /** Several texts with commas in between. */
    @SerialName("stringArray") Texts,
    @SerialName("boolean") YesNo,
    @SerialName("int") Whole,
    @SerialName("long") BigWhole,
    @SerialName("uri") Address,
}

@Serializable
enum class Handover {
    /** The emulator opens an address through Android, with permission from Loft. */
    @SerialName("contentUri") ContentUri,

    /** The emulator opens the file itself and needs its own access to it. */
    @SerialName("filePath") FilePath,

    /** Nothing of the file, only the id of the game that is read from it. The emulator has the game itself. */
    @SerialName("gameId") GameId,
}

/** What travels next to the data address. Reading is only allowed for addresses that travel along. */
@Serializable
enum class ClipContent {
    /** The game, then everything that belongs to it. */
    @SerialName("game") Game,

    /** Only the discs of a list, for an emulator that takes every address as a disc. */
    @SerialName("discs") Discs,
}

/** The only flags a profile may ask for. Permission flags are not among them: Loft adds the one for reading itself. */
enum class LaunchFlag(val key: String) {
    NewTask("NEW_TASK"),
    ClearTask("CLEAR_TASK"),
    ClearTop("CLEAR_TOP"),
    SingleTop("SINGLE_TOP"),
    ;

    companion object {
        fun of(key: String): LaunchFlag? = entries.firstOrNull { it.key == key }
    }
}

@Serializable
enum class EvidenceStatus {
    /** Something about it is a guess. It is offered, but never picked without asking. */
    @SerialName("unverified") Unverified,

    /** Read in the project's own source. That a game really starts has not been seen. */
    @SerialName("sourceVerified") SourceVerified,

    /** Seen working on a real device. */
    @SerialName("deviceVerified") DeviceVerified,
}

@Serializable
data class Evidence(
    val sources: List<String> = emptyList(),
    /** The version or commit that was read. */
    val revision: String = "",
    val checkedOn: String = "",
)
