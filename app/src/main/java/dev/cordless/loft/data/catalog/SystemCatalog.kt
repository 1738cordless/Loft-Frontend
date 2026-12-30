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

/** One entry of systems.json. Folder names follow ES-DE, so existing game folders work unchanged. */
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
    val emulators: List<String> = emptyList(),
)

@Serializable
data class SystemCatalog(val schemaVersion: Int, val systems: List<SystemDef>)
