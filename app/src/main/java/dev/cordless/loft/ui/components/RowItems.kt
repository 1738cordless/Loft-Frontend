package dev.cordless.loft.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadHandler
import dev.cordless.loft.core.input.PadResult

/** What the card on top of a page shows: a picture, a name and a word over it. [ground] fills it from edge to edge. */
class HeroFace(
    val title: UiText,
    val kicker: UiText? = null,
    val ground: (@Composable () -> Unit)? = null,
    val art: @Composable (size: Dp) -> Unit,
)

/** The only row types Loft has, shared by settings and every pop-up page. */
sealed interface RowItem {
    val id: String
    val label: UiText
    val about: UiText? get() = null
    @get:DrawableRes val icon: Int? get() = null
    val enabled: Boolean get() = true

    /** The colour of its icon in a grid of boxes, so things that belong together look it. Null takes the page's. */
    val hue: Color? get() = null

    /** How much room its box takes. Null lets the kind of row decide. */
    val span: BoxSpan? get() = null

    /** Starts a new group and names it. With [isTab] the group is a page of its own, which L and R turn to. */
    data class Header(
        override val id: String,
        override val label: UiText,
        override val icon: Int? = null,
        val isTab: Boolean = false,
    ) : RowItem {
        override val enabled get() = false
    }

    /** Starts a new group without a name. */
    data class Gap(override val id: String) : RowItem {
        override val label get() = text("")
        override val enabled get() = false
    }

    data class Action(
        override val id: String,
        override val label: UiText,
        override val about: UiText? = null,
        override val icon: Int? = null,
        override val enabled: Boolean = true,
        val value: UiText? = null,
        val goesDeeper: Boolean = false,
        val isDanger: Boolean = false,
        /** The one thing people came for: a tall row in the colour of what the page is about. */
        val isFeature: Boolean = false,
        override val hue: Color? = null,
        override val span: BoxSpan? = null,
        /** Makes it the card on top of the page. Its label is the verb on the button. */
        val hero: HeroFace? = null,
        /** The one in use, out of several actions that rule each other out. */
        val isChosen: Boolean = false,
        /** A picture that fills the whole box, from edge to edge. */
        val art: (@Composable () -> Unit)? = null,
        /** A picture that stands where the icon would, at the size it is told. */
        val mark: (@Composable (size: Dp) -> Unit)? = null,
        val onOpen: () -> PadResult,
    ) : RowItem

    data class Toggle(
        override val id: String,
        override val label: UiText,
        override val about: UiText? = null,
        override val icon: Int? = null,
        override val enabled: Boolean = true,
        val isOn: Boolean,
        override val hue: Color? = null,
        override val span: BoxSpan? = null,
        /** Answers [PadResult.Failed] when it could not be switched. Any other answer counts as done. */
        val onChange: (Boolean) -> Any?,
    ) : RowItem

    /** Opens a drop-down list under itself. */
    data class Choice(
        override val id: String,
        override val label: UiText,
        override val about: UiText? = null,
        override val icon: Int? = null,
        override val enabled: Boolean = true,
        val options: List<UiText>,
        val marks: List<OptionMark>? = null,
        val selected: Int,
        override val hue: Color? = null,
        override val span: BoxSpan? = null,
        val onSelect: (Int) -> Unit,
    ) : RowItem

    /** A few choices side by side, always in sight. Left and right choose; A does [onOpen], if there is one. */
    data class Cards(
        override val id: String,
        override val label: UiText,
        override val about: UiText? = null,
        override val enabled: Boolean = true,
        val options: List<UiText>,
        val marks: List<OptionMark>,
        val selected: Int,
        /** The one in use, where left and right only look at the others and A takes one. Null where looking is choosing. */
        val current: Int? = null,
        val onSelect: (Int) -> Unit,
        val onOpen: (() -> PadResult)? = null,
    ) : RowItem

    /** A value from 0 to [steps], shown as that many small bars. A takes hold of it, A or B lets go. */
    data class Slider(
        override val id: String,
        override val label: UiText,
        override val about: UiText? = null,
        override val icon: Int? = null,
        override val enabled: Boolean = true,
        val steps: Int,
        val value: Int,
        override val hue: Color? = null,
        override val span: BoxSpan? = null,
        val onChange: (Int) -> Unit,
    ) : RowItem
}

/** The small drawing in front of a choice. */
sealed interface OptionMark {
    data class Dot(val color: Color) : OptionMark
    data class Icon(@param:DrawableRes val icon: Int) : OptionMark

