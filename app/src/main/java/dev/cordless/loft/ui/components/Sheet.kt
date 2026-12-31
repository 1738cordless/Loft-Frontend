package dev.cordless.loft.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * What a page is about. [art] is the picture beside the title. [poster] is the large one for the
 * stage; it is told which box has focus, so it can show what that box changes.
 */
class SheetFace(
    val title: UiText,
    val kicker: UiText? = null,
    val hue: Color? = null,
    val art: (@Composable (size: Dp) -> Unit)? = null,
    val poster: (@Composable (rowId: String?) -> Unit)? = null,
    /** The poster reaches the edges of the screen, under the bars, and keeps clear of them by itself. */
    val fillsStage: Boolean = false,
)

/**
 * A page that opens over the hands screen. [face] and [rows] are read fresh each time, so they always
 * show how things are. [step] goes to the page's neighbour: with L and R, or with ZL and ZR when L and R
 * turn the page's own tabs. [custom] draws something other than boxes and gets the list all the same.
 */
class MenuSpec(
    private val face: () -> SheetFace,
    val step: ((by: Int) -> PadResult)? = null,
    val onClosed: () -> Unit = {},
    val custom: (@Composable (Modifier, (PadResult) -> Unit) -> Unit)? = null,
    val onInput: ((PadEvent) -> PadResult)? = null,
    /** False for a drawn page that is only read, where A does nothing. */
    val actsOnOpen: Boolean = true,
    /** What the buttons do here, when a drawn page listens to them itself. */
    val hints: (() -> List<Hint>)? = null,
    /** False for a page that needs the room and says by itself what it is. */
    val showsTitle: Boolean = true,
    columns: Int = PAGE_COLUMNS,
    rows: () -> List<RowItem>,
) {
    constructor(title: UiText, onClosed: () -> Unit = {}, rows: () -> List<RowItem>) :
        this({ SheetFace(title) }, null, onClosed, rows = rows)

    /** What the page said when it was closed, so it does not change its mind on the way out. */
    private var last by mutableStateOf<Pair<SheetFace, List<RowItem>>?>(null)

    val list = RowListState(columns) { last?.second ?: rows() }
    fun faceNow(): SheetFace = last?.first ?: face()

    fun thaw() { last = null }

    fun freeze() {
        list.settle()
        if (last == null) last = face() to list.all
    }

    val hasTabs get() = list.tabs.size > 1

    /** What L and R do here. */
    fun turn(by: Int): PadResult = if (hasTabs) list.stepTab(by) else step?.invoke(by) ?: PadResult.Quiet

    /** What ZL and ZR do here. */
    fun skip(by: Int): PadResult = step?.invoke(by) ?: PadResult.Quiet

    private companion object {
        /** What fits on the lower screen of a handheld. The page corrects it as soon as it is drawn. */
        const val PAGE_COLUMNS = 4
    }
}

/** Loft's one pop-up: a page of boxes that rises over the hands while everything behind it steps back. */
@Composable
fun Sheet(spec: MenuSpec, closing: Boolean, onGone: () -> Unit, onResult: (PadResult) -> Unit, onDismiss: () -> Unit) {
    val reduced = Loft.reduceMotion
    val dim = remember { Animatable(0f) }
    val rise = remember { Animatable(0f) }
    LaunchedEffect(closing) {
        if (closing) {
            launch { rise.animateTo(0f, Motion.exit()) }
            dim.animateTo(0f, Motion.exit())
            onGone()
        } else {
            launch { dim.animateTo(1f, Motion.base()) }
            rise.animateTo(1f, Motion.settle(reduced))
        }
    }
    val colors = Loft.colors
    val single = LocalSingleScreen.current
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(colors.scrim, alpha = SCRIM * dim.value) }
            .onTap { onDismiss() }
            // With one screen the hints stay in sight under the page.
            .padding(start = PageMargin, end = PageMargin, top = PageMargin, bottom = if (single) Size.hintRow + PageMargin else 0.dp),
        // The tray grows out of the lower edge of its screen, as the bars do.
        if (single) Alignment.Center else Alignment.BottomCenter,
    ) {
        val tallest = maxHeight
        AnimatedContent(
            spec,
            Modifier.graphicsLayer {
                val p = rise.value
                // Solid almost at once: a page you can look through is two pages on top of each other.
                alpha = (p * SOLID_AFTER).coerceIn(0f, 1f)
                if (!reduced) {
                    val s = STARTS_AT + (1 - STARTS_AT) * p
                    scaleX = s
                    scaleY = s
                    translationY = (1 - p) * Motion.SheetRise.toPx() * if (closing) 1 else 2
                }
            },
            transitionSpec = { takeTurns(if (reduced) 1f else STARTS_AT) },
            contentAlignment = Alignment.Center,
            label = "sheet",
        ) { page ->
            CursorFollows {
                Column(Modifier.fillMaxWidth().heightIn(max = tallest).clip(if (single) RoundedCornerShape(Radius.lg) else TrayShape).pagePanel(growsFromEdge = !single).onTap { }) {
                    val face = page.faceNow()
                    if (page.showsTitle) SheetTitle(face, page, onResult)
                    val inside = PaddingValues(start = Space.x3, end = Space.x3, top = if (page.showsTitle) Space.x1 else Space.x3, bottom = Space.x4)
                    if (page.custom != null) {
                        page.custom.invoke(Modifier.weight(1f).padding(inside), onResult)
                    } else {
                        BoxGrid(page.list, onResult, Modifier.weight(1f, fill = false), !closing, inside, face.hue ?: colors.accent)
                    }
                    // With two screens the stage explains the focused box; with one, the page does it itself.
                    if (single && page.custom == null && page.list.items.any { it.about != null }) {
                        LoftText(
                            page.list.focused?.about?.get().orEmpty(), Loft.type.label,
                            Modifier.padding(start = Space.x4, end = Space.x4, bottom = Space.x3), colors.textSecondary,
                        )
                    }
                }
            }
        }
    }
}

