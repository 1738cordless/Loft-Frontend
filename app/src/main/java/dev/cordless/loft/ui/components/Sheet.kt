package dev.cordless.loft.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.systems.icon
import dev.cordless.loft.ui.shell.LocalBarsHere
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
    /** The active tab names the page, rather than appearing above an item's title. */
    val tabTitles: Boolean = false,
    /** A picture wide enough to lie behind the card on top of the Start page. */
    val banner: (@Composable () -> Unit)? = null,
)

/** Keep the stage in place when Start opens, but leave the item's heading and art to Select. */
internal fun SheetFace?.startPage(title: UiText) = SheetFace(
    title, hue = this?.hue, poster = this?.poster, fillsStage = this?.fillsStage == true, tabTitles = true,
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
    /** A typing page uses the physical left button for Delete, not Settings. */
    val showsSettingsKey: Boolean = true,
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
    private var gear by mutableStateOf(false)
    val gearFocused get() = gear && list.onRail

    /** The last rail item is an action. Passing over it must never open Settings. */
    fun railAction(event: PadEvent, open: () -> PadResult): PadResult? {
        if (!list.onRail || !hasTabs) { gear = false; return null }
        if (gear) {
            if (event.action == PadAction.Open) return if (event.isRepeat) PadResult.Quiet else open()
            if (event.action == PadAction.Left) return PadResult.Edge
            gear = false
            // The page behind the gear is whichever end we came from. Reversing still moves focus.
            if (event.action == PadAction.Up || event.action == PadAction.Down) {
                val target = if (event.action == PadAction.Up) list.tabs.lastIndex else 0
                return if (list.tab == target) PadResult.Moved else list.openTab(target)
            }
        } else if ((event.action == PadAction.Down && list.tab == list.tabs.lastIndex) ||
            (event.action == PadAction.Up && list.tab == 0)
        ) {
            gear = true
            return PadResult.Moved
        }
        return null
    }

    fun chooseRail(index: Int): PadResult {
        gear = false
        return list.openTab(index)
    }

    /** What L and R do here. */
    fun turn(by: Int): PadResult {
        gear = false
        return if (hasTabs) list.stepTab(by) else step?.invoke(by) ?: PadResult.Quiet
    }

    /** What ZL and ZR do here. */
    fun skip(by: Int): PadResult = step?.invoke(by) ?: PadResult.Quiet

    private companion object {
        /** What fits on the lower screen of a handheld. The page corrects it as soon as it is drawn. */
        const val PAGE_COLUMNS = 4
    }
}

/** Loft's one pop-up: a page of boxes that rises over the hands while everything behind it steps back. */
@Composable
fun Sheet(
    spec: MenuSpec,
    closing: Boolean,
    onGone: () -> Unit,
    onResult: (PadResult) -> Unit,
    /** Leads to Settings from the head of every page. Null where that leads nowhere new. */
    onSettings: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val reduced = Loft.reduceMotion
    val dim = remember { Animatable(0f) }
    val rise = remember { Animatable(0f) }
    LaunchedEffect(closing) {
        if (closing) {
            launch { rise.animateTo(0f, Motion.exit()) }
            dim.animateTo(0f, Motion.exit())
            onGone()
        } else {
            // Putting a page together can take longer than one frame, and the motion should not pay for it.
            untilDrawn()
            launch { dim.animateTo(1f, Motion.base()) }
            rise.animateTo(1f, Motion.settle(reduced))
        }
    }
    val colors = Loft.colors
    val single = LocalSingleScreen.current
    val hasBars = LocalBarsHere.current
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(colors.scrim, alpha = SCRIM * dim.value) }
            .onTap { onDismiss() }
            // On the upper screen the hints stay in sight under the page.
            .padding(start = PageMargin, end = PageMargin, top = PageMargin, bottom = if (hasBars) Size.hintRow + PageMargin else 0.dp),
        // The tray grows out of the lower edge of its screen, as the bars do.
        if (hasBars) Alignment.Center else Alignment.BottomCenter,
    ) {
        val widest = maxWidth
        val tallest = maxHeight
        AnimatedContent(
            spec,
            Modifier.graphicsLayer {
                val p = rise.value
                // Solid almost at once: a page you can look through is two pages on top of each other.
                alpha = (p * SOLID_AFTER).coerceIn(BARELY, 1f)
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
            val rail = page.list.tabs.takeIf { page.hasTabs }
            val gear = rail != null && onSettings != null
            val tabs = rail.orEmpty().map { RailTab(it.id, it.label, it.icon ?: R.drawable.ic_grid, it.hue) } +
                if (gear) listOf(RailTab("gear", text(R.string.place_settings), R.drawable.ic_settings)) else emptyList()
            val face = page.faceNow()
            val rows = page.list.all
            val caps = dev.cordless.loft.ui.theme.LocalGuidance.current && RailSize.high(tabs.size, caps = true) <= tallest
            val railRoom = if (rail == null) 0.dp else RailSize.room
            val low = tallest < HeaderRoom + Space.x1 + Space.x4 + BoxSize.least * 2 + Size.gap + (if (single) Size.blockBar else 0.dp)
            val compact = if (page.custom == null) compactSheetColumns(rows, face.tabTitles, low) else null
            val width = compact?.let { (BoxSize.ideal + Size.gap) * it - Size.gap + Space.x3 * 2 + railRoom } ?: widest
            // The rail is a sibling: even when its caps are taller it need not stretch a short tray.
            val least = if (compact != null) 0.dp else min(RailSize.high(tabs.size, caps), tallest)
            CursorFollows { CursorLayer(visibility = { rise.value }) { Box(Modifier.widthIn(max = width).fillMaxWidth()) {
                if (rail != null) SideRail(
                    tabs, if (gear && page.gearFocused) tabs.lastIndex else page.list.tab,
                    !closing && page.list.onRail, names = false,
                    modifier = Modifier.align(Alignment.CenterStart).width(RailSize.tab), caps = caps,
                    onStep = { by -> onResult(page.turn(by)) },
                ) { index ->
                    if (gear && index == tabs.lastIndex) onSettings?.invoke() else onResult(page.chooseRail(index))
                }
                Column(Modifier.align(if (hasBars) Alignment.Center else Alignment.BottomCenter)
                    .padding(start = railRoom).fillMaxWidth().heightIn(least, tallest)
                    .tray(Radius.lg, open = !hasBars, page = true).clip(if (hasBars) RoundedCornerShape(Radius.lg) else TrayShape).onTap { }) {
                    // A page with a card on top has said what it is about already.
                    val titled = page.showsTitle && rows.none { it is RowItem.Action && it.hero != null }
                    if (titled) SheetTitle(face, page, if (gear || !page.showsSettingsKey) null else onSettings, onResult)
                    val inside = PaddingValues(start = Space.x3, end = Space.x3, top = if (titled) Space.x1 else Space.x3, bottom = Space.x4)
                    if (page.custom != null) {
                        page.custom.invoke(Modifier.weight(1f).padding(inside), onResult)
                    } else {
                        BoxGrid(page.list, onResult, Modifier.weight(1f, fill = false), !closing, inside, face.hue ?: colors.accent, fitTab = compact != null)
                    }
                    // With two screens the stage explains the focused box; with one, the page does it itself.
                    if (single && titled && page.custom == null && page.list.items.any { it.about != null }) {
                        LoftText(
                            page.list.focused?.about?.get().orEmpty(), Loft.type.label,
                            Modifier.padding(start = Space.x4, end = Space.x4, bottom = Space.x3), colors.textSecondary,
                        )
                    }
                }
            } } }
        }
    }
}