    /** Any other small picture, drawn in the strong colour it is given and a quiet one. */
    class Drawn(val draw: DrawScope.(tone: Color, quiet: Color) -> Unit) : OptionMark

    /** Two covers with more or less room between them, from 0 to 1. */
    data class Spacing(val room: Float) : OptionMark

    /** A tile of this many cells, drawn on a two by two board. */
    data class Shape(val cols: Int, val rows: Int) : OptionMark
}

/**
 * Focus and input for a page of rows. [rows] is read fresh, so values are always current.
 *
 * With no [columns] it is a list: up and down move, A changes, and left and right are left alone unless
 * a slider is being held or the row is a line of cards. With [columns] it is a grid of boxes and all
 * four directions move through it.
 */
@Stable
class RowListState(columns: Int = 0, private val rows: () -> List<RowItem>) : PadHandler {
    /** Set by whatever draws the boxes, because only it knows how many fit side by side. */
    var columns by mutableIntStateOf(columns)

    /** True in a low space, where every box is one row high. */
    var isFlat by mutableStateOf(false)

    /** How many pills stand side by side. */
    var pills by mutableIntStateOf(PILLS)

    /** True while the tabs beside the page have focus instead of its boxes. */
    var onRail by mutableStateOf(false)
        private set

    private var wanted by mutableIntStateOf(-1)
    /** The box that had focus, so it keeps it while others come and go around it. */
    private var wantedId by mutableStateOf<String?>(null)
    private var cursor: BoxCursor? = null
    private var optionCursor: BoxCursor? = null

    /** The row whose choices are open or whose slider is held. */
    private var busyId by mutableStateOf<String?>(null)
    private var option by mutableIntStateOf(0)

    private var tabId by mutableStateOf<String?>(null)
    private val leftAt = mutableMapOf<String, String?>()

    /** Every row of every tab. */
    val all: List<RowItem> get() = rows()
    val tabs: List<RowItem.Header> get() = all.filterIsInstance<RowItem.Header>().filter { it.isTab }
    val tab: Int get() = tabs.indexOfFirst { it.id == tabId }.coerceAtLeast(0)

    val items: List<RowItem> get() = currentItems(all)

    private fun currentItems(rows: List<RowItem>): List<RowItem> {
        val id = tabId ?: return itemsOf(0, rows)
        val at = rows.filterIsInstance<RowItem.Header>().filter { it.isTab }.indexOfFirst { it.id == id }
        return itemsOf(at.coerceAtLeast(0), rows)
    }

    /** The rows of one tab, without the heading that starts it. */
    fun itemsOf(tab: Int): List<RowItem> = itemsOf(tab, all)

    private fun itemsOf(tab: Int, all: List<RowItem>): List<RowItem> {
        val starts = all.indices.filter { (all[it] as? RowItem.Header)?.isTab == true }
        if (starts.isEmpty()) return all
        val from = starts[tab.coerceIn(starts.indices)]
        val to = starts.getOrNull(tab.coerceIn(starts.indices) + 1) ?: all.size
        return (if (tab <= 0) all.subList(0, from) else emptyList()) + all.subList(from + 1, to)
    }

    /** Always lands on something that can be used, even after the list has changed. */
    val focus: Int get() = focusIn(items)

    private fun focusIn(list: List<RowItem>): Int {
        val same = wantedId?.let { id -> list.indexOfFirst { it.id == id } } ?: -1
        val at = if (same >= 0) same else wanted
        if (list.getOrNull(at)?.enabled == true) return at
        val after = (at.coerceAtLeast(0) until list.size).firstOrNull { list[it].enabled }
        return after ?: list.indices.lastOrNull { list[it].enabled } ?: -1
    }
    val focused: RowItem? get() = if (onRail) null else items.let { it.getOrNull(focusIn(it)) }

    /** The open drop-down, if there is one. */
    val open: RowItem.Choice? get() = if (busyId == null) null else (focused as? RowItem.Choice)?.takeIf { it.id == busyId }
    val held: RowItem.Slider? get() = if (busyId == null) null else (focused as? RowItem.Slider)?.takeIf { it.id == busyId }
    val isBusy get() = open != null || held != null

    /** The option to show for [row]: the one being looked at while its list is open, else the chosen one. */
    fun shownOption(row: RowItem.Choice): Int =
        (if (row.id == open?.id) option else row.selected).coerceIn(0, row.options.lastIndex.coerceAtLeast(0))

    fun focusOn(id: String) {
        settle()
        onRail = false
        val tabs = tabs
        if (tabs.isNotEmpty()) tabs.indices.firstOrNull { at -> itemsOf(at).any { it.id == id } }?.let { tabId = tabs[it].id }
        want(items.indexOfFirst { it.id == id })
    }