private const val SCRIM = 0.6f
private const val SOLID_AFTER = 5f
private const val STARTS_AT = 0.9f
private const val LONG_TITLE = 18
private val PageMargin = Space.x2
private val HeaderRoom = 60.dp
private val HeaderArt = 40.dp
private val TabSide = 36.dp

/** The tray boxes lie in: the ground of the theme itself, so they stand out from it as they do from Home. */
@Composable
private fun Modifier.pagePanel(growsFromEdge: Boolean): Modifier {
    val colors = Loft.colors
    return drawBehind {
        val corner = CornerRadius(Radius.lg.toPx())
        val line = Size.rim.toPx()
        // Drawn longer than the screen, so no line runs along the edge it grows from.
        val high = size.height + if (growsFromEdge) corner.x else 0f
        drawRoundRect(colors.skyNear, size = DrawSize(size.width, high), cornerRadius = corner)
        drawRoundRect(
            colors.edge, Offset(line / 2, line / 2), DrawSize(size.width - line, high - line),
            CornerRadius(corner.x - line / 2), Stroke(line),
        )
    }
}

private val TrayShape = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg)

@Composable
private fun SheetTitle(face: SheetFace, page: MenuSpec, onResult: (PadResult) -> Unit) {
    val colors = Loft.colors
    val tabs = page.list.tabs
    val hasNeighbours = page.step != null && !page.hasTabs
    Row(
        Modifier.fillMaxWidth().height(HeaderRoom).padding(start = Space.x4, end = Space.x3),
        Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
    ) {
        if (hasNeighbours) Glyph(PadButton.L1, Modifier.onTap { onResult(page.turn(-1)) }, colors.textSecondary)
        TakeTurns(face, Modifier.weight(1f), Alignment.CenterStart, contentKey = { it.title }) { shown ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x3), Alignment.CenterVertically) {
                shown.art?.invoke(HeaderArt)
                Column(Modifier.weight(1f)) {
                    // With tabs, the line over the title says which one is open.
                    val kicker = tabs.getOrNull(page.list.tab)?.label?.takeIf { page.hasTabs } ?: shown.kicker
                    kicker?.let { LoftText(it.get(), Loft.type.label, color = colors.textSecondary) }
                    val title = shown.title.get()
                    val isLong = title.length > LONG_TITLE || page.hasTabs
                    LoftText(title, if (isLong) Loft.type.headline else Loft.type.title, maxLines = if (kicker == null) 2 else 1)
                }
            }
        }
        if (page.hasTabs) {
            Glyph(PadButton.L1, Modifier.onTap { onResult(page.turn(-1)) }, colors.textSecondary)
            tabs.forEachIndexed { index, tab ->
                val open = index == page.list.tab
                BoxBlock(
                    false, face.hue ?: colors.accent, { onResult(page.list.openTab(index)) }, Modifier.size(TabSide),
                    solid = open, radius = Radius.sm, crate = false, outlined = false,
                ) {
                    LoftIcon(
                        tab.icon ?: R.drawable.ic_grid, Modifier.align(Alignment.Center), Size.iconSm,
                        if (open) Color.White else colors.textSecondary, tab.label.get(),
                    )
                }
            }
        }
        if (hasNeighbours || page.hasTabs) Glyph(PadButton.R1, Modifier.onTap { onResult(page.turn(1)) }, colors.textSecondary)
    }
}
