package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.core.launch.LaunchDecision
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.core.launch.LaunchScreen
import dev.cordless.loft.core.launch.decideGameLaunch
import dev.cordless.loft.data.browse.FAVOURITES_GROUP
import dev.cordless.loft.data.browse.isGroup
import dev.cordless.loft.data.catalog.PlayOn
import dev.cordless.loft.data.catalog.SystemMark
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.get
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.sqrt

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

/** The shape of the cards inside a platform. The cards of the platforms themselves are always square. */
@Serializable
enum class CoverShape(private val aspect: Float?) {
    /** As the box stood in the shop. */
    Box(null), Square(1f), Poster(2 / 3f), Portrait(3 / 4f), Landscape(4 / 3f), Wide(16 / 9f);

    /** Width divided by height, on a platform whose real box has the shape [box]. */
    fun aspectFor(box: Float): Float = aspect ?: box
}

/** Covers can be had as squares or as posters. This tells which of the two is nearer to a card of shape [aspect]. */
internal fun prefersSquare(aspect: Float) = aspect > sqrt(2 / 3f)

@Serializable
enum class SystemSort { Maker, Name, MostGames }

@Serializable
enum class GameSort { Name, NameReversed, FavouritesFirst, RecentlyPlayed, MostPlayed, RecentlyAdded }

/** Which of its games a shelf shows. One at a time, so it is always clear why a game is not there. */
@Serializable
enum class GameShow { All, Favourites, NeverPlayed, Versions }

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

@Serializable
enum class RowPosition { Top, Middle, Bottom }

@Serializable
enum class MarqueeScreen {
    Top, Bottom, Both, Off;

    fun shows(upper: Boolean, single: Boolean, stage: Boolean): Boolean = when {
        this == Off -> false
        single -> stage
        this == Both -> true
        else -> upper == (this == Top)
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
    val shape: CoverShape = CoverShape.Box,
    val showPlaytime: Boolean = false,
    val logoCards: Boolean = true,
    val position: RowPosition = RowPosition.Bottom,
    val rowLogo: Boolean = true,
    val marqueeScreen: MarqueeScreen? = null,
) {
    // Interpret the old stage / row switches until a physical display is selected.
    val destination: MarqueeScreen get() = marqueeScreen ?: when {
        marquee && rowLogo -> MarqueeScreen.Both
        marquee -> MarqueeScreen.Top
        rowLogo -> MarqueeScreen.Bottom
        else -> MarqueeScreen.Off
    }

    fun browsingLook() = if (titles && destination != MarqueeScreen.Off) copy(titles = false) else this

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
    /** For a shelf that gathers games. Null keeps the order it has by itself, see [LibraryPrefs.sortOf]. */
    val groupSort: GameSort? = null,
    val show: GameShow = GameShow.All,
)

/** Everything the Systems screen remembers, saved as systems_look.json. */
@Serializable
data class LibraryPrefs(
    val shelf: ShelfLook = ShelfLook(),
    /** Null uses the player's own platform order, as for a manually ordered collection. */
    val sort: SystemSort? = SystemSort.Maker,
    val perSystem: Map<String, SystemPrefs> = emptyMap(),
    /** Whether favourites, what was played last and the player's collections stand in front of the platforms. */
    val groups: Boolean = true,
    /** How games look on a platform that was never changed by itself. */
    val games: ShelfLook = ShelfLook(),
    /** The screen single games open on, where that differs from their platform. */
    val gameScreens: Map<String, PlatformScreen> = emptyMap(),
    /** Platform IDs, retained even while using an automatic sort or a different ROM folder. */
    val platformOrder: List<String> = emptyList(),
    /** Shelf visibility only. Hidden platforms keep their games, settings and order slots. */
    val hiddenPlatforms: Set<String> = emptySet(),
) {
    /** Platforms are one large square after the other until the player picks another view. */
    val shelfView: LibraryView get() = shelf.view ?: LibraryView.Carousel

    // A saved shelf with untouched logo switches follows the parent, even after an upgrade.
    val gameDefaults: ShelfLook get() = games.follow(shelf)

    private fun ShelfLook.follow(parent: ShelfLook): ShelfLook =
        if (marqueeScreen == null && marquee && rowLogo && parent.destination != MarqueeScreen.Both)
            copy(marqueeScreen = parent.destination) else this

    fun of(systemId: String): SystemPrefs {
        val own = perSystem[systemId] ?: return SystemPrefs(look = gameDefaults)
        val look = own.look.follow(gameDefaults)
        return if (look === own.look) own else own.copy(look = look)
    }

    fun withMarqueeScreen(screen: MarqueeScreen): LibraryPrefs =
        copy(shelf = shelf.copy(marqueeScreen = screen)).withEvery { it.copy(marqueeScreen = screen) }

    fun with(systemId: String, change: (SystemPrefs) -> SystemPrefs): LibraryPrefs =
        copy(perSystem = perSystem + (systemId to change(of(systemId))))

    /** Changes the games of every platform at once. Whatever else a platform has of its own stays. */
    fun withEvery(change: (ShelfLook) -> ShelfLook): LibraryPrefs =
        copy(games = change(games), perSystem = perSystem.mapValues { (_, own) -> own.copy(look = change(own.look)) })

    fun withScreen(gameId: String, screen: PlatformScreen?): LibraryPrefs =
        copy(gameScreens = if (screen == null) gameScreens - gameId else gameScreens + (gameId to screen))

    /** The screen a game opens on: its own, or else that of its platform. */
    fun screenOf(systemId: String, gameId: String): PlatformScreen? = gameScreens[gameId] ?: of(systemId).playOn

    /** The order of a shelf. Null for one that comes in an order of its own: played last, or the one the player gave it. */
    fun sortOf(systemId: String): GameSort? = of(systemId).let { saved ->
        when {
            !isGroup(systemId) -> saved.sort
            saved.groupSort != null -> saved.groupSort
            systemId == FAVOURITES_GROUP -> GameSort.Name
            else -> null
        }
    }

    fun withSort(systemId: String, sort: GameSort?): LibraryPrefs =
        with(systemId) { if (isGroup(systemId)) it.copy(groupSort = sort) else it.copy(sort = sort ?: GameSort.Name) }

    /** Games follow the view the player picked for platforms until this system gets one of its own. With neither they are a grid. */
    fun viewOf(systemId: String): LibraryView = of(systemId).look.view ?: shelf.view ?: LibraryView.Grid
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
