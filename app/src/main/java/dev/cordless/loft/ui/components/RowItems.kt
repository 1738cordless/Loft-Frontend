package dev.cordless.loft.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadHandler
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.theme.LoftColors

/** The only row types Loft has, shared by settings and every pop-up page. */
sealed interface RowItem {
    val id: String
    val label: UiText
    val about: UiText? get() = null
    @get:DrawableRes val icon: Int? get() = null
    val enabled: Boolean get() = true

    /** Starts a new group and names it. */
    data class Header(override val id: String, override val label: UiText) : RowItem {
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
        val onOpen: () -> PadResult,
    ) : RowItem

    data class Toggle(
        override val id: String,
        override val label: UiText,
        override val about: UiText? = null,
        override val icon: Int? = null,
        override val enabled: Boolean = true,
        val isOn: Boolean,
        val onChange: (Boolean) -> Unit,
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
        val onChange: (Int) -> Unit,
    ) : RowItem
}

/** The small drawing in front of a choice. */
sealed interface OptionMark {
    data class Dot(val color: Color) : OptionMark
    data class Icon(@param:DrawableRes val icon: Int) : OptionMark

    /** A theme in miniature: its ground with one cushion on it. */
    data class Paper(val colors: LoftColors) : OptionMark

    /** A tile of this many cells, drawn on a two by two board. */
    data class Shape(val cols: Int, val rows: Int) : OptionMark
}

/**
 * Focus and input for a list of rows. [rows] is read fresh, so values are always current.
 *
 * Up and down move and A changes. Left and right are left alone unless a slider is being held or the
 * row is a line of cards, so they are free to lead back to wherever the list was opened from.
 */
@Stable
class RowListState(private val rows: () -> List<RowItem>) : PadHandler {
    private var wanted by mutableIntStateOf(-1)

    /** The row whose drop-down is open or whose slider is held. */
    private var busyId by mutableStateOf<String?>(null)
    private var option by mutableIntStateOf(0)

    val items: List<RowItem> get() = rows()

    /** Always lands on something that can be used, even after the list has changed. */
    val focus: Int
        get() {
            val list = items
            if (list.getOrNull(wanted)?.enabled == true) return wanted
            val after = (wanted.coerceAtLeast(0) until list.size).firstOrNull { list[it].enabled }
            return after ?: list.indices.lastOrNull { list[it].enabled } ?: -1
        }

    val focused: RowItem? get() = items.getOrNull(focus)

    /** The open drop-down, if there is one. */
    val open: RowItem.Choice? get() = (focused as? RowItem.Choice)?.takeIf { it.id == busyId }
    val held: RowItem.Slider? get() = (focused as? RowItem.Slider)?.takeIf { it.id == busyId }
    val isBusy get() = open != null || held != null

    /** The option to show for [row]: the one being looked at while its list is open, else the chosen one. */
    fun shownOption(row: RowItem.Choice): Int =
        (if (row.id == open?.id) option else row.selected).coerceIn(0, row.options.lastIndex.coerceAtLeast(0))

    fun focusOn(id: String) {
        settle()
        wanted = items.indexOfFirst { it.id == id }
    }

    /** Closes the drop-down or lets go of the slider, keeping what was chosen. */
    fun settle() {
        busyId = null
    }

    override fun onPad(event: PadEvent): PadResult {
        open?.let { return onOpenList(it, event) }
        held?.let { onHeld(it, event)?.let { result -> return result } }
        return when (event.action) {
            PadAction.Up -> step(-1)
            PadAction.Down -> step(1)
            PadAction.Left -> across(-1)
            PadAction.Right -> across(1)
            PadAction.Open -> activate(focus)
            else -> PadResult.Ignored
        }
    }

    private fun onOpenList(row: RowItem.Choice, event: PadEvent): PadResult = when (event.action) {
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
        wanted = items.indexOfFirst { it.id == row.id }
        if (index != row.selected) row.onSelect(index)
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
        settle()
        wanted = index
        return when (row) {
            is RowItem.Action -> row.onOpen()
            is RowItem.Toggle -> {
                row.onChange(!row.isOn)
                if (row.isOn) PadResult.ToggledOff else PadResult.ToggledOn
            }
            is RowItem.Choice -> if (wasBusy) PadResult.Closed else unfold(row)
            is RowItem.Slider -> if (wasBusy) PadResult.Closed else { busyId = row.id; PadResult.Opened }
            is RowItem.Cards -> row.onOpen?.invoke() ?: PadResult.Edge
            is RowItem.Header, is RowItem.Gap -> PadResult.Edge
        }
    }

    private fun unfold(row: RowItem.Choice): PadResult {
        option = row.selected.coerceIn(0, row.options.lastIndex.coerceAtLeast(0))
        busyId = row.id
        return PadResult.Opened
    }

    private fun step(by: Int): PadResult {
        val list = items
        var i = focus + by
        while (i in list.indices && !list[i].enabled) i += by
        if (i !in list.indices) return PadResult.Edge
        wanted = i
        return PadResult.Moved
    }

    private fun across(by: Int): PadResult {
        val row = focused as? RowItem.Cards ?: return PadResult.Ignored
        val next = row.selected + by
        if (next !in row.options.indices) return PadResult.Edge
        row.onSelect(next)
        return PadResult.Moved
    }
}
