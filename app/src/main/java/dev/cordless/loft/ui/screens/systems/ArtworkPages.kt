package dev.cordless.loft.ui.screens.systems

import android.net.Uri
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.scrape.Answer
import dev.cordless.loft.data.scrape.ArtworkTarget
import dev.cordless.loft.data.scrape.Candidate
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.MediaOption
import dev.cordless.loft.data.scrape.ScrapeProblem
import dev.cordless.loft.data.scrape.availableArt
import dev.cordless.loft.dual.LoftActivity
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.theme.Loft
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

internal val MediaKind.displayName: Int get() = when (this) {
    MediaKind.Cover -> R.string.find_cover
    MediaKind.Icon -> R.string.find_icon
    MediaKind.Logo -> R.string.find_marquee
    MediaKind.Hero -> R.string.find_background
    else -> R.string.systems_artwork
}

internal val MediaKind.symbol: Int get() = when (this) {
    MediaKind.Cover -> R.drawable.ic_art
    MediaKind.Icon -> R.drawable.ic_app
    MediaKind.Logo -> R.drawable.ic_rename
    else -> R.drawable.ic_image
}

internal val ScrapeProblem.messageId: Int get() = when (this) {
    ScrapeProblem.NeedsAccount, ScrapeProblem.AccountRefused, ScrapeProblem.Off -> R.string.find_key
    ScrapeProblem.Offline, ScrapeProblem.TimedOut -> R.string.find_offline
    ScrapeProblem.NoSpace, ScrapeProblem.CacheFull -> R.string.find_full
    ScrapeProblem.NotFound, ScrapeProblem.NotAvailable -> R.string.find_none
    ScrapeProblem.TooLarge -> R.string.find_size
    ScrapeProblem.Busy, ScrapeProblem.QuotaReached -> R.string.find_wait
    else -> R.string.find_failed
}

/** One shared page stack for online choices and offline files. No network request is made by rendering it. */
internal class ArtworkPages(private val app: AppContainer) {
    private val session get() = app.session
    private val library get() = app.library.artwork
    private var pending: ((Uri) -> Unit)? = null
    val queue = ArtworkQueue(app)

    private fun current(page: MenuSpec) = session.menuOpen && session.menu === page
    private fun show(page: MenuSpec): PadResult {
        session.openMenu(page)
        return PadResult.Opened
    }

    private fun go(id: String, label: UiText, icon: Int, about: UiText? = null, run: () -> Unit) =
        RowItem.Action(id, label, about, icon, goesDeeper = true) { run(); PadResult.Opened }

    fun item(target: ArtworkTarget, back: () -> Unit) {
        lateinit var page: MenuSpec
        fun reload() { item(target, back) }
        page = MenuSpec({
            SheetFace(text(R.string.systems_artwork), text(target.title), poster = { row ->
                val kind = availableArt.firstOrNull { it.name == row }
                LibraryPicture(target.id, if (kind == null) availableArt else listOf(kind), Modifier.fillMaxSize()) {
                    IconPlate(kind?.symbol ?: R.drawable.ic_art, Loft.colors.accent, dev.cordless.loft.ui.theme.Size.feature)
                }
            })
        }, onClosed = back) {
            val images = library.volume.value?.cache?.state?.value.orEmpty()
            buildList {
                for (kind in availableArt) {
                    val image = images[MediaKey(target.id, kind)]
                    val info = image?.let { text(R.string.find_dimensions, it.width, it.height) }
                    add(RowItem.Action(kind.name, text(kind.displayName), text(R.string.find_one_help), kind.symbol,
                        value = info, goesDeeper = true) { kind(target, kind, ::reload); PadResult.Opened })
                }
                if (!target.platform) {
                    add(go("batch", text(R.string.find_game), R.drawable.ic_download, text(R.string.find_bulk_help)) {
                        queue.game(target, ::reload)
                    })
                }
                add(accountRow())
            }
        }
        show(page)
    }

    private fun accountRow() = go("account", text(R.string.find_account), R.drawable.ic_shield, text(R.string.find_account_help)) {
        session.openArtSettings()
    }

