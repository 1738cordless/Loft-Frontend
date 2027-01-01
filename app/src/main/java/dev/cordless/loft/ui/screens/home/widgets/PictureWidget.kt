package dev.cordless.loft.ui.screens.home.widgets

import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.loft
import dev.cordless.loft.ui.components.Ground as ThemeGround
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.counted
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.innerRadius
import dev.cordless.loft.ui.components.lifted
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.screens.home.shelves.TileSize
import dev.cordless.loft.ui.screens.search.typePage
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues
import kotlinx.coroutines.delay

/** A picture or a GIF of the player's own. */
class PictureWidget(private val store: PictureStore, private val choose: (Tile) -> PadResult) : LoftWidget {
    override val id = ID
    override val title = R.string.home_picture
    override val about = R.string.home_picture_about
    override val icon = R.drawable.ic_image
    override val firstSize = TileSize.Large
    override val hue = SystemHues[6]

    override fun state(tile: Tile): WidgetState = when {
        store.isBusy(tile.id) -> WidgetState.Loading
        else -> when (store.problemOf(tile.id)) {
            PictureProblem.TooBig -> WidgetState.Error(text(R.string.home_picture_too_big))
            PictureProblem.Unreadable -> WidgetState.Error(text(R.string.home_picture_unreadable))
            PictureProblem.NoPicker -> WidgetState.Error(text(R.string.home_picture_no_picker))
            null -> if (tile.picture == null) WidgetState.Empty(text(R.string.home_picture_choose)) else WidgetState.Ready
        }
    }

    override fun verb(tile: Tile) = text(if (state(tile) == WidgetState.Ready) R.string.hint_change else R.string.home_choose)
    override fun open(tile: Tile) = choose(tile)

    /** Each tile on screen brings a picker for several pictures, because Android ties a picker to its window. One tile can be in sight twice. */
    private val pickers = mutableMapOf<String, List<PhotoPicker>>()

    private fun lookOf(tile: Tile) = store.looks.of(tile.id, tile.picture)
    private fun change(tile: Tile, to: (PictureLook) -> PictureLook) = store.looks.change(tile.id, tile.picture, to)
    private fun namesOf(tile: Tile) = listOfNotNull(tile.picture) + lookOf(tile).more

    private fun addMore(tile: Tile, uri: Uri) = store.bring(uri, tile.id + MORE) { name ->
        change(tile) { it.copy(more = (it.more + name).take(PictureLook.MOST - 1)) }
    }

    override fun options(tile: Tile): List<RowItem> {
        if (tile.picture == null) return emptyList()
        val look = lookOf(tile)
        val isFull = look.more.size >= PictureLook.MOST - 1
        return listOfNotNull(
            RowItem.Action(
                "picture", text(R.string.home_change_picture), text(R.string.home_change_picture_about), R.drawable.ic_image,
            ) { choose(tile) },
            RowItem.Action(
                "picture more", text(R.string.picture_add), text(R.string.picture_add_about), R.drawable.ic_plus, enabled = !isFull,
                value = if (look.more.isEmpty()) null else text(R.string.picture_count, look.more.size + 1),
            ) { if (pickers[tile.id].orEmpty().any { it.open(tile.id) }) PadResult.Opened else PadResult.Failed },
            RowItem.Action("picture one", text(R.string.picture_one), text(R.string.picture_one_about), R.drawable.ic_trash) {
                change(tile) { it.copy(more = emptyList()) }
                PadResult.ToggledOff
            }.takeIf { look.more.isNotEmpty() },
            RowItem.Choice(
                "picture pace", text(R.string.picture_pace), text(R.string.picture_pace_about), R.drawable.ic_clock,
                options = PictureLook.Paces.map { if (it < 60) text(R.string.picture_seconds, it) else counted(R.plurals.picture_minutes, it / 60) },
                selected = PictureLook.Paces.indexOf(look.pace),
            ) { i -> change(tile) { it.copy(pace = PictureLook.Paces[i]) } }.takeIf { look.more.isNotEmpty() },
            RowItem.Choice(
                "picture stage", text(R.string.picture_stage), text(R.string.picture_stage_about), R.drawable.ic_monitor,
                options = PictureStage.entries.map { text(it.label) }, selected = look.stage.ordinal,
            ) { i -> change(tile) { it.copy(stage = PictureStage.entries[i]) } },
            RowItem.Choice(
                "picture fit", text(R.string.picture_fit), text(R.string.picture_fit_about), R.drawable.ic_resize,
                options = listOf(text(R.string.picture_fill), text(R.string.picture_whole)), selected = if (look.whole) 1 else 0,
            ) { i -> change(tile) { it.copy(whole = i == 1) } },
            RowItem.Choice(
                "picture part", text(R.string.picture_part), text(R.string.picture_part_about), R.drawable.ic_move,
                options = PicturePart.entries.map { text(it.label) }, selected = look.part.ordinal,
            ) { i -> change(tile) { it.copy(part = PicturePart.entries[i]) } }.takeIf { !look.whole },
            RowItem.Toggle("picture mat", text(R.string.picture_mat), text(R.string.picture_mat_about), R.drawable.ic_art, isOn = look.mat) { on ->
                change(tile) { it.copy(mat = on) }
            },
            RowItem.Action(
                "picture caption", text(R.string.picture_caption), text(R.string.picture_caption_about), R.drawable.ic_rename,
                value = look.caption.takeIf { it.isNotBlank() }?.let(::text),
            ) { askCaption(tile, look) },
        )
    }

