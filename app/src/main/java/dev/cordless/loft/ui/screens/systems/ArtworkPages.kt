package dev.cordless.loft.ui.screens.systems

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import dev.cordless.loft.data.scrape.ArtworkTarget
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.Candidate
import dev.cordless.loft.data.scrape.Framing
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
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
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
    MediaKind.Logo -> R.drawable.ic_monitor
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
                    add(go("batch", text(R.string.menu_all_art), R.drawable.ic_download, text(R.string.find_bulk_help)) {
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
            slotFace(target, text(slot.displayName), text(target.title), slot)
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
                if (image != null && slot != MediaKind.Logo) add(go("frame", text(R.string.find_frame), R.drawable.ic_move, text(R.string.find_frame_help)) {
                    frame(target, image, ::returnHere)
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

    /** Moves a picture behind its frame. Everything shows it at once, and Back puts it where it was. */
    private fun frame(target: ArtworkTarget, image: CachedMedia, back: () -> Unit) {
        val cache = library.volume.value?.cache ?: return
        val picture = image.aspect ?: return
        val window = when {
            image.kind == MediaKind.Hero -> STAGE_SHAPE
            image.kind == MediaKind.Icon || target.platform -> 1f
            else -> app.library.cardShapeOf(target.systemId)
        }
        var now by mutableStateOf(image.framing)
        var isKept = false
        fun set(next: Framing): PadResult {
            if (next == now) return PadResult.Edge
            now = next
            app.main.launch { cache.frame(target.id, image.kind, next) }
            return PadResult.Moved
        }
        fun push(across: Float, down: Float) = set(now.pushed(across, down, picture, window))
        fun keep(): PadResult {
            isKept = true
            session.closeMenu()
            return PadResult.Selected
        }
        show(MenuSpec(
            face = {
                SheetFace(text(R.string.find_frame), text(target.title), BoxHues.Art, fillsStage = true, poster = {
                    if (image.kind == MediaKind.Hero) ArtScene(target.id, target.title, "") else {
                        Scene(BoxHues.Art, band = false)
                        Box(Modifier.fillMaxSize().padding(LocalStageInsets.current).padding(Space.x4), Alignment.Center) {
                            Box(Modifier.aspectRatio(window, matchHeightConstraintsFirst = window < STAGE_SHAPE).clip(Shapes.md)) {
                                LibraryPicture(target.id, listOf(image.kind), Modifier.fillMaxSize(), ContentScale.Crop)
                            }
                        }
                    }
                })
            },
            onClosed = {
                if (!isKept) set(image.framing)
                app.main.launch { cache.flush() }
                back()
            },
            custom = { modifier, _ -> FramingView(cache.fileOf(image), picture, window, now, { set(it) }, modifier) },
            onInput = { event -> when (event.action) {
                PadAction.Left -> push(-PUSH, 0f)
                PadAction.Right -> push(PUSH, 0f)
                PadAction.Up -> push(0f, -PUSH)
                PadAction.Down -> push(0f, PUSH)
                PadAction.PrevTab -> set(now.zoomed(-ZOOM))
                PadAction.NextTab -> set(now.zoomed(ZOOM))
                PadAction.Favourite -> set(Framing())
                PadAction.Open -> if (event.isRepeat) PadResult.Quiet else keep()
                else -> PadResult.Ignored
            } },
            hints = { listOf(
                Hint(PadButton.A, text(R.string.find_frame_save)) { app.focus.press(PadAction.Open) },
                Hint(PadButton.B, text(R.string.art_cancel)) { app.focus.press(PadAction.Back) },
                Hint(PadButton.X, text(R.string.find_frame_center)) { app.focus.press(PadAction.Favourite) },
                Hint(PadButton.R1, text(R.string.find_frame_zoom)) { app.focus.press(PadAction.NextTab) },
            ) },
        ) { emptyList() })
    }

    private fun search(target: ArtworkTarget, kind: MediaKind, name: String, back: () -> Unit, done: () -> Unit) {
        busy(text(R.string.find_searching), back, { library.search(target, name) }) { candidates ->
            if (candidates.isEmpty()) return@busy message(text(R.string.find_none), back)
            lateinit var results: MenuSpec
            results = MenuSpec(text(R.string.find_pick_match), onClosed = back) {
                candidates.distinctBy { it.id }.map { game ->
                    val label = game.titles.firstOrNull() ?: name
                    RowItem.Action(game.id, text(label), text(R.string.find_title_help),
                        value = game.year?.let { text(it.toString()) }, hue = BoxHues.Art, span = BoxSpan.Wide) {
                        fun list() { show(results) }
                        busy(text(R.string.find_searching), ::list, { library.options(target, game, setOf(kind)) }) { options ->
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
        val slot = options.first().kind
        val state = GalleryState(galleryColumns(slot))
        // Keep only the settled choice. Gallery tiles remain small; the stage never saves a thumbnail.
        var focusedHero by mutableStateOf<Pair<MediaOption, ByteArray>?>(null)
        val files = mutableMapOf<String, File>()
        var loader: Job? = null
        val skipped = mutableSetOf<Int>()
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
                ArtTile(i.toString(), caption, files[i.toString()], if (option.height > 0 && option.width > 0) option.width.toFloat() / option.height else 1f, i in skipped)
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
                            state.update(state.items.mapIndexed { i, tile -> if (i == index) tile.copy(isLost = true) else tile })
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
            fun review(original: ByteArray?): PadResult {
                val title = text(R.string.find_use, app.context.getString(slot.displayName))
                return confirm(title, ::fill, {
                    if (original == null) ArtPreview(tile, slot, target)
                    else coil3.compose.AsyncImage(
                        original, tile.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                        filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                    )
                }) {
                    busy(text(R.string.find_saving), ::fill, { library.select(target, match, option, original) }) {
                        clear()
                        done()
                    }
                }
            }
            if (slot != MediaKind.Hero) return review(null)
            focusedHero?.takeIf { it.first == option }?.let { return review(it.second) }
            busy(text(R.string.find_running), ::fill, { library.original(option) }, note = { text(tile.label) }) { review(it) }
            return PadResult.Opened
        }
        refresh()
        page = MenuSpec(
            face = {
                val place = text(R.string.loft_gallery_position, state.index + 1, state.items.size, state.focused?.label.orEmpty())
                SheetFace(text(slot.displayName), place, BoxHues.Art, poster = {
                    val tile = state.focused
                    val option = if (slot == MediaKind.Hero && tile?.file != null) options.getOrNull(state.index) else null
                    androidx.compose.runtime.LaunchedEffect(option) {
                        if (option == null || focusedHero?.first == option) return@LaunchedEffect
                        kotlinx.coroutines.delay(dev.cordless.loft.ui.theme.Motion.SLOW.toLong())
                        val full = library.original(option) as? Answer.Found ?: return@LaunchedEffect
                        ensureActive()
                        if (current(page)) focusedHero = option to full.value
                    }
                    val bytes = focusedHero?.takeIf { it.first == option }?.second
                    if (bytes == null) ArtPreview(tile, slot, target)
                    else androidx.compose.runtime.key(option) {
                        ArtScene(target.id, target.title, "", background = { room ->
                            coil3.compose.AsyncImage(
                                bytes, tile?.label, room, contentScale = ContentScale.Crop,
                                filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
                            )
                        })
                    }
                }, fillsStage = true)
            },
            onClosed = { clear(); back() },
            custom = { modifier, finish -> ArtGallery(state, slot, { finish(choose(it)) }, modifier) },
            onInput = { event -> when {
                event.action.isDirection -> if (state.move(event.action)) PadResult.Moved else PadResult.Edge
                event.action == PadAction.Open -> choose(state.focused)
                else -> PadResult.Ignored
            } },
        ) { emptyList() }
        fill()
    }

    private fun confirm(title: UiText, back: () -> Unit, preview: (@Composable () -> Unit)? = null, accept: () -> Unit): PadResult =
        show(MenuSpec({ SheetFace(title, hue = BoxHues.Art, poster = preview?.let { { _ -> it() } }, fillsStage = preview != null) }, onClosed = back) {
            listOf(
                RowItem.Action("cancel", text(R.string.art_cancel), icon = R.drawable.ic_close, hue = BoxHues.Quiet) { session.closeMenu(); PadResult.WentBack },
                RowItem.Action("accept", text(if (preview == null) R.string.menu_remove else R.string.menu_use), icon = if (preview == null) R.drawable.ic_trash else R.drawable.ic_check, isDanger = preview == null, hue = BoxHues.Art) {
                    accept()
                    PadResult.Selected
                },
            )
        })

    private fun <T> busy(label: UiText, back: () -> Unit, operation: suspend () -> Answer<T>, note: () -> UiText? = { null }, done: (T) -> Unit) {
        var work: Job? = null
        val waiting = MenuSpec({ SheetFace(label, note()) }, onClosed = { work?.cancel(); back() }) {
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

/** The shape of a top screen, and how far one press moves or zooms a picture. */
private const val STAGE_SHAPE = 16f / 9f
private const val PUSH = 0.04f
private const val ZOOM = 0.1f
