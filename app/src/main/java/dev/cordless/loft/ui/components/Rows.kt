package dev.cordless.loft.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadHandler
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** The only row types Loft has, shared by settings and every pop-up menu. */
sealed interface RowItem {
    val id: String
    val label: UiText
    val about: UiText? get() = null
    @get:DrawableRes val icon: Int? get() = null
    val enabled: Boolean get() = true

    data class Header(override val id: String, override val label: UiText) : RowItem {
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

    data class Choice(
        override val id: String,
        override val label: UiText,
        override val about: UiText? = null,
        override val icon: Int? = null,
        override val enabled: Boolean = true,
        val options: List<UiText>,
        val selected: Int,
        val onSelect: (Int) -> Unit,
    ) : RowItem

    /** A value from 0 to [steps], shown as that many small bars. */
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

/** Focus and input for a list of rows. [rows] is read fresh, so values are always current. */
@Stable
class RowListState(private val rows: () -> List<RowItem>) : PadHandler {
    private var wanted by mutableIntStateOf(-1)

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

    fun focusOn(id: String) {
        wanted = items.indexOfFirst { it.id == id }
    }

    override fun onPad(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up -> step(-1)
        PadAction.Down -> step(1)
        PadAction.Left -> adjust(-1)
        PadAction.Right -> adjust(1)
        PadAction.Open -> activate(focus)
        else -> PadResult.Ignored
    }

    fun activate(index: Int): PadResult {
        val row = items.getOrNull(index)?.takeIf { it.enabled } ?: return PadResult.Edge
        wanted = index
        return when (row) {
            is RowItem.Action -> row.onOpen()
            is RowItem.Toggle -> toggle(row)
            is RowItem.Choice -> choose(row, (row.selected + 1) % row.options.size)
            is RowItem.Slider -> slide(row, if (row.value == row.steps) 0 else row.value + 1)
            is RowItem.Header -> PadResult.Edge
        }
    }

    private fun step(by: Int): PadResult {
        val list = items
        var i = focus + by
        while (i in list.indices && !list[i].enabled) i += by
        if (i !in list.indices) return PadResult.Edge
        wanted = i
        return PadResult.Moved
    }

    private fun adjust(by: Int): PadResult = when (val row = focused) {
        is RowItem.Toggle -> if (row.isOn == by > 0) PadResult.Edge else toggle(row)
        is RowItem.Choice -> (row.selected + by).let { if (it in row.options.indices) choose(row, it) else PadResult.Edge }
        is RowItem.Slider -> (row.value + by).let { if (it in 0..row.steps) slide(row, it) else PadResult.Edge }
        else -> PadResult.Ignored
    }

    private fun toggle(row: RowItem.Toggle): PadResult {
        row.onChange(!row.isOn)
        return if (row.isOn) PadResult.ToggledOff else PadResult.ToggledOn
    }

    private fun choose(row: RowItem.Choice, index: Int): PadResult {
        row.onSelect(index)
        return PadResult.Selected
    }

