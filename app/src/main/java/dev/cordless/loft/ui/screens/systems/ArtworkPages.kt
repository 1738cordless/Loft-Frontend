package dev.cordless.loft.ui.screens.systems

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.data.scrape.Answer
import dev.cordless.loft.data.scrape.ArtSource
import dev.cordless.loft.data.scrape.ArtworkTarget
import dev.cordless.loft.data.scrape.Candidate
import dev.cordless.loft.data.scrape.MediaKey
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.data.scrape.MediaOption
import dev.cordless.loft.data.scrape.ScrapeProblem
import dev.cordless.loft.data.scrape.availableArt
import dev.cordless.loft.data.scrape.platformArtId
import dev.cordless.loft.dual.LoftActivity
import dev.cordless.loft.loft
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.SmallCard
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.widgets.FramedArt
import dev.cordless.loft.ui.screens.home.widgets.lookOf
import dev.cordless.loft.ui.screens.search.typePage
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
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
    MediaKind.Logo -> R.drawable.ic_monitor
    else -> R.drawable.ic_image
}

internal val ScrapeProblem.messageId: Int get() = when (this) {
    ScrapeProblem.NeedsAccount, ScrapeProblem.Off -> R.string.find_key
    ScrapeProblem.AccountRefused -> R.string.find_refused
    ScrapeProblem.Offline, ScrapeProblem.TimedOut -> R.string.find_offline
    ScrapeProblem.NoSpace, ScrapeProblem.CacheFull -> R.string.find_full
    ScrapeProblem.NotFound, ScrapeProblem.NotAvailable -> R.string.find_none
    ScrapeProblem.TooLarge -> R.string.find_size
    ScrapeProblem.Busy, ScrapeProblem.QuotaReached -> R.string.find_wait
    else -> R.string.find_failed
}

// Both providers can return the same ID. Scope focus and retained gallery painters to the match.
private val Candidate.matchId get() = "${source.name}:$id"
internal fun Candidate.galleryTileId(index: Int) = "$matchId:$index"

internal fun Candidate.galleryChoices(kind: MediaKind, options: List<MediaOption>) =
    options.filter { it.source == source && it.kind == kind }.distinctBy { it.address }

// Don't request pictures until the player picks a provider or resolves an uncertain match.
internal fun List<Candidate>.initialGalleryMatch(automatic: Boolean): Candidate? = firstOrNull()?.takeIf { first ->
    automatic && first.isSameSystem != false && all { it.source == first.source }
}

private fun Candidate.matchDetails(): UiText {
    val provider = text(when (source) {
        ArtSource.SteamGridDb -> R.string.art_key
        ArtSource.IiDb -> R.string.iidb_name
        else -> R.string.systems_artwork
    })
    return year?.let { text(R.string.find_match_year, provider, it) } ?: provider
}