    private fun kind(target: ArtworkTarget, slot: MediaKind, back: () -> Unit) {
        val image = library.volume.value?.cache?.state?.value?.get(MediaKey(target.id, slot))
        lateinit var page: MenuSpec
        fun returnHere() { show(page) }
        page = MenuSpec({
            SheetFace(text(slot.displayName), text(target.title), art = { size ->
                LibraryPicture(target.id, listOf(slot), Modifier.size(size)) { IconPlate(slot.symbol, Loft.colors.accent, size) }
            }, poster = {
                LibraryPicture(target.id, listOf(slot), Modifier.fillMaxSize()) {
                    IconPlate(slot.symbol, Loft.colors.accent, dev.cordless.loft.ui.theme.Size.feature)
                }
            })
        }, onClosed = back) {
            buildList {
                if (app.artAccount.canScrape) {
                    add(go("search", text(R.string.find_search), R.drawable.ic_download, text(R.string.find_search_help, target.title)) {
                        search(target, slot, target.title, ::returnHere, back)
                    })
                } else add(accountRow())
                add(go("local", text(R.string.find_local), R.drawable.ic_image, text(R.string.find_local_help)) {
                    pick(false, ::returnHere) { uri ->
                        busy(text(R.string.find_saving), ::returnHere, { library.local(target, slot, uri) }) { back() }
                    }
                })
                if (image != null) add(RowItem.Action("remove", text(R.string.find_remove), text(R.string.find_remove_help), R.drawable.ic_trash, isDanger = true) {
                    val store = library.volume.value ?: return@Action PadResult.Edge
                    confirm(text(R.string.find_confirm, app.context.getString(slot.displayName)), ::returnHere) {
                        busy(text(R.string.find_saving), ::returnHere, {
                            if (store !== library.volume.value) Answer.Failed(ScrapeProblem.NoSpace)
                            else {
                                store.cache.remove(target.id, slot)
                                store.cache.flush()
                                Answer.Found(Unit)
                            }
                        }) { back() }
                    }
                })
            }
        }
        show(page)
    }

    private fun search(target: ArtworkTarget, kind: MediaKind, name: String, back: () -> Unit, done: () -> Unit) {
        busy(text(R.string.find_searching), back, { library.search(target, name) }) { candidates ->
            if (candidates.isEmpty()) return@busy message(text(R.string.find_none), back)
            lateinit var results: MenuSpec
            results = MenuSpec(text(R.string.find_pick_match), onClosed = back) {
                candidates.distinctBy { it.id }.map { game ->
                    val label = game.titles.firstOrNull() ?: name
                    RowItem.Action(game.id, text(label), text(R.string.find_title_help), R.drawable.ic_art,
                        value = game.year?.let { text(it.toString()) }, goesDeeper = true) {
                        fun list() { show(results) }
                        busy(text(R.string.find_searching), ::list, { library.options(game, setOf(kind)) }) { options ->
                            val choices = options.filter { it.kind == kind }.distinctBy { it.address }
                            if (choices.isEmpty()) message(text(R.string.find_none), ::list)
                            else gallery(target, game, choices, ::list, done)
                        }
                        PadResult.Opened
                    }
                }
            }
            show(results)
        }
    }