    private fun askCaption(tile: Tile, look: PictureLook): PadResult {
        val app = store.context.loft
        app.session.openMenu(
            typePage(
                app, look.caption, PictureLook.LONGEST_CAPTION,
                { words -> SheetFace(text(R.string.picture_caption), fillsStage = true, poster = { Preview(tile, words) }) },
                R.string.picture_caption_hint, R.drawable.ic_rename, refusal = null, back = {}, sample = {},
            ) { words ->
                change(tile) { it.copy(caption = words.trim()) }
                true
            },
        )
        return PadResult.Opened
    }

    @Composable
    private fun Preview(tile: Tile, caption: String) {
        Ground(tile)
        Shown(tile, lookOf(tile).copy(caption = caption), live = true)
    }

    override fun name(tile: Tile): UiText = lookOf(tile).caption.takeIf { tile.picture != null && it.isNotBlank() }?.let(::text) ?: text(title)

    @Composable
    override fun Content(tile: Tile, box: TileBox, live: Boolean) {
        when (val state = state(tile)) {
            is WidgetState.Loading -> Skeleton(Radius.lg, Modifier.fillMaxSize())
            is WidgetState.Empty -> Invitation(
                icon, hue, stringResource(if (box.size == TileSize.Small) R.string.home_picture_short else title), state.invitation.get(), box,
            )
            is WidgetState.Error -> Invitation(
                R.drawable.ic_warning, hue, stringResource(R.string.home_picture_problem_short), state.problem.get(), box,
            )
            is WidgetState.Ready -> {
                Picker(tile)
                val look = lookOf(tile)
                Column(Modifier.fillMaxSize().then(if (look.mat) Modifier.background(Loft.colors.rim).padding(MatWide) else Modifier)) {
                    val inner = if (look.mat) RoundedCornerShape(Radius.sm / 2) else RectangleShape
                    PictureTurns(
                        store, namesOf(tile), look, live, Modifier.fillMaxWidth().weight(1f).clip(inner), { store.report(tile.id, PictureProblem.Unreadable) },
                    )
                    // A tile of one cell has no room for words.
                    if (look.caption.isNotBlank() && box.size != TileSize.Small) TileCaption(look)
                }
            }
        }
    }

    /** On a mat the words stand under the picture, and without one on a strip of the theme's own paper. */
    @Composable
    private fun TileCaption(look: PictureLook) = Box(
        Modifier.fillMaxWidth().background(Loft.colors.rim).padding(horizontal = Space.x2).padding(top = if (look.mat) Space.x1 else Size.dot, bottom = if (look.mat) 0.dp else Size.dot),
        Alignment.Center,
    ) { LoftText(look.caption, Loft.type.label) }

    @Composable
    private fun Picker(tile: Tile) {
        val context = LocalContext.current
        val picker = remember(tile.id) { PhotoPicker(context.loft, most = PictureLook.MOST - 1) { _, uri -> addMore(tile, uri) } }
        picker.Register()
        DisposableEffect(picker) {
            pickers[tile.id] = pickers[tile.id].orEmpty() + picker
            onDispose { pickers[tile.id] = pickers[tile.id].orEmpty() - picker }
        }
    }

    @Composable
    override fun Art(tile: Tile, size: Dp) {
        val name = tile.picture ?: return super.Art(tile, size)
        val px = with(LocalDensity.current) { size.roundToPx() }
        PictureView(
            rememberPicture(store, name, px, px, fill = true) { }, playing = false,
            Modifier.size(size).clip(RoundedCornerShape(blockRadius(size))),
        )
    }

    private fun fills(tile: Tile) = state(tile) == WidgetState.Ready && lookOf(tile).stage == PictureStage.Full

    @Composable
    override fun Ground(tile: Tile) = if (fills(tile)) ThemeGround(isTop = true) else super.Ground(tile)