    private fun slide(row: RowItem.Slider, value: Int): PadResult {
        row.onChange(value)
        return PadResult.Moved
    }
}

/** Rows with one gliding outline. Keeps a row of margin around focus while scrolling. */
@Composable
fun RowList(
    state: RowListState,
    onResult: (PadResult) -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    padding: PaddingValues = PaddingValues(Space.x2),
    onPanel: Boolean = false,
) {
    val list = rememberLazyListState()
    val focus = state.focus
    val reduced = Loft.reduceMotion
    LaunchedEffect(focus) {
        if (focus < 0) return@LaunchedEffect
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.firstOrNull { it.index == focus }
        val margin = item?.size ?: 0
        val top = info.viewportStartOffset
        val bottom = info.viewportEndOffset
        val delta = when {
            item == null -> { list.scrollToItem((focus - 1).coerceAtLeast(0)); 0 }
            item.offset - margin < top -> item.offset - margin - top
            item.offset + item.size + margin > bottom -> item.offset + item.size + margin - bottom
            else -> 0
        }
        if (delta != 0) {
            list.animateScrollByOrJump(delta.toFloat(), reduced)
        }
    }
    FocusOutlineHost(modifier, active) {
        LazyColumn(state = list, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(Space.x1 + Space.x1 / 2)) {
            itemsIndexed(state.items, key = { _, row -> row.id }) { index, row ->
                RowView(row, active && index == focus, if (onPanel) Loft.colors.surface else Loft.colors.bgRaised) { onResult(state.activate(index)) }
            }
        }
    }
}

private suspend fun androidx.compose.foundation.lazy.LazyListState.animateScrollByOrJump(by: Float, jump: Boolean) {
    scroll {
        if (jump) {
            scrollBy(by)
        } else {
            var last = 0f
            androidx.compose.animation.core.Animatable(0f).animateTo(by, Motion.focus()) {
                scrollBy(value - last)
                last = value
            }
        }
    }
}

@Composable
private fun RowView(row: RowItem, focused: Boolean, rest: Color, onTap: () -> Unit) {
    val type = Loft.type
    val colors = Loft.colors
    if (row is RowItem.Header) {
        LoftText(
            row.label.get(), type.label,
            Modifier.padding(start = Space.x3, top = Space.x4, bottom = Space.x1), colors.textMuted,
        )
        return
    }
    val fill by animateColorAsState(
        if (focused && LocalPadInUse.current) colors.surfaceFocused else rest,
        Motion.fast(), label = "row fill",
    )
    val main = if (row is RowItem.Action && row.isDanger) colors.danger else colors.textPrimary
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (row.enabled) 1f else Motion.DISABLED_ALPHA)
            .focusTarget(focused, Radius.md, scale = 1f)
            .drawBehind { drawRoundRect(fill, cornerRadius = CornerRadius(Radius.md.toPx())) }
            .then(if (row.enabled) Modifier.onTap { onTap() } else Modifier)
            .heightIn(min = Size.touch)
            .padding(horizontal = Space.x3, vertical = Space.x2),
        Arrangement.spacedBy(Space.x3),
        Alignment.CenterVertically,
    ) {
        row.icon?.let { LoftIcon(it, size = Size.iconMd, tint = if (main == colors.danger) main else colors.focusRing) }
        LoftText(row.label.get(), type.body, Modifier.weight(1f), main)
        when (row) {
            is RowItem.Action -> {
                row.value?.let { LoftText(it.get(), type.label, color = colors.textSecondary) }
                if (row.goesDeeper) LoftIcon(R.drawable.ic_caret_right, size = Size.iconXs, tint = colors.textMuted)
            }
            is RowItem.Toggle -> Switch(row.isOn)
            is RowItem.Choice -> ChoiceValue(row, focused)
            is RowItem.Slider -> Bars(row.value, row.steps)
            is RowItem.Header -> Unit
        }
    }
}

@Composable
private fun ChoiceValue(row: RowItem.Choice, focused: Boolean) {
    val colors = Loft.colors
    Row(horizontalArrangement = Arrangement.spacedBy(Space.x2), verticalAlignment = Alignment.CenterVertically) {
        val hidden = colors.textMuted.copy(alpha = 0f)
        // The carets keep their space when hidden, so the value never shifts sideways.
        LoftIcon(R.drawable.ic_caret_left, size = Size.iconXs, tint = if (focused && row.selected > 0) colors.textSecondary else hidden)
        LoftText(
            row.options.getOrNull(row.selected)?.get().orEmpty(), Loft.type.label,
            color = if (focused) colors.textPrimary else colors.textSecondary,
        )
        LoftIcon(
            R.drawable.ic_caret_right, size = Size.iconXs,
            tint = if (focused && row.selected < row.options.lastIndex) colors.textSecondary else hidden,
        )
    }
}

@Composable
private fun Switch(isOn: Boolean) {
    val colors = Loft.colors
    val shift by animateDpAsState(if (isOn) 16.dp else 0.dp, Motion.focus(Loft.reduceMotion), label = "switch")
    val track by animateColorAsState(if (isOn) colors.accent else colors.line, Motion.fast(), label = "track")
    val knob by animateColorAsState(if (isOn) Color.White else colors.textMuted, Motion.fast(), label = "knob")
    Box(
        Modifier
            .size(40.dp, 24.dp)
            .drawBehind { drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2)) }
            .padding(Space.x1),
    ) {
        Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(shift.roundToPx(), 0) }.size(16.dp).drawBehind { drawCircle(knob) })
    }
}

@Composable
private fun Bars(value: Int, steps: Int) {
    val on = Loft.colors.focusRing
    val off = Loft.colors.line
    Row(horizontalArrangement = Arrangement.spacedBy(Space.x1)) {
        repeat(steps) { i ->
            Box(
                Modifier.size(Space.x1 + Space.x1 / 2, Space.x4 + Space.x1).drawBehind {
                    drawRoundRect(if (i < value) on else off, cornerRadius = CornerRadius(size.width / 2))
                },
            )
        }
    }
}
