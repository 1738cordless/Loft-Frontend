package dev.cordless.loft.ui.screens.systems

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.data.scrape.MediaKind
import java.io.File

/** Stable candidate id, local thumbnail and width / height. Without a file it is still on its way, unless it [isLost]. */
internal data class ArtTile(val id: String, val label: String, val file: File?, val aspect: Float, val isLost: Boolean = false)

/** Wide pictures need wide boxes, so fewer of them stand in a row. */
internal fun galleryColumns(kind: MediaKind): Int = if (kind == MediaKind.Hero || kind == MediaKind.Logo) 2 else 4

/** The one shape all boxes of a gallery have. Covers come in several shapes, so the most common one decides. */
internal fun cellAspect(kind: MediaKind, found: List<Float>): Float = when (kind) {
    MediaKind.Cover -> shelfAspect(COVER, found.filter { it.isFinite() && it > 0f }, found.size).coerceAtMost(1f)
    MediaKind.Hero, MediaKind.Logo -> WIDE
    else -> 1f
}

private const val COVER = 2f / 3f
private const val WIDE = 1.9f

/** One session cursor. Only the hands view scrolls; the stage reads [focused]. */
internal class GalleryState(internal val columns: Int = 4) {
    internal var items by mutableStateOf(emptyList<ArtTile>())
        private set
    internal var index by mutableIntStateOf(0)
        private set
    private var column = 0
    val focused: ArtTile? get() = items.getOrNull(index)

    fun update(tiles: List<ArtTile>) {
        val id = focused?.id
        val next = tiles.distinctBy { it.id }
        val match = next.indexOfFirst { it.id == id }
        val target = if (match >= 0) match else index.coerceAtMost(next.lastIndex).coerceAtLeast(0)
        if (target != index || match < 0) column = target % columns
        items = next
        index = target
    }

    fun focus(id: String) {
        val target = items.indexOfFirst { it.id == id }
        if (target < 0) return
        column = target % columns
        index = target
    }

    /** True only for a cursor change. The host handles Open, Back and edge feedback. */
    fun move(action: PadAction): Boolean {
        val start = index - index % columns
        val target = when (action) {
            PadAction.Left -> if (index > start) index - 1 else return false
            PadAction.Right -> if (index + 1 < start + columns) index + 1 else return false
            PadAction.Up -> start - columns + column
            PadAction.Down -> {
                if (start + columns >= items.size) return false
                minOf(start + columns + column, items.lastIndex)
            }
            else -> return false
        }
        if (target !in items.indices) return false
        if (action == PadAction.Left || action == PadAction.Right) column = target % columns
        index = target
        return true
    }
}
