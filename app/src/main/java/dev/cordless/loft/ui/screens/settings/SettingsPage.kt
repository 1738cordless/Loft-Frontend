package dev.cordless.loft.ui.screens.settings

import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowListState
import kotlin.math.abs

/** A departing page keeps its own list and heading through the fade, but never handles input. */
internal data class SettingsPage(
    val list: RowListState,
    val section: Section? = null,
    val picker: RowItem.Choice? = null,
    val reader: ReaderPage? = null,
) {
    val key: String get() = reader?.name ?: picker?.id ?: section?.name ?: "index"
    val focus: Int get() = picker?.let(list::shownOption) ?: list.focus
}

internal val SettingsModel.destination: SettingsPage
    get() = when (level) {
        Level.Sections -> SettingsPage(sections)
        Level.Rows -> listOf(section).let { SettingsPage(it, section, picker = it.open) }
        Level.Reading -> SettingsPage(listOf(section), section, reader = page)
    }

/** A finger can release after a page turn or after a conditional row has disappeared. */
internal fun SettingsModel.tap(from: SettingsPage, id: String, option: Int? = null): PadResult {
    if (editingKey || from.reader != null || from.key != destination.key) return PadResult.Quiet
    val list = from.list
    if (option != null) {
        val row = list.open ?: return PadResult.Quiet
        if (row.id != id || option !in row.options.indices) return PadResult.Quiet
        return list.pick(row, option)
    }
    if (list.open != null) return PadResult.Quiet
    val index = list.items.indexOfFirst { it.id == id && it.enabled }
    return if (index < 0) PadResult.Quiet else list.activate(index)
}

/** Hand a scrolled list back to the pad without invoking a row, switch, slider or choice. */
internal fun SettingsModel.pointAt(from: SettingsPage, index: Int) {
    if (editingKey || from.reader != null || from.key != destination.key) return
    val list = from.list
    val picker = list.open
    if (picker == null) {
        val row = list.items.getOrNull(index) ?: return
        if (row.enabled && row.id != list.focused?.id) list.focusOn(row.id)
    } else if (index in picker.options.indices) {
        val steps = index - list.shownOption(picker)
        val move = PadEvent(if (steps < 0) PadAction.Up else PadAction.Down)
        repeat(abs(steps)) { list.onPad(move) }
    }
}
