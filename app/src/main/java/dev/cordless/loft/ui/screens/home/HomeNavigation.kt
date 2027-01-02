package dev.cordless.loft.ui.screens.home

import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.screens.home.picker.PickerState
import dev.cordless.loft.ui.screens.home.shelves.HomeState

/** Back unwinds Home one layer at a time. The tray overlays the current cursor, never a new Home page. */
internal fun homeBack(
    event: PadEvent,
    picker: PickerState,
    grid: HomeGrid,
    shelves: HomeState,
    menuClosing: Boolean,
    openQuickApps: () -> PadResult,
): PadResult = when {
    event.isRepeat || event.isHold -> PadResult.Quiet
    picker.isOpen -> { picker.close(); PadResult.WentBack }
    grid.enabled && grid.moving -> { grid.cancel(); PadResult.EditOff }
    !grid.enabled && shelves.heldId != null -> { shelves.cancel(); PadResult.EditOff }
    menuClosing -> PadResult.Quiet
    else -> openQuickApps()
}