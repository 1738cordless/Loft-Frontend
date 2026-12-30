package dev.cordless.loft.ui.screens.debug

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.shell.LoftScreen
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class DebugScreen(private val app: AppContainer) : LoftScreen {
    private val tools = DebugTools(app)
    private val model = DebugModel(::figureFor, ::run)
    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    override val hints: List<Hint>
        get() = listOfNotNull(
            Hint(PadButton.A, text(model.item.verb)) { app.focus.press(PadAction.Open) }.takeIf { !model.entered },
            Hint(PadButton.B, text(R.string.hint_back)) { app.focus.press(PadAction.Back) },
        )

    override val mayGoFast get() = model.entered && model.item == DebugItem.Log

    override fun onPad(event: PadEvent): PadResult {
        model.record(event, SystemClock.uptimeMillis(), LocalTime.now().format(clock))
        return model.onPad(event).also { holdToneIfNeeded() }
    }

    override fun onEnter() {
        tools.controllers.start()
        holdToneIfNeeded()
    }

    override fun onLeave() {
        tools.controllers.stop()
        tools.timing.release()
        model.onLeave()
    }

    @Composable
    override fun Stage(modifier: Modifier) = DebugStage(app, model, tools, modifier)

    @Composable
    override fun Hands(modifier: Modifier) = DebugHands(app, model, tools, modifier)

    /** The audio system is only kept busy while the timing test is the focused item. */
    private fun holdToneIfNeeded() {
        if (model.item == DebugItem.Timing) tools.timing.prepare() else tools.timing.release()
    }

    private fun run(item: DebugItem): PadResult = when (item) {
        DebugItem.Timing -> {
            tools.timing.run(app.focus.lastPressUptime)
            // The beep is the answer; Loft's own select sound would only cover it.
            PadResult.Quiet
        }
        DebugItem.Frames -> {
            tools.frames.clear()
            PadResult.Selected
        }
        DebugItem.Report -> tools.copyAndShare(model)
        DebugItem.Screens, DebugItem.Controllers, DebugItem.Log -> PadResult.Quiet
    }

    private fun figureFor(item: DebugItem): UiText? = when (item) {
        DebugItem.Screens -> text(app.screens.all.size.toString())
        DebugItem.Controllers -> text(tools.controllers.all.size.toString())
        else -> null
    }
}