    private fun want(index: Int, list: List<RowItem> = items) {
        wanted = index
        wantedId = list.getOrNull(index)?.id
    }

    /** Turns to the next tab or back. Each one remembers where the player was. */
    fun stepTab(by: Int): PadResult = openTab(tab + by)

    fun openTab(index: Int): PadResult {
        val tabs = tabs
        val next = tabs.getOrNull(index) ?: return PadResult.Edge
        if (index == tab) return PadResult.Quiet
        settle()
        leftAt[tabs[tab].id] = items.getOrNull(focus)?.id
        tabId = next.id
        wanted = -1
        wantedId = leftAt[next.id]
        cursor = null
        return PadResult.TabChanged
    }

    /** Where the boxes of a tab lie in a grid of [columns]. */
    fun planOf(tab: Int, columns: Int, flat: Boolean = isFlat, pills: Int = this.pills): BoxPlan =
        planFor(itemsOf(tab), columns, flat, pills)

    private fun planFor(list: List<RowItem>, columns: Int, flat: Boolean, pills: Int): BoxPlan {
        val wishes = list.mapIndexedNotNull { index, row ->
            if (row is RowItem.Gap) null else BoxWish(index, row.boxSpan(columns).let { if (flat) it.flat() else it }, row.enabled, isLabel = row is RowItem.Header)
        }
        return planBoxes(wishes, columns, pills)
    }

    /** How many cells the boxes of all tabs take side by side, at most, when each is one row high. */
    fun cellsInLine(): Int = (0 until tabs.size.coerceAtLeast(1)).maxOf { tab ->
        itemsOf(tab).sumOf { row -> if (row is RowItem.Header || row is RowItem.Gap) 0 else row.boxSpan(MOST_IN_LINE).flat().let { if (it.kind == BoxKind.Box) it.cols else 0 } }
    }.coerceIn(1, MOST_IN_LINE)

    /** The choices of [row], laid out as boxes. */
    fun optionPlan(row: RowItem.Choice): BoxPlan =
        planBoxes(row.options.indices.map { BoxWish(it) }, optionColumns(row.options.size, columns.coerceAtMost(OPTION_COLUMNS)))

    /** Closes the drop-down or lets go of the slider, keeping what was chosen. */
    fun settle() {
        busyId = null
    }

    /** Only the D-pad loops. Where Settings is present, MenuSpec catches the two ends first. */
    private fun onRail(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up -> openTab(if (tab == 0) tabs.lastIndex else tab - 1)
        PadAction.Down -> openTab(if (tab == tabs.lastIndex) 0 else tab + 1)
        PadAction.Right, PadAction.Open -> { onRail = false; PadResult.Moved }
        PadAction.Left -> PadResult.Edge
        else -> PadResult.Ignored
    }

    override fun onPad(event: PadEvent): PadResult {
        if (onRail) return onRail(event)
        open?.let { return onOpenList(it, event) }
        held?.let { onHeld(it, event)?.let { result -> return result } }
        if (columns > 0 && event.action.isDirection) return stepBox(event.action)
        return when (event.action) {
            PadAction.Up -> step(-1)
            PadAction.Down -> step(1)
            PadAction.Left -> across(-1)
            PadAction.Right -> across(1)
            PadAction.Open -> activate(focus)
            else -> PadResult.Ignored
        }
    }

    private fun stepBox(way: PadAction): PadResult {
        // A single input must not rebuild the page for every property or mix two library updates.
        val rows = all
        val list = currentItems(rows)
        val index = focusIn(list)
        val row = list.getOrNull(index)
        if (row is RowItem.Cards && (way == PadAction.Left || way == PadAction.Right)) return across(if (way == PadAction.Left) -1 else 1, row)
        val plan = planFor(list, columns, isFlat, pills)
        val at = plan.cursorOn(index, cursor) ?: return PadResult.Edge
        val next = plan.move(at, way)
        if (next == null) {
            if (way != PadAction.Left || rows.count { it is RowItem.Header && it.isTab } < 2) return PadResult.Edge
            onRail = true
            return PadResult.Moved
        }
        cursor = next
        want(next.index, list)
        return PadResult.Moved
    }

    private fun stepOption(row: RowItem.Choice, way: PadAction): PadResult {
        val plan = optionPlan(row)
        val next = plan.cursorOn(option, optionCursor)?.let { plan.move(it, way) } ?: return PadResult.Edge
        optionCursor = next
        option = next.index
        return PadResult.Moved
    }

