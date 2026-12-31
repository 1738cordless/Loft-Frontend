package dev.cordless.loft.ui.screens.library

import android.text.format.Formatter
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.scrape.ArtRoom
import dev.cordless.loft.data.scrape.ArtUse
import dev.cordless.loft.data.scrape.artUse
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.widgets.IconPoster
import dev.cordless.loft.ui.screens.home.widgets.PosterWords
import dev.cordless.loft.ui.screens.home.widgets.lookOf
import dev.cordless.loft.ui.screens.playtime.Board
import dev.cordless.loft.ui.screens.systems.ShelfPaper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.sample
import kotlinx.coroutines.launch

/** How much room the pictures of games take on this device, and a way to get it back. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
internal class PicturesPage(private val app: AppContainer) {
    private val session get() = app.session
    private val artwork = app.library.artwork
    var use by mutableStateOf(ArtUse())
        private set
    private var isAway by mutableStateOf(false)
    private var limit by mutableIntStateOf(app.settings.state.value.mediaLimitMb)

    init {
        app.main.launch {
            // While pictures come in, it is enough to count them now and then.
            artwork.volume.flatMapLatest { it?.cache?.state?.sample(COUNT_EVERY) ?: flowOf(emptyMap()) }
                .map { artUse(it.values) }.flowOn(Dispatchers.Default).collect { use = it }
        }
        app.main.launch { combine(artwork.unavailable, artwork.volume) { out, volume -> out && volume == null }.collect { isAway = it } }
        app.main.launch { app.settings.state.collect { limit = it.mediaLimitMb } }
    }

    fun open(back: () -> Unit = {}): PadResult {
        lateinit var page: MenuSpec
        page = MenuSpec(
            face = { SheetFace(text(R.string.pictures_title), hue = BoxHues.Art, poster = { row -> Poster(row) }, fillsStage = true) }, onClosed = back,
        ) { rows { session.openMenu(page) } }
        session.openMenu(page)
        return PadResult.Opened
    }

    fun sizeOf(bytes: Long): UiText = text(Formatter.formatShortFileSize(app.context, bytes))

    fun measures(): List<Measure> {
        val most = use.systems.firstOrNull()?.second?.bytes ?: return emptyList()
        return use.systems.mapNotNull { (id, room) ->
            app.library.systems.firstOrNull { it.id == id }?.let {
                Measure(id, text(it.shortName), sizeOf(room.bytes), room.bytes.toFloat() / maxOf(most, 1), app.library.lookOf(id))
            }
        }
    }

    private fun rows(here: () -> Unit): List<RowItem> = buildList {
        if (use.total.files > 0) {
            add(RowItem.Action(
                ALL, sizeOf(use.total.bytes), text(R.string.pictures_all_about), R.drawable.ic_image, value = counted(R.plurals.pictures, use.total.files),
                hue = BoxHues.Art, span = BoxSpan.Big,
            ) { clear(null, here) })
        } else {
            add(RowItem.Action(
                "none", text(if (isAway) R.string.pictures_away else R.string.pictures_none), text(if (isAway) R.string.pictures_away_about else R.string.pictures_none_about),
                R.drawable.ic_image, hue = BoxHues.Art, span = BoxSpan.Big,
            ) { PadResult.Edge })
        }
        val steps = (LIMITS + limit).distinct().sorted()
        add(RowItem.Choice(
            "limit", text(R.string.pictures_limit), text(R.string.pictures_limit_about), R.drawable.ic_sdcard,
            options = steps.map { sizeOf(it * GIGABYTE / 1024) }, selected = steps.indexOf(limit), hue = BoxHues.Art, span = BoxSpan.Wide,
        ) { place ->
            app.settings.update { it.copy(mediaLimitMb = steps[place]) }
            app.io.launch { artwork.trim() }
        })
        use.systems.forEach { (id, room) ->
            val system = app.library.systems.firstOrNull { it.id == id } ?: return@forEach
            add(RowItem.Action(
                id, text(system.shortName), text(R.string.pictures_one_about), value = sizeOf(room.bytes), hue = BoxHues.Art, span = BoxSpan.Wide,
                mark = { size -> PlatformMark(app.library.lookOf(id), size) },
            ) { clear(id, here) })
        }
    }

    /** Asks first. The pictures the player chose have a box of their own, so they never go by accident. */
    private fun clear(systemId: String?, back: () -> Unit): PadResult {
        fun go(withPlayers: Boolean): PadResult {
            app.io.launch { artwork.clear(systemId, withPlayers) }
            back()
            return PadResult.ToggledOff
        }
        val name = systemId?.let { id -> app.library.systems.firstOrNull { it.id == id }?.shortName }
        session.openMenu(MenuSpec({
            SheetFace(
                if (name == null) text(R.string.pictures_ask_all) else text(R.string.pictures_ask, name), hue = BoxHues.Art,
                poster = { Poster(systemId ?: ALL) }, fillsStage = true,
            )
        }, onClosed = back) {
            val room = use.of(systemId)
            buildList {
                add(RowItem.Action("keep", text(R.string.pictures_keep), text(R.string.pictures_keep_about), R.drawable.ic_check, hue = BoxHues.Art, span = BoxSpan.Wide) {
                    session.closeMenu()
                    PadResult.WentBack
                })
                if (room.clearable > 0) {
                    add(RowItem.Action(
                        "clear", text(R.string.pictures_clear), text(if (room.own > 0) R.string.pictures_clear_most_about else R.string.pictures_clear_about),
                        R.drawable.ic_trash, value = sizeOf(room.clearableBytes), isDanger = true, span = BoxSpan.Wide,
                    ) { go(withPlayers = false) })
                }
                if (room.own > 0) {
                    add(RowItem.Action(
                        "clear own", text(R.string.pictures_clear_own), text(R.string.pictures_clear_own_about),
                        R.drawable.ic_trash, value = sizeOf(room.bytes), isDanger = true, span = BoxSpan.Wide,
                    ) { go(withPlayers = true) })
                }
            }
        })
        return PadResult.Opened
    }

    @Composable
    private fun Poster(row: String?) = TakeTurns(row?.takeIf { id -> use.systems.any { it.first == id } } ?: ALL, Modifier.fillMaxSize(), Alignment.Center) { shown ->
        val room = use.of(shown.takeIf { it != ALL })
        when {
            shown != ALL -> {
                ShelfPaper(shown)
                PosterWords(sizeOf(room.bytes).get(), linesOf(room).get())
            }
            room.files == 0 -> {
                Scene(BoxHues.Art)
                IconPoster(
                    R.drawable.ic_image, text(if (isAway) R.string.pictures_away else R.string.pictures_none).get(),
                    text(if (isAway) R.string.pictures_away_about else R.string.pictures_none_about).get(), BoxHues.Art,
                )
            }
            else -> {
                Scene(BoxHues.Art)
                Board { MeasureBoard(measures(), R.drawable.ic_image) }
                PosterWords(sizeOf(room.bytes).get(), linesOf(room).get())
            }
        }
    }

    @Composable
    private fun linesOf(room: ArtRoom): UiText {
        val all = counted(R.plurals.pictures, room.files)
        return if (room.own == 0) all else text(R.string.home_two_facts, all.get(), text(R.string.pictures_own, room.own).get())
    }

    private companion object {
        const val ALL = "all"
        const val GIGABYTE = 1_000_000_000L
        const val COUNT_EVERY = 400L
        val LIMITS = listOf(1024, 2048, 4096, 8192, 16384)
    }
}
