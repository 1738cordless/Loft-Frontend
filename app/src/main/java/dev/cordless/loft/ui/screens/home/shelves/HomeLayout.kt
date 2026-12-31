package dev.cordless.loft.ui.screens.home.shelves

import androidx.annotation.StringRes
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.R
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.LaunchPreference
import dev.cordless.loft.ui.components.get
import java.util.UUID
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** How many shelf cells a tile covers. The same four for every app and widget. */
@Serializable(TileSizeSerializer::class)
enum class TileSize(val cols: Int, val rows: Int, @param:StringRes val label: Int) {
    Small(1, 1, R.string.home_size_small),
    Tall(1, 2, R.string.home_size_tall),
    Wide(2, 1, R.string.home_size_wide),
    Large(2, 2, R.string.home_size_large),
    ;

    val cells get() = cols * rows

    /** The largest of [supported] that stands on a shelf [rows] tall without being wider than this. */
    fun fittedTo(rows: Int, supported: List<TileSize>): TileSize {
        if (this in supported && this.rows <= rows) return this
        val standing = supported.filter { it.rows <= rows }
        return standing.filter { it.cols <= cols }.maxByOrNull { it.cells }
            ?: standing.minByOrNull { it.cells }
            ?: Small
    }
}

/** Loft 0.1 had one size more, which is a big tile now. Anything else unknown becomes a small one. */
object TileSizeSerializer : KSerializer<TileSize> {
    override val descriptor = PrimitiveSerialDescriptor("TileSize", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: TileSize) = encoder.encodeString(value.name)
    override fun deserialize(decoder: Decoder): TileSize {
        val name = decoder.decodeString()
        return TileSize.entries.firstOrNull { it.name == name } ?: if (name == "Huge") TileSize.Large else TileSize.Small
    }
}

/** Until Loft has its own keyboard, a shelf picks its name from these. */
@Serializable
enum class ShelfName(@param:StringRes val label: Int) {
    RightNow(R.string.home_shelf_right_now),
    MyApps(R.string.home_shelf_my_apps),
    Favourites(R.string.home_shelf_favourites),
    QuickPicks(R.string.home_shelf_quick_picks),
    Tonight(R.string.home_shelf_tonight),
    Widgets(R.string.home_shelf_widgets),
    WatchAndListen(R.string.home_shelf_watch_and_listen),
    Tools(R.string.home_shelf_tools),
}

/**
 * One thing on a shelf. [size] is what the player asked for: on a short shelf a large tile is drawn
 * smaller, and it is large again when the shelf grows back.
 */
@Serializable
data class GamePin(val id: String, val systemId: String, val title: String) {
    companion object { const val WIDGET = "game" }
}

/** A platform or collection. [id] is that of its shelf, and [title] only for the time after it is gone. */
@Serializable
data class ShelfPin(val id: String, val title: String) {
    companion object { const val WIDGET = "shelf" }
}

@Serializable
data class Tile(
    val id: String,
    val widget: String,
    val size: TileSize = TileSize.Small,
    val app: AppRef? = null,
    /** Null follows Loft's launch-screen setting. */
    val opensOn: LaunchPreference? = null,
    val picture: String? = null,
    val game: GamePin? = null,
    val shelf: ShelfPin? = null,
)

@Serializable
data class Shelf(
    val id: String,
    val name: ShelfName = ShelfName.QuickPicks,
    val rows: Int = 1,
    val tiles: List<Tile> = emptyList(),
)

/** Absolute slot numbers preserve the gaps a player leaves between pins. [seeded] is set once Loft has offered a first arrangement. */
@Serializable
data class GridLayout(val enabled: Boolean = true, val pins: Map<Int, Tile> = emptyMap(), val seeded: Boolean = false)

@Serializable
data class HomeLayout(
    val version: Int = CURRENT_VERSION,
    val shelves: List<Shelf> = emptyList(),
    val grid: GridLayout = GridLayout(),
) {
    fun tile(id: String): Tile? = shelves.firstNotNullOfOrNull { shelf -> shelf.tiles.firstOrNull { it.id == id } }
    fun shelfOf(tileId: String): Shelf? = shelves.firstOrNull { shelf -> shelf.tiles.any { it.id == tileId } }

    companion object {
        const val CURRENT_VERSION = 2
    }
}

/** Gives a tile a new size. A shelf that is too short for it grows, so every size can always be chosen. */
fun HomeLayout.resized(tileId: String, size: TileSize): HomeLayout = copy(
    shelves = shelves.map { shelf ->
        if (shelf.tiles.none { it.id == tileId }) {
            shelf
        } else {
            shelf.copy(
                rows = maxOf(shelf.rows, size.rows),
                tiles = shelf.tiles.map { if (it.id == tileId) it.copy(size = size) else it },
            )
        }
    },
)

fun newId(): String = UUID.randomUUID().toString()

/** Repairs a saved layout: unknown widgets and repeated ids are dropped, legacy v1 defaults migrate, and there is always a shelf. */
fun HomeLayout.repaired(knows: (Tile) -> Boolean): HomeLayout {
    val seen = mutableSetOf<String>()
    val migrateLegacyTop = version < HomeLayout.CURRENT_VERSION
    val kept = shelves.filter { seen.add(it.id) }.map { shelf ->
        shelf.copy(
            rows = shelf.rows.coerceIn(1, MAX_ROWS),
            tiles = shelf.tiles
                .filter { it.id != ADD_TILE && knows(it) && seen.add(it.id) }
                .map { tile ->
                    // In v1 (0.2.0), opensOn defaulted to Top and was always written to JSON.
                    // Clear that legacy default on upgrade so existing tiles follow Ask every time,
                    // while preserving explicit Bottom overrides.
                    if (migrateLegacyTop && tile.opensOn == LaunchPreference.Top) tile.copy(opensOn = null) else tile
                },
        )
    }
    return copy(
        version = HomeLayout.CURRENT_VERSION,
        shelves = kept.ifEmpty { listOf(Shelf(newId(), ShelfName.MyApps)) },
    )
}

const val MAX_ROWS = 2

/** The "Add" tile at the end of every shelf. It is placed by the packer and never saved. */
const val ADD_TILE = "add"