    private fun gallery(target: ArtworkTarget, match: Candidate, options: List<MediaOption>, back: () -> Unit, done: () -> Unit) {
        val state = GalleryState()
        val slot = options.first().kind
        val files = mutableMapOf<String, File>()
        var loader: Job? = null
        val skipped = mutableSetOf<Int>()
        lateinit var page: MenuSpec
        fun refresh() {
            state.update(options.mapIndexed { i, option ->
                val caption = if (option.width > 0 && option.height > 0) app.context.getString(R.string.find_dimensions, option.width, option.height)
                    else app.context.getString(slot.displayName)
                ArtTile(i.toString(), caption, files[i.toString()], if (option.height > 0 && option.width > 0) option.width.toFloat() / option.height else 1f)
            })
        }
        fun clear() {
            loader?.cancel()
            val paths = files.values.toList()
            app.io.launch { paths.forEach { it.delete() } }
        }
        fun fill() {
            show(page)
            loader = app.main.launch {
                var error: ScrapeProblem? = null
                while (current(page)) {
                    val index = options.indices.filter { it.toString() !in files && it !in skipped }
                        .minByOrNull { kotlin.math.abs(it - state.index) } ?: break
                    val answer = library.preview(options[index])
                    ensureActive()
                    when (answer) {
                        is Answer.Failed -> {
                            error = answer.problem
                            if (answer.problem.stopsRun) break
                            skipped.add(index)
                        }
                        is Answer.Found -> {
                            files[index.toString()] = answer.value
                            state.update(state.items.mapIndexed { i, tile -> if (i == index) tile.copy(file = answer.value) else tile })
                        }
                    }
                }
                if (files.isEmpty() && current(page)) message(text(error?.messageId ?: R.string.find_none), back)
            }
        }
        fun choose(tile: ArtTile?): PadResult {
            if (!current(page) || tile?.file == null) return PadResult.Quiet
            val option = options.getOrNull(tile.id.toInt()) ?: return PadResult.Edge
            loader?.cancel()
            return confirm(text(R.string.find_use, app.context.getString(slot.displayName)), ::fill, tile) {
                busy(text(R.string.find_saving), ::fill, { library.select(target, match, option) }) {
                    clear()
                    done()
                }
            }
        }
        refresh()
        page = MenuSpec(
            face = { SheetFace(text(slot.displayName), text(match.titles.firstOrNull() ?: target.title), poster = { ArtPreview(state.focused) }) },
            onClosed = { clear(); back() },
            custom = { modifier, finish -> ArtGallery(state, { finish(choose(it)) }, modifier) },
            onInput = { event -> when {
                event.action.isDirection -> if (state.move(event.action)) PadResult.Moved else PadResult.Edge
                event.action == PadAction.Open -> choose(state.focused)
                else -> PadResult.Ignored
            } },
        ) { emptyList() }
        fill()
    }

    private fun confirm(title: UiText, back: () -> Unit, tile: ArtTile? = null, accept: () -> Unit): PadResult =
        show(MenuSpec({ SheetFace(title, poster = if (tile == null) null else ({ _ -> ArtPreview(tile) })) }, onClosed = back) {
            listOf(
                RowItem.Action("cancel", text(R.string.art_cancel)) { session.closeMenu(); PadResult.WentBack },
                RowItem.Action("accept", title, icon = if (tile == null) R.drawable.ic_trash else R.drawable.ic_check, isDanger = tile == null) {
                    accept()
                    PadResult.Selected
                },
            )
        })

    private fun <T> busy(label: UiText, back: () -> Unit, operation: suspend () -> Answer<T>, note: () -> UiText? = { null }, done: (T) -> Unit) {
        var work: Job? = null
        val waiting = MenuSpec({ SheetFace(label, note()) }, onClosed = { work?.cancel(); back() }) {
            listOf(RowItem.Action("back", text(R.string.art_cancel)) { session.closeMenu(); PadResult.WentBack })
        }
        show(waiting)
        work = app.main.launch {
            val result = try { operation() }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { Answer.Failed(ScrapeProblem.BadAnswer) }
            if (current(waiting)) when (result) {
                is Answer.Found -> done(result.value)
                is Answer.Failed -> message(text(result.problem.messageId), back)
            }
        }
    }

    private fun message(label: UiText, back: () -> Unit) {
        show(MenuSpec(label, onClosed = back) {
            listOf(RowItem.Action("return", text(R.string.hint_back)) { session.closeMenu(); PadResult.WentBack })
        })
    }

    private fun pick(folder: Boolean, back: () -> Unit, onPicked: (Uri) -> Unit) {
        if (pending != null) return
        pending = onPicked
        if ((app.host as? LoftActivity)?.chooseArtwork(folder) != true) {
            pending = null
            message(text(R.string.library_picker_missing), back)
        }
    }

    fun picked(uri: Uri?) {
        val result = pending
        pending = null
        if (uri != null && uri.scheme == "content") result?.invoke(uri)
    }

    fun importFolder() {
        pick(true, {}) { uri ->
            var line by mutableStateOf(text(R.string.find_reading))
            busy(text(R.string.find_import), {}, {
                val report = library.import(uri) { current, total -> line = text(R.string.find_count, current, total) }
                report.problem?.let { Answer.Failed(it) } ?: Answer.Found(report)
            }, note = { line }) { result ->
                message(text(R.string.find_imported, result.stored, result.skipped, result.failed), {})
            }
        }
    }
}