internal fun Candidate.matchRow(fallback: String, open: (Candidate) -> Unit) = RowItem.Action(
    matchId, text(titles.firstOrNull() ?: fallback), text(R.string.find_title_help),
    value = matchDetails(), hue = BoxHues.Art, span = BoxSpan.Wide,
) {
    open(this)
    PadResult.Opened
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
        RowItem.Action(id, label, about, icon, hue = BoxHues.Art, span = BoxSpan.Wide) { run(); PadResult.Opened }

    /** A saved picture fills its box; a marquee is shown whole, because its shape is the picture. */
    private fun slotArt(id: String, kind: MediaKind): @Composable () -> Unit = {
        if (kind == MediaKind.Logo) {
            Box(Modifier.fillMaxSize().background(Loft.colors.skyNear).padding(start = Space.x4, end = Space.x4, top = Space.x2, bottom = Space.x8)) {
                LibraryPicture(id, listOf(kind), Modifier.fillMaxSize())
            }
        } else {
            LibraryPicture(id, listOf(kind), Modifier.fillMaxSize(), ContentScale.Crop)
        }
    }

    /** One kind of art on the stage: backgrounds and marquees as they will look, anything else whole. */
    private fun slotFace(target: ArtworkTarget, title: UiText, kicker: UiText, fixed: MediaKind?) =
        SheetFace(title, kicker, BoxHues.Art, fillsStage = true, poster = { row ->
            val kind = fixed ?: availableArt.firstOrNull { it.name == row }
            if (kind == MediaKind.Cover || kind == MediaKind.Icon) {
                Scene(BoxHues.Art, band = false)
                Box(Modifier.fillMaxSize().padding(LocalStageInsets.current).padding(Space.x4), Alignment.Center) {
                    LibraryPicture(target.id, listOf(kind), Modifier.fillMaxSize()) { LoftsOwn(target) }
                }
            } else {
                ShelfPaper(target.systemId)
                ArtScene(target.id, target.title, "")
            }
        })

    /** What stands in for a picture that is still missing, just as the shelves show it. */
    @Composable
    private fun LoftsOwn(target: ArtworkTarget) = BoxWithConstraints(Modifier.fillMaxSize(), Alignment.Center) {
        val side = minOf(maxWidth, maxHeight, LargestStandIn)
        val look = LocalContext.current.loft.library.lookOf(target.systemId)
        if (target.id == platformArtId(target.systemId) && look.console != null) SmallCard(target.systemId, Loft.recipe, side, isHeld = false)
        else FramedArt(side) { inside -> GameFace(target.title, "", look.hue, look.icon, look.console, DpSize(inside, inside)) }
    }

    fun item(target: ArtworkTarget, back: () -> Unit) {
        lateinit var page: MenuSpec
        fun reload() { show(page) }
        page = MenuSpec({
            slotFace(target, text(R.string.systems_artwork), text(target.title), null)
        }, onClosed = back) {
            val images = library.volume.value?.cache?.state?.value.orEmpty()
            buildList {
                for (kind in availableArt) {
                    val image = images[MediaKey(target.id, kind)]
                    val info = image?.let { text(R.string.find_dimensions, it.width, it.height) }
                    add(RowItem.Action(
                        kind.name, text(kind.displayName), info ?: text(R.string.find_one_help), kind.symbol,
                        hue = BoxHues.Art, span = BoxSpan.Wide, art = image?.let { slotArt(target.id, kind) },
                    ) { kind(target, kind, ::reload); PadResult.Opened })
                }
                if (!target.platform) {
                    val help = if (queue.canScrape) R.string.find_bulk_help else R.string.find_key
                    add(go("batch", text(R.string.menu_all_art), R.drawable.ic_download, text(help)) {
                        queue.game(target, ::reload)
                    })
                }
                add(queue.accountRow())
            }
        }
        show(page)
    }

    private fun kind(target: ArtworkTarget, slot: MediaKind, back: () -> Unit) {
        val image = library.volume.value?.cache?.state?.value?.get(MediaKey(target.id, slot))
        lateinit var page: MenuSpec
        fun returnHere() { show(page) }
        page = MenuSpec({
            slotFace(target, text(slot.displayName), text(target.title), slot)
        }, onClosed = back) {
            buildList {
                if (queue.canScrape) {
                    add(go("search", text(R.string.find_search), R.drawable.ic_download, text(R.string.find_search_help, target.title)) {
                        search(target, slot, target.title, ::returnHere, back)
                    })
                } else add(queue.accountRow())
                add(go("local", text(R.string.find_local), R.drawable.ic_image, text(R.string.find_local_help)) {
                    pick(false, ::returnHere) { uri ->
                        busy(text(R.string.find_saving), ::returnHere, { library.local(target, slot, uri) }) { back() }
                    }
                })
                if (image != null) add(RowItem.Action("remove", text(R.string.find_remove), text(R.string.find_remove_help), R.drawable.ic_trash, isDanger = true, span = BoxSpan.Wide) {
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

    private fun search(
        target: ArtworkTarget, kind: MediaKind, name: String, back: () -> Unit, done: () -> Unit, automatic: Boolean = true,
    ) {
        // Stay on the gallery's neutral stage through both searches, not a full-screen Cancel icon.
        val searching = text(R.string.find_searching)
        val loading = SheetFace(searching, hue = BoxHues.Art, fillsStage = true, poster = {
            ArtPreview(null, kind, target, GalleryPreview.Loading)
        })
        busy(searching, back, { library.search(target, name, automatic) }, waitingFace = loading) { candidates ->
            lateinit var results: MenuSpec
            fun list() { show(results) }
            fun open(game: Candidate, previous: () -> Unit) {
                busy(searching, ::list, { library.options(target, game, setOf(kind)) }, waitingFace = loading) { options ->
                    val choices = game.galleryChoices(kind, options)
                    if (choices.isEmpty()) message(text(R.string.find_none), ::list)
                    else gallery(target, game, choices, candidates.any { it.source != game.source }, previous, ::list, done)
                }
            }
            val heading = if (candidates.isEmpty()) R.string.find_none else R.string.find_pick_match
            results = MenuSpec({ SheetFace(text(heading), text(name), BoxHues.Art) }, onClosed = back) {
                buildList {
                    add(go("search", text(R.string.find_edit_search), R.drawable.ic_search, text(R.string.find_search_help, name)) {
                        // typePage closes itself after save; start the next page from its close callback.
                        var submitted: String? = null
                        show(typePage(
                            app, name, 150, face = { SheetFace(text(R.string.find_search), text(it), BoxHues.Art) },
                            hint = R.string.find_edit_search, icon = R.drawable.ic_search, refusal = null,
                            back = {
                                val query = submitted
                                if (query == null) list() else search(target, kind, query, back, done, automatic = false)
                            },
                            sample = { IconPlate(R.drawable.ic_search, BoxHues.Art, Size.feature) },
                        ) { query ->
                            submitted = query.trim().takeIf { it.isNotEmpty() }
                            submitted != null
                        })
                    })
                    for (game in candidates) {
                        add(game.matchRow(name) { selected ->
                            if (!current(results)) return@matchRow
                            open(selected, ::list)
                        })
                    }
                }
            }
            val initial = candidates.initialGalleryMatch(automatic)
            if (initial == null) list() else open(initial, back)
        }
    }

    private fun gallery(
        target: ArtworkTarget, match: Candidate, options: List<MediaOption>, multipleSources: Boolean,
        back: () -> Unit, matches: () -> Unit, done: () -> Unit,
    ) {
        val slot = options.first().kind
        val state = GalleryState(galleryColumns(slot))
        val previews = GalleryPreviews(app.main, library::original)
        var saving by mutableStateOf<Job?>(null)
        val title = match.titles.firstOrNull() ?: target.title
        val alternatives = when {
            multipleSources -> R.string.find_matches
            target.platform -> R.string.find_edit_search
            else -> R.string.find_wrong_game
        }
        val details = match.matchDetails()
        lateinit var page: MenuSpec
        fun refresh() {
            state.update(options.mapIndexed { i, option ->
                val lines = dev.cordless.loft.data.scrape.cropLines(option.width, option.height)
                val caption = when {
                    option.width <= 0 || option.height <= 0 -> app.context.getString(slot.displayName)
                    slot == MediaKind.Hero && lines < dev.cordless.loft.data.scrape.SHARP_BACKGROUND ->
                        app.context.getString(R.string.find_short_banner, option.width, option.height)
                    else -> app.context.getString(R.string.find_dimensions, option.width, option.height)
                }
                ArtTile(match.galleryTileId(i), caption, null, if (option.height > 0 && option.width > 0) option.width.toFloat() / option.height else 1f)
            })
        }
        fun clear() {
            saving?.cancel()
            previews.cancel(keepImage = true)
            val paths = state.items.mapNotNull { it.file }
            app.io.launch { paths.forEach { it.delete() } }
        }
        fun focus() {
            val selected = state.index
            previews.focus(options[selected]) { original ->
                var error: ScrapeProblem? = null
                while (current(page)) {
                    val index = state.items.indices.filter { state.items[it].file == null && !state.items[it].isLost }
                        .minByOrNull { kotlin.math.abs(it - selected) } ?: break
                    val answer = library.preview(options[index], if (index == selected) original else null)
                    currentCoroutineContext().ensureActive()
                    when (answer) {
                        is Answer.Failed -> {
                            error = answer.problem
                            if (answer.problem.stopsRun) break
                            state.update(state.items.mapIndexed { i, tile -> if (i == index) tile.copy(isLost = true) else tile })
                        }
                        is Answer.Found -> {
                            state.update(state.items.mapIndexed { i, tile -> if (i == index) tile.copy(file = answer.value) else tile })
                        }
                    }
                }
                if (!current(page)) clear()
                else if (original == null && state.items.none { it.file != null }) {
                    clear()
                    message(text(error?.messageId ?: R.string.find_none), matches)
                }
            }
        }
        fun fill() { show(page); focus() }
        fun cancelSave(): PadResult {
            val job = saving ?: return PadResult.Quiet
            saving = null
            job.cancel()
            focus()
            return PadResult.WentBack
        }
        fun choose(tile: ArtTile?): PadResult {
            if (!current(page) || saving != null || tile == null) return PadResult.Quiet
            if (tile.id != match.galleryTileId(state.index)) return PadResult.Quiet
            val option = options.getOrNull(state.index) ?: return PadResult.Edge
            if (tile.file == null && previews.image(option) == null) return PadResult.Quiet
            // Keep both renderers mounted. Swapping in the generic busy sheet discards their painters.
            val job = app.main.launch(start = CoroutineStart.LAZY) {
                val result = try { library.select(target, match, option, previews.forSave(option)) }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { Answer.Failed(ScrapeProblem.BadAnswer) }
                ensureActive()
                saving = null
                if (!current(page)) clear()
                else when (result) {
                    is Answer.Found -> { clear(); done() }
                    is Answer.Failed -> message(text(result.problem.messageId), ::fill)
                }
            }
            saving = job
            job.start()
            return PadResult.Selected
        }
        fun wrongGame(): PadResult {
            if (!current(page)) return PadResult.Quiet
            clear()
            matches()
            return PadResult.Opened
        }
        refresh()
        page = MenuSpec(
            face = {
                val place = text(R.string.loft_gallery_position, state.index + 1, state.items.size, state.focused?.label.orEmpty())
                SheetFace(text(slot.displayName), place, BoxHues.Art, poster = {
                    ArtPreview(state.focused, slot, target, previews.preview(options[state.index]))
                }, fillsStage = true)
            },
            onClosed = {
                if (saving != null) { show(page); cancelSave() }
                else { clear(); back() }
            },
            custom = { modifier, finish ->
                val busy = saving != null
                ArtGallery(
                    state, slot, previews.preview(options[state.index]),
                    if (busy) text(R.string.find_saving).get() else title, details.get(), busy,
                    alternatives = alternatives,
                    secondary = { if (current(page)) finish(if (saving != null) cancelSave() else wrongGame()) },
                    onChoose = { tile ->
                        if (current(page) && saving == null) {
                            val previous = state.index
                            state.focus(tile.id)
                            // A tap can select and save a different original in the same event.
                            if (previous != state.index) focus()
                            finish(choose(state.focused?.takeIf { it.id == tile.id }))
                        }
                    },
                    modifier = modifier,
                )
            },
            onInput = { event -> when {
                saving != null && event.action == PadAction.Back && !event.isRepeat -> cancelSave()
                saving != null && (event.action.isDirection || event.action == PadAction.Open || event.action == PadAction.Options) -> PadResult.Quiet
                event.action.isDirection -> if (state.move(event.action)) { focus(); PadResult.Moved } else PadResult.Edge
                event.isRepeat -> PadResult.Quiet
                event.action == PadAction.Open -> choose(state.focused)
                event.action == PadAction.Options -> wrongGame()
                event.action == PadAction.Favourite && session.offersSettings -> { clear(); PadResult.Ignored }
                else -> PadResult.Ignored
            } },
            hints = { if (saving != null) listOf(
                Hint(PadButton.B, text(R.string.art_cancel)) { app.focus.press(PadAction.Back) },
            ) else listOf(
                Hint(PadButton.A, text(R.string.find_use)) { app.focus.press(PadAction.Open) },
                Hint(PadButton.B, text(R.string.hint_back)) { app.focus.press(PadAction.Back) },
                Hint(PadButton.Y, text(alternatives)) { app.focus.press(PadAction.Options) },
            ) },
        ) { emptyList() }
        fill()
    }

    private fun confirm(title: UiText, back: () -> Unit, accept: () -> Unit): PadResult =
        show(MenuSpec({ SheetFace(title, hue = BoxHues.Art) }, onClosed = back) {
            listOf(
                RowItem.Action("cancel", text(R.string.art_cancel), icon = R.drawable.ic_close, hue = BoxHues.Quiet) { session.closeMenu(); PadResult.WentBack },
                RowItem.Action("accept", text(R.string.menu_remove), icon = R.drawable.ic_trash, isDanger = true, hue = BoxHues.Art) {
                    accept()
                    PadResult.Selected
                },
            )
        })

    private fun <T> busy(
        label: UiText, back: () -> Unit, operation: suspend () -> Answer<T>, note: () -> UiText? = { null },
        waitingFace: SheetFace? = null, done: (T) -> Unit,
    ) {
        var work: Job? = null
        val waiting = MenuSpec({ waitingFace ?: SheetFace(label, note()) }, onClosed = { work?.cancel(); back() }) {
            listOf(RowItem.Action("back", text(R.string.art_cancel), icon = R.drawable.ic_close, hue = BoxHues.Quiet) { session.closeMenu(); PadResult.WentBack })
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

    private fun message(label: UiText, back: () -> Unit, isGood: Boolean = false) {
        val icon = if (isGood) R.drawable.ic_check else R.drawable.ic_warning
        val hue = if (isGood) BoxHues.Play else BoxHues.Files
        show(MenuSpec({ SheetFace(label, hue = hue, poster = { IconPlate(icon, hue, Size.feature) }) }, onClosed = back) {
            listOf(RowItem.Action("return", text(R.string.hint_back), icon = R.drawable.ic_caret_left, hue = BoxHues.Quiet) { session.closeMenu(); PadResult.WentBack })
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
                message(text(R.string.find_imported, result.stored, result.skipped, result.failed), {}, isGood = true)
            }
        }
    }
}

/** Larger than this, a cover made of a few shapes only looks empty. */
private val LargestStandIn = 300.dp