    /** The picture itself, whole and as large as it can be without going soft, or from edge to edge. */
    @Composable
    override fun Poster(tile: Tile, live: Boolean) {
        val state = state(tile)
        if (tile.picture == null || state !is WidgetState.Ready) {
            val line = when (state) {
                is WidgetState.Error -> state.problem.get()
                is WidgetState.Loading -> stringResource(R.string.home_picture_copying)
                else -> stringResource(about)
            }
            return IconPoster(icon, stringResource(title), line, hue)
        }
        Shown(tile, lookOf(tile), live)
    }

    @Composable
    private fun Shown(tile: Tile, look: PictureLook, live: Boolean) {
        val report = { store.report(tile.id, PictureProblem.Unreadable) }
        if (look.stage == PictureStage.Full) return Box(Modifier.fillMaxSize()) {
            PictureTurns(store, namesOf(tile), look, live, Modifier.fillMaxSize(), report)
            if (look.caption.isNotBlank()) StageArea {
                // A plate of its own, because nobody knows what is in the picture behind the words.
                Box(Modifier.fillMaxSize(), Alignment.BottomStart) {
                    Box(Modifier.piece(Radius.md).padding(horizontal = Space.x4, vertical = Space.x2)) { LoftText(look.caption, Loft.type.title) }
                }
            }
        }
        StageArea {
            BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = Space.x2), Alignment.Center) {
                // Every picture hangs in the frame of the first one, so the frame does not jump with each turn.
                val first = rememberPicture(
                    store, tile.picture.orEmpty(), constraints.maxWidth, constraints.maxHeight, fill = false, report,
                ) ?: return@BoxWithConstraints
                val under = if (look.caption.isBlank()) 0.dp else CaptionHigh
                val rim = if (look.mat) Space.x3 else Size.rim
                val sharp = with(LocalDensity.current) { (first.widthPx * MOST_ENLARGED).toDp() }
                val width = min(min(maxWidth, (maxHeight - under) * first.aspect), sharp)
                Column(Modifier.lifted(Radius.md).background(Loft.colors.rim, Shapes.md).padding(rim), horizontalAlignment = Alignment.CenterHorizontally) {
                    PictureTurns(
                        store, namesOf(tile), look.copy(whole = false), live,
                        Modifier.size(width - rim * 2, width / first.aspect - rim * 2).clip(RoundedCornerShape(innerRadius(Radius.md, rim))), report,
                    )
                    if (under > 0.dp) Box(Modifier.height(under).widthIn(max = width), Alignment.Center) { LoftText(look.caption, Loft.type.title) }
                }
            }
        }
    }

    companion object {
        const val ID = "picture"
        const val MOST_ENLARGED = 1.5f

        /** What the store calls the other pictures of a tile while it copies them, so the first one stays in sight. */
        private const val MORE = "/more"
        private val MatWide = Space.x2
        private val CaptionHigh = Space.x12
    }
}

/** One picture, or several that take turns. The next one comes in over the last, which stays until nothing of it is left. */
@Composable
internal fun PictureTurns(store: PictureStore, names: List<String>, look: PictureLook, live: Boolean, modifier: Modifier, onUnreadable: () -> Unit) =
    BoxWithConstraints(modifier) {
        var turn by remember(names, look.pace) { mutableIntStateOf(if (live) turnOf(names.size, look.pace, SystemClock.uptimeMillis()) else 0) }
        LaunchedEffect(names, look.pace, live) {
            while (live && names.size > 1) {
                turn = turnOf(names.size, look.pace, SystemClock.uptimeMillis())
                delay(untilNext(look.pace, SystemClock.uptimeMillis()))
            }
        }
        val next = rememberPicture(store, names.getOrElse(turn) { names.firstOrNull().orEmpty() }, constraints.maxWidth, constraints.maxHeight, fill = !look.whole, onUnreadable)
        var under by remember { mutableStateOf<LoadedPicture?>(null) }
        val shown = remember { Animatable(0f) }
        LaunchedEffect(next) {
            if (next == null || next === under) return@LaunchedEffect
            shown.snapTo(0f)
            shown.animateTo(1f, if (under == null) Motion.fast() else Motion.enter())
            under = next
        }
        LaunchedEffect(next, live) { next?.play(live) }
        Box(
            Modifier.fillMaxSize().drawBehind { if (next == null || shown.value < 1f) under?.run { draw(look.whole, look.part.x, look.part.y) } }
                .graphicsLayer { alpha = if (next === under) 1f else shown.value }
                .drawBehind { next?.run { draw(look.whole, look.part.x, look.part.y) } },
        )
    }
