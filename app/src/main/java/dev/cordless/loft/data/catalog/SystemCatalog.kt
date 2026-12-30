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

/** One entry of systems.json. Folder names follow the common layout, so existing game folders work unchanged. */
/** The icon a system wears until its own art is downloaded. */
@Serializable
enum class SystemMark {
    @SerialName("controller") Controller,
    @SerialName("disc") Disc,
    @SerialName("handheld") Handheld,
}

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
)

@Serializable
data class SystemCatalog(val schemaVersion: Int, val systems: List<SystemDef>)
