package dev.cordless.loft.ui.screens.home.widgets

import androidx.annotation.StringRes
import androidx.compose.ui.unit.coerceAtLeast
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction.Left
import dev.cordless.loft.core.input.PadAction.Right
import dev.cordless.loft.core.settings.JsonStore
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.Serializable

/** Which part of a picture stays in sight when it does not have the shape of its tile. */
@Serializable
enum class PicturePart(@param:StringRes val label: Int, val x: Float, val y: Float) {
    Middle(R.string.picture_part_middle, 0.5f, 0.5f),
    Top(R.string.picture_part_top, 0.5f, 0f),
    Bottom(R.string.picture_part_bottom, 0.5f, 1f),
    Left(R.string.picture_part_left, 0f, 0.5f),
    Right(R.string.picture_part_right, 1f, 0.5f),
}

/** How a picture stands on the top screen: in a frame on the theme, or from edge to edge. */
@Serializable
enum class PictureStage(@param:StringRes val label: Int) { Framed(R.string.picture_stage_framed), Full(R.string.picture_stage_full) }

/** How one tile shows its pictures. The [first] is the one the tile itself remembers; the others take turns with it. */
@Serializable
data class PictureLook(
    val first: String = "",
    val more: List<String> = emptyList(),
    /** Seconds until the next one. */
    val pace: Int = 10,
    val whole: Boolean = false,
    val part: PicturePart = PicturePart.Middle,
    /** A mat around the picture, like a photo on a wall. */
    val mat: Boolean = false,
    val stage: PictureStage = PictureStage.Framed,
    val caption: String = "",
) {
    companion object {
        /** All pictures of one tile together. */
        const val MOST = 12
        const val LONGEST_CAPTION = 32
        val Paces = listOf(5, 10, 30, 60, 300)
    }
}

/** Every [PictureLook] by the id of its tile, kept apart from the layout so a tile from before it still opens as it was. */
internal class PictureLooks(file: File) {
    @Serializable
    data class Book(val looks: Map<String, PictureLook> = emptyMap())

    private val store = JsonStore(file, Book.serializer(), Book(), CoroutineScope(SupervisorJob() + Dispatchers.IO))

    /** [picture] is what the tile remembers. A new one in its place keeps the look and the others. */
    fun of(tileId: String, picture: String?): PictureLook = lookFor(store.value, tileId, picture)

    fun change(tileId: String, picture: String?, to: (PictureLook) -> PictureLook) =
        store.update { it.copy(looks = it.looks + (tileId to to(lookFor(it, tileId, picture)))) }

    /** The tile remembers another picture now. */
    fun renewed(tileId: String, picture: String) {
        if (tileId in store.value.looks) change(tileId, picture) { it }
    }

    fun takesTurns(picture: String) = store.value.looks.values.any { it.first == picture && it.more.isNotEmpty() }

    /** Forgets the tiles that are gone and says which other pictures are still needed. */
    suspend fun sweep(used: Set<String>): Set<String> {
        store.awaitLoaded()
        val kept = keptLooks(store.value, used)
        if (kept != store.value) store.update { kept }
        return kept.looks.values.flatMapTo(mutableSetOf()) { it.more }
    }
}

internal fun lookFor(book: PictureLooks.Book, tileId: String, picture: String?) = (book.looks[tileId] ?: PictureLook()).copy(first = picture.orEmpty())

internal fun keptLooks(book: PictureLooks.Book, used: Set<String>) = PictureLooks.Book(book.looks.filterValues { it.first in used })

/** Which of [count] pictures has its turn. Everything that shows them reads the same clock, so both screens agree. */
internal fun turnOf(count: Int, pace: Int, now: Long): Int = if (count < 2) 0 else (now / (pace.coerceAtLeast(1) * 1000L) % count).toInt()

/** How long until the next turn. */
internal fun untilNext(pace: Int, now: Long): Long = (pace.coerceAtLeast(1) * 1000L).let { it - now % it }