    private fun onOpenList(row: RowItem.Choice, event: PadEvent): PadResult =
        if (columns > 0 && event.action.isDirection) stepOption(row, event.action) else onOpenLine(row, event)

    private fun onOpenLine(row: RowItem.Choice, event: PadEvent): PadResult = when (event.action) {
        PadAction.Up -> stepOption(row, -1)
        PadAction.Down -> stepOption(row, 1)
        PadAction.Open -> pick(row, option)
        PadAction.Back, PadAction.Left -> { settle(); PadResult.Closed }
        PadAction.Right -> PadResult.Quiet
        else -> { settle(); PadResult.Ignored }
    }

    private fun stepOption(row: RowItem.Choice, by: Int): PadResult {
        if (option + by !in row.options.indices) return PadResult.Edge
        option += by
        return PadResult.Moved
    }

    /** Null when the press is not for the slider, which is let go of first. */
    private fun onHeld(row: RowItem.Slider, event: PadEvent): PadResult? = when (event.action) {
        PadAction.Left -> slide(row, row.value - 1)
        PadAction.Right -> slide(row, row.value + 1)
        PadAction.Open, PadAction.Back -> { settle(); PadResult.Closed }
        else -> { settle(); null }
    }

    /** Chooses an option of [row], from the controller or a finger. */
    fun pick(row: RowItem.Choice, index: Int): PadResult {
        settle()
        row.onSelect(index)
        return PadResult.Selected
    }

    fun pick(row: RowItem.Cards, index: Int): PadResult {
        want(items.indexOfFirst { it.id == row.id })
        if (index != row.selected) row.onSelect(index)
        // A finger points at the one it wants, so there is nothing left to confirm.
        if (row.current != null) return (items.firstOrNull { it.id == row.id } as? RowItem.Cards)?.onOpen?.invoke() ?: PadResult.Selected
        return PadResult.Selected
    }

    fun slide(row: RowItem.Slider, value: Int): PadResult {
        if (value !in 0..row.steps) return PadResult.Edge
        row.onChange(value)
        return PadResult.Moved
    }

    fun activate(index: Int): PadResult {
        val row = items.getOrNull(index)?.takeIf { it.enabled } ?: return PadResult.Edge
        val wasBusy = busyId == row.id
        onRail = false
        settle()
        want(index)
        return when (row) {
            is RowItem.Action -> row.onOpen()
            is RowItem.Toggle -> {
                val answer = row.onChange(!row.isOn)
                if (answer == PadResult.Failed) PadResult.Failed else if (row.isOn) PadResult.ToggledOff else PadResult.ToggledOn
            }
            is RowItem.Choice -> if (wasBusy) PadResult.Closed else unfold(row)
            is RowItem.Slider -> if (wasBusy) PadResult.Closed else { busyId = row.id; PadResult.Opened }
            is RowItem.Cards -> row.onOpen?.invoke() ?: PadResult.Edge
            is RowItem.Header, is RowItem.Gap -> PadResult.Edge
        }
    }

    private fun unfold(row: RowItem.Choice): PadResult {
        option = row.selected.coerceIn(0, row.options.lastIndex.coerceAtLeast(0))
        optionCursor = null
        busyId = row.id
        return PadResult.Opened
    }

    private fun step(by: Int): PadResult {
        val list = items
        var i = focusIn(list) + by
        while (i in list.indices && !list[i].enabled) i += by
        if (i !in list.indices) return PadResult.Edge
        want(i, list)
        return PadResult.Moved
    }

    private fun across(by: Int, item: RowItem? = focused): PadResult {
        val row = item as? RowItem.Cards ?: return PadResult.Ignored
        val next = row.selected + by
        if (next !in row.options.indices) return PadResult.Edge
        row.onSelect(next)
        return PadResult.Moved
    }

    private companion object {
        const val OPTION_COLUMNS = 4
    }
}

/** The room a row takes when nobody said otherwise. */
internal fun RowItem.boxSpan(columns: Int): BoxSpan = span ?: when (this) {
    is RowItem.Cards -> BoxSpan(options.size.coerceIn(1, columns), 1)
    is RowItem.Slider -> BoxSpan.Wide
    is RowItem.Action -> if (hero != null) BoxSpan.Hero else if (!isFeature) BoxSpan.One else if (art != null) BoxSpan.Big else BoxSpan.Wide
    else -> BoxSpan.One
}

/** The same box where there is only room for one line of them. */
private fun BoxSpan.flat() = if (kind == BoxKind.Hero) BoxSpan.Wide else copy(rows = 1)

/** More than this side by side and names no longer fit. */
private const val MOST_IN_LINE = 8
