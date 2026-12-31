package dev.cordless.loft.data.catalog

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Which screen a game is meant to appear on. */
@Serializable
enum class PlayOn {
    @SerialName("top") Top,
    @SerialName("bottom") Bottom,
    @SerialName("emulator") Emulator,
}

/** The icon a system wears until its own art is downloaded. */
@Serializable
enum class SystemMark {
    @SerialName("controller") Controller,
    @SerialName("disc") Disc,
    @SerialName("handheld") Handheld,
    @SerialName("star") Star,
    @SerialName("clock") Clock,
    @SerialName("shelf") Shelf;

    companion object {
        /** The ones a platform can wear. The others stand for shelves that gather games from several platforms. */
        val ofPlatforms = listOf(Controller, Disc, Handheld)
    }
}

/** One entry of systems.json. Folder names follow the common layout, so existing game folders work unchanged. */
@Serializable
data class SystemDef(
    val id: String,
    val name: String,
    val shortName: String,
    val folders: List<String>,
    val extensions: List<String>,
    /** Width divided by height of a real box front. */
    val coverAspect: Float,
    val playOn: PlayOn = PlayOn.Top,
    val mark: SystemMark = SystemMark.Controller,
    val emulators: List<String> = emptyList(),
    /** A file inside a folder that makes the whole folder one game, such as PS3_GAME/PARAM.SFO. */
    val folderGame: String? = null,
    /** Games may be files without any ending, named by a long number. */
    val bareFiles: Boolean = false,
    /** A file ending in .app names an Android app and opens that app. */
    val appFiles: Boolean = false,
    /** Apps put on the device by these stores belong to this system. */
    val appInstallers: List<String> = emptyList(),
    /** Android apps that belong here without any file in a folder. */
    val installedApps: InstalledKind? = null,
    /** File names carry a 16-digit title id in brackets. One that does not end in 000 is an update or extra content. */
    val titleIds: Boolean = false,
    /** Files of the console itself that would pass for games, without their ending and as [folderKey] writes them. */
    val biosFiles: List<String> = emptyList(),
)

@Serializable
enum class InstalledKind {
    @SerialName("games") Games,
}

@Serializable
data class SystemCatalog(val schemaVersion: Int, val systems: List<SystemDef>)
