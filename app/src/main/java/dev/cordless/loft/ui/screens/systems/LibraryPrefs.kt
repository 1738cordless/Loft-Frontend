package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.core.launch.LaunchDecision
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.launch.LaunchScreen
import dev.cordless.loft.core.launch.decideGameLaunch
import dev.cordless.loft.data.catalog.PlayOn
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.data.scrape.MediaKind
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Per-platform screen rule. Wire names match [PlayOn] so existing preferences stay valid. */
@Serializable
enum class PlatformScreen {
    @SerialName("ask") Ask,
    @SerialName("top") Top,
    @SerialName("bottom") Bottom,
    @SerialName("emulator") Emulator,
}

@Serializable
enum class LibraryView { Carousel, Cross, Grid }

@Serializable
enum class CoverGap { Close, Normal, Wide }

@Serializable
enum class SystemSort { Maker, Name, MostGames }

@Serializable
enum class GameSort { Name, NameReversed, FavouritesFirst }

@Serializable
enum class ArtKind { Cover, Background, Logo, Screenshot, Icon }

/** Keep the legacy Screenshot value readable; it is not a SteamGridDB category. */
internal fun ArtworkChoice.media(): Set<MediaKind> = kinds.mapNotNullTo(mutableSetOf()) {
    when (it) {
        ArtKind.Cover -> MediaKind.Cover
        ArtKind.Icon -> MediaKind.Icon
        ArtKind.Background -> MediaKind.Hero
        ArtKind.Logo -> MediaKind.Logo
        ArtKind.Screenshot -> null
    }
}

/** How one shelf of covers is drawn. The row of systems has one, and so does each system. */
@Serializable
data class ShelfLook(
    /** Null until the player picks one, so a system can follow the view it was opened from. */
    val view: LibraryView? = null,
    val size: Int = DEFAULT_SIZE,
    val gap: CoverGap = CoverGap.Normal,
    // Every cover carries its own name until real art replaces it, so a title under it would repeat it.
    val titles: Boolean = false,
    val marquee: Boolean = true,
    val background: Boolean = true,
) {
    /** 0 to 1, whatever the file says. */
    val sizeFraction: Float get() = size.coerceIn(0, SIZE_STEPS) / SIZE_STEPS.toFloat()

    companion object {
        const val SIZE_STEPS = 6
        const val DEFAULT_SIZE = 4
    }
}

@Serializable
data class ArtworkChoice(
    val kinds: Set<ArtKind> = setOf(ArtKind.Cover, ArtKind.Background, ArtKind.Logo),
    val missingOnly: Boolean = true,
)

@Serializable
data class SystemPrefs(
    val look: ShelfLook = ShelfLook(),
    val sort: GameSort = GameSort.Name,
    val favourites: Set<String> = emptySet(),
    val artwork: ArtworkChoice = ArtworkChoice(),
    /** Null follows Loft's Screens setting (or Emulator decides for dual-screen consoles). */
    val playOn: PlatformScreen? = null,
    /** The player's own picture for this system, by its name in Loft's folder. */
    val cover: String? = null,
    /** One of the eight colours, or null for the one Loft gave it. */
    val hue: Int? = null,
    val mark: SystemMark? = null,
)

/** Everything the Systems screen remembers, saved as systems_look.json. */
@Serializable
data class LibraryPrefs(
    val shelf: ShelfLook = ShelfLook(),
    val sort: SystemSort = SystemSort.Maker,
    val perSystem: Map<String, SystemPrefs> = emptyMap(),
    /** Whether favourites, what was played last and the player's collections stand in front of the platforms. */
    val groups: Boolean = true,
) {
    val shelfView: LibraryView get() = shelf.view ?: LibraryView.Grid

    fun of(systemId: String): SystemPrefs = perSystem[systemId] ?: SystemPrefs()

    fun with(systemId: String, change: (SystemPrefs) -> SystemPrefs): LibraryPrefs =
        copy(perSystem = perSystem + (systemId to change(of(systemId))))

    /** Games follow the view they were opened from until the player picks one for this system. */
    fun viewOf(systemId: String): LibraryView = of(systemId).look.view ?: shelfView
}

/** Resolves what screen rule applies to a platform, combining per-platform lock, catalog hint and global setting. */
fun effectivePlatformScreen(
    saved: PlatformScreen?,
    catalogDefault: PlayOn,
    global: LaunchPreference,
): PlatformScreen = saved ?: when (catalogDefault) {
    PlayOn.Emulator -> PlatformScreen.Emulator
    PlayOn.Top, PlayOn.Bottom -> when (global) {
        LaunchPreference.Ask -> PlatformScreen.Ask
        LaunchPreference.Top -> PlatformScreen.Top
        LaunchPreference.Bottom -> PlatformScreen.Bottom
    }
}

/** Decides whether starting a game on this platform prompts for a screen or launches straight away. */
fun decidePlatformLaunch(
    isDual: Boolean,
    global: LaunchPreference,
    saved: PlatformScreen?,
    catalogDefault: PlayOn,
): LaunchDecision {
    val effective = effectivePlatformScreen(saved, catalogDefault, global)
    val override = when (effective) {
        PlatformScreen.Ask -> LaunchPreference.Ask
        PlatformScreen.Top -> LaunchPreference.Top
        PlatformScreen.Bottom -> LaunchPreference.Bottom
        PlatformScreen.Emulator -> null
    }
    val defaultFocus = if (catalogDefault == PlayOn.Bottom) LaunchScreen.Bottom else LaunchScreen.Top
    return decideGameLaunch(
        isDual = isDual,
        global = global,
        platformOverride = override,
        letEmulatorDecide = effective == PlatformScreen.Emulator,
        defaultScreen = defaultFocus,
    )
}
