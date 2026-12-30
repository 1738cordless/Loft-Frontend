package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.data.catalog.PlayOn
import dev.cordless.loft.data.catalog.SystemMark
import kotlinx.serialization.Serializable

@Serializable
enum class LibraryView { Carousel, Cross, Grid }

@Serializable
enum class CoverGap { Close, Normal, Wide }

@Serializable
enum class SystemSort { Maker, Name, MostGames }

@Serializable
enum class GameSort { Name, NameReversed, FavouritesFirst }

@Serializable
enum class ArtKind { Cover, Background, Logo, Screenshot }

/** How one shelf of covers is drawn. The row of systems has one, and so does each system. */
@Serializable
data class ShelfLook(
    /** Null until the player picks one, so a system can follow the view it was opened from. */
    val view: LibraryView? = null,
    val size: Int = DEFAULT_SIZE,
    val gap: CoverGap = CoverGap.Normal,
    // Every cover carries its own name until real art replaces it, so a title under it would repeat it.
    val titles: Boolean = false,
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
    /** Null while the player is happy with what the system suggests. */
    val playOn: PlayOn? = null,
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
) {
    val shelfView: LibraryView get() = shelf.view ?: LibraryView.Carousel

    fun of(systemId: String): SystemPrefs = perSystem[systemId] ?: SystemPrefs()

    fun with(systemId: String, change: (SystemPrefs) -> SystemPrefs): LibraryPrefs =
        copy(perSystem = perSystem + (systemId to change(of(systemId))))

    /** The cross shows systems and games together, so its games stay in it unless told otherwise. */
    fun viewOf(systemId: String): LibraryView = of(systemId).look.view
        ?: if (shelfView == LibraryView.Cross) LibraryView.Cross else LibraryView.Carousel
}