/** A short Start page and its shortcut tab share one width. A standalone launch picture takes
 * two columns across two lines, or just one line on a low display. Leave composed pages alone. */
internal fun compactSheetColumns(rows: List<RowItem>, tabTitles: Boolean, low: Boolean): Int? {
    if (tabTitles) {
        if (rows.firstOrNull() !is RowItem.Header || rows.count { it is RowItem.Header && it.isTab } != 2) return null
        val next = rows.indexOfLast { it is RowItem.Header }
        if (next !in 2..5 || rows.size - next - 1 > 8) return null
        if (rows.any { it is RowItem.Header && !it.isTab || it is RowItem.Gap || it is RowItem.Cards || it is RowItem.Slider }) return null
        return 4
    }
    if (rows.size !in 2..6) return null
    val launch = rows.first() as? RowItem.Action ?: return null
    if (!launch.isFeature || launch.art == null || launch.hero != null || launch.span != null) return null
    if (rows.drop(1).any { it is RowItem.Header || it is RowItem.Gap || it.boxSpan(4) != BoxSpan.One }) return null
    val beside = rows.size - 1
    return (2 + if (low) beside else (beside + 1) / 2).coerceAtLeast(3)
}

private const val SCRIM = 0.6f
private const val SOLID_AFTER = 5f
private const val STARTS_AT = 0.9f
private const val LONG_TITLE = 18
private val PageMargin = Size.gap
private val HeaderRoom = 60.dp
private val HeaderArt = 40.dp

private val TrayShape get() = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg)

@Composable
private fun SheetTitle(face: SheetFace, page: MenuSpec, onSettings: (() -> Unit)?, onResult: (PadResult) -> Unit) {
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
                    val tab = tabs.getOrNull(page.list.tab)?.label?.takeIf { page.hasTabs }
                    val kicker = if (shown.tabTitles) null else tab?.takeUnless { it == shown.title } ?: shown.kicker
                    kicker?.let { LoftText(it.get(), Loft.type.label, color = colors.textSecondary) }
                    val title = (if (shown.tabTitles && tab != null) tab else shown.title).get()
                    val isLong = title.length > LONG_TITLE || page.hasTabs
                    LoftText(title, if (isLong) Loft.type.headline else Loft.type.title, maxLines = if (kicker == null) 2 else 1)
                }
            }
        }
        if (hasNeighbours) Glyph(PadButton.R1, Modifier.onTap { onResult(page.turn(1)) }, colors.textSecondary)
        onSettings?.let { SettingsKey(it) }
    }
}

/** Always in the same corner: a cog, and the button that goes there from anywhere on the page. */
@Composable
private fun SettingsKey(onTap: () -> Unit) {
    val colors = Loft.colors
    val name = stringResource(R.string.place_settings)
    Row(
        Modifier.height(BoxSize.tab).piece(Radius.full, Lift.Low).clip(RoundedCornerShape(Radius.full)).onTap { onTap() }
            .semantics(mergeDescendants = true) { contentDescription = name }.padding(horizontal = Space.x3),
        Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
    ) {
        LoftIcon(R.drawable.ic_settings, size = Size.iconMd, tint = colors.textPrimary)
        Glyph(PadButton.X, color = colors.textSecondary)
    }
}
