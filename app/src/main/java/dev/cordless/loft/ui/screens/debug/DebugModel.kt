package dev.cordless.loft.ui.screens.debug

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadHandler
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.settings.ReadingState

/** The tests. [opens] is true when A moves into the detail, where the controller scrolls or is itself the test. */
enum class DebugItem(
    @param:StringRes val label: Int,
    @param:StringRes val about: Int,
    @param:DrawableRes val icon: Int,
    @param:StringRes val verb: Int,
    val opens: Boolean,
) {
    Screens(R.string.debug_screens, R.string.debug_screens_about, R.drawable.ic_monitor, R.string.debug_verb_read, true),
    Controllers(R.string.debug_controllers, R.string.debug_controllers_about, R.drawable.ic_controller, R.string.debug_verb_try, true),
    Timing(R.string.debug_timing, R.string.debug_timing_about, R.drawable.ic_waveform, R.string.debug_verb_beep, false),
    Frames(R.string.debug_frames, R.string.debug_frames_about, R.drawable.ic_gauge, R.string.debug_verb_restart, false),
    Log(R.string.debug_log, R.string.debug_log_about, R.drawable.ic_list, R.string.debug_verb_read, true),
    Report(R.string.debug_report, R.string.debug_report_about, R.drawable.ic_external, R.string.debug_verb_copy, false),
}

/** One action as Loft understood it, after key codes and sticks have been worked out. */
data class PressRecord(val number: Long, val action: PadAction, val isRepeat: Boolean, val time: String, val sinceLast: Long?)

/**
 * @param run does the work of an item that does not open.
 * @param valueOf the short figure shown on an item's row.
 */
@Stable
class DebugModel(
    private val valueOf: (DebugItem) -> UiText? = { null },
    private val run: (DebugItem) -> PadResult,
) : PadHandler {
    /** True while the controller is inside the detail instead of the list. */
    var entered by mutableStateOf(false)
        private set

    val list = RowListState {
        DebugItem.entries.map { item ->
            RowItem.Action(
                item.name, text(item.label), text(item.about), item.icon, value = valueOf(item), goesDeeper = item.opens,
            ) { activate(item) }
        }
    }
    val item: DebugItem get() = DebugItem.entries[list.focus.coerceAtLeast(0)]

    private val readers = DebugItem.entries.filter { it.opens }.associateWith { ReadingState() }
    fun readingOf(item: DebugItem): ReadingState = readers.getValue(item)

    private val recorded = mutableStateListOf<PressRecord>()

    /** Newest first. */
    val presses: List<PressRecord> get() = recorded
    private var lastPress: Long? = null
    private var count = 0L

    /** Which display each half is really drawn on, as reported by the views themselves. */
    var stageDrawnOn by mutableStateOf<Int?>(null)
    var handsDrawnOn by mutableStateOf<Int?>(null)

    fun record(event: PadEvent, uptime: Long, time: String) {
        recorded.add(0, PressRecord(count++, event.action, event.isRepeat, time, lastPress?.let { uptime - it }))
        if (recorded.size > PRESSES) recorded.removeAt(recorded.lastIndex)
        lastPress = uptime
    }

    override fun onPad(event: PadEvent): PadResult = when {
        !entered && event.action == PadAction.Right && !event.isRepeat && item.opens -> activate(item)
        !entered -> list.onPad(event)
        event.action == PadAction.Back -> leaveDetail()
        item == DebugItem.Controllers -> {
            // Every other button is under test here, so it is shown instead of obeyed.
            readingOf(item).onPad(event)
            PadResult.Quiet
        }
        else -> readingOf(item).onPad(event)
    }

    fun onLeave() {
        entered = false
        lastPress = null
    }

    private fun activate(item: DebugItem): PadResult {
        if (!item.opens) {
            entered = false
            return run(item)
        }
        entered = true
        return PadResult.Opened
    }

    private fun leaveDetail(): PadResult {
        entered = false
        return PadResult.WentBack
    }

    companion object {
        const val PRESSES = 12
    }
}
