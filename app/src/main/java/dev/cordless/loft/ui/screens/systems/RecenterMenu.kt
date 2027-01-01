package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.scrape.ArtworkTarget
import dev.cordless.loft.data.scrape.CachedMedia
import dev.cordless.loft.data.scrape.MediaCache
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/** Sibling of Artwork, not another step inside each artwork provider. */
internal fun recenterRow(
    app: AppContainer, target: ArtworkTarget, shelfId: String = target.systemId, heldDirection: () -> PadAction?,
): RowItem.Action {
    val menu = RecenterMenu(app, target, shelfId.ifEmpty { target.systemId }, heldDirection)
    val ready = recenterKinds.any(menu::available)
    return RowItem.Action(
        "recenter", text(R.string.recenter_title), text(R.string.recenter_about), R.drawable.ic_move,
        enabled = ready, value = if (ready) null else text(R.string.recenter_missing),
        goesDeeper = true, hue = BoxHues.Art, onOpen = menu::open,
    )
}

internal fun recenterChoices(
    id: String, available: (MediaKind) -> Boolean, edit: (MediaKind) -> PadResult,
) = recenterKinds.map { kind ->
    val thumbnail: @Composable () -> Unit = {
        LibraryPicture(id, listOf(kind), Modifier.fillMaxSize(), ContentScale.Crop)
    }
    val ready = available(kind)
    RowItem.Action(
        kind.name, text(kind.displayName), text(R.string.recenter_controls), kind.symbol,
        enabled = ready, value = if (ready) null else text(R.string.recenter_missing),
        hue = BoxHues.Art, span = BoxSpan.Wide, art = if (ready) thumbnail else null,
    ) { edit(kind) }
}

private class RecenterMenu(
    private val app: AppContainer,
    private val target: ArtworkTarget,
    private val shelfId: String,
    private val heldDirection: () -> PadAction?,
) {
    private val session get() = app.session
    private val store get() = app.library.artwork.volume.value?.cache

    fun available(kind: MediaKind): Boolean {
        // A platform's separate picture override hides the library cover entirely.
        if (target.platform && kind == MediaKind.Cover && app.library.looks.state.value.of(target.systemId).cover != null) return false
        return store?.find(target.id, kind)?.canRecenter == true
    }

    fun open(): PadResult {
        val parent = session.menu ?: return PadResult.Edge
        if (recenterKinds.none(::available)) return PadResult.Edge
        lateinit var chooser: MenuSpec
        chooser = MenuSpec(
            face = {
                SheetFace(text(R.string.recenter_title), text(target.title), BoxHues.Art, poster = { row ->
                    val kind = recenterKinds.firstOrNull { it.name == row }
                    if (kind != null) LibraryPicture(target.id, listOf(kind), Modifier.fillMaxSize())
                })
            },
            onClosed = { session.openMenu(parent) },
        ) { recenterChoices(target.id, ::available) { kind -> edit(kind, chooser) } }
        session.openMenu(chooser)
        return PadResult.Opened
    }

    private fun edit(kind: MediaKind, chooser: MenuSpec): PadResult {
        val cache = store ?: return PadResult.Edge
        app.main.launch(start = CoroutineStart.UNDISPATCHED) {
            val image = cache.forEditing(target.id, kind) ?: return@launch
            if (store === cache && session.menu === chooser && session.menuOpen) openEditor(cache, image, chooser)
        }
        return PadResult.Opened
    }

    private fun openEditor(cache: MediaCache, image: CachedMedia, chooser: MenuSpec) {
        val kind = image.kind
        val picture = image.aspect ?: return
        val shape = app.library.looks.state.value.of(shelfId).look.shape
        val gameCover = kind == MediaKind.Cover && !target.platform
        val edit = RecenterController(image) {
            when {
                kind == MediaKind.Hero -> browsingAspect()
                target.platform -> SYSTEM_ASPECT
                else -> shape.aspectFor(picture)
            }
        }
        val file = cache.fileOf(image)
        lateinit var page: MenuSpec
        page = MenuSpec(
            face = {
                SheetFace(text(kind.displayName), text(target.title), BoxHues.Art, fillsStage = true, poster = {
                    RecenterStage(edit, gameCover)
                })
            },
            showsTitle = false,
            actsOnOpen = false,
            onInput = edit::input,
            onClosed = {
                // Queue the write under the cache mutex before the chooser accepts another press.
                if (cache === store) app.main.launch(start = CoroutineStart.UNDISPATCHED) { edit.save(cache) }
                session.openMenu(chooser)
            },
            custom = { modifier, _ ->
                val way = edit.direction
                LaunchedEffect(way) {
                    if (way == null) return@LaunchedEffect
                    var before = withFrameMillis { it }
                    while (edit.direction == way && session.menu === page && session.menuOpen) {
                        withFrameMillis { time ->
                            if (edit.direction == way) edit.advance(heldDirection(), time - before)
                            before = time
                        }
                    }
                }
                FramingView(file, picture, edit.window(), edit.now, edit::touch, modifier, image.addedAt, fitWhole = gameCover)
            },
            hints = { listOf(
                Hint(PadButton.B, text(R.string.hint_done)) { app.focus.press(PadAction.Back) },
                Hint(PadButton.X, text(R.string.menu_reset)) { app.focus.press(PadAction.Favourite) },
                Hint(PadButton.L1, text(R.string.recenter_out)) { app.focus.press(PadAction.PrevTab) },
                Hint(PadButton.R1, text(R.string.recenter_in)) { app.focus.press(PadAction.NextTab) },
            ) },
        ) { emptyList() }
        session.openMenu(page)
    }

    private fun browsingAspect(): Float {
        val roles = app.roles
        val screen = app.screens.all.firstOrNull { it.id == (roles.handsId ?: roles.stageId) }
        return if (screen != null && screen.widthPx > 0 && screen.heightPx > 0) screen.widthPx.toFloat() / screen.heightPx
        else CoverShape.Wide.aspectFor(1f)
    }
}

/** The same draft with the other screen's crop. No title, marquee, or controls on the picture. */
@Composable
private fun RecenterStage(edit: RecenterController, gameCover: Boolean) {
    val hero = edit.image.kind == MediaKind.Hero
    if (!hero) Scene(BoxHues.Art, band = false)
    val room = if (hero) Modifier else Modifier.padding(LocalStageInsets.current).padding(Space.x4)
    Box(Modifier.fillMaxSize().then(room), Alignment.Center) {
        ArtPicture(
            listOf(edit.image.copy(framing = edit.now)), Loft.colors.bgBase,
            if (hero) Modifier.fillMaxSize() else Modifier.aspectRatio(edit.window()).clip(Shapes.sm),
            card = if (gameCover) edit.window() else null,
        ) { }
    }
}