package dev.cordless.loft.core.input

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.settings.GlyphStyle
import kotlinx.coroutines.CoroutineScope
import kotlin.math.abs

/**
 * The single entry point for input. Both activities forward every key and stick event here, so it
 * makes no difference which screen Android thinks is focused.
 */
class FocusController(
    scope: CoroutineScope,
    mayGoFast: () -> Boolean,
    holdTarget: () -> String?,
    private val profile: () -> GlyphStyle,
    private val nintendoLetters: () -> Boolean,
    private val onEvent: (PadEvent) -> Unit,
) {
    /** Focus outlines show only while a controller is in use, not while touching. */
    var padInUse by mutableStateOf(true)
        private set

    /** Uptime of the latest press, for the latency test on the Debug screen. */
    var lastPressUptime = 0L
        private set

    private val open = OpenPress(scope, holdTarget, onEvent)
    private val repeater = DirectionRepeater(scope, mayGoFast = mayGoFast) { action, isRepeat ->
        open.cancel()
        onEvent(PadEvent(action, isRepeat))
    }
    private val leftStick = StickInterpreter()
    private val rightStick = StickInterpreter()
    internal val heldDirection get() = repeater.held

    private var stickDirection: PadAction? = null
    private var hatDirection: PadAction? = null
    private val stickButtons = mutableSetOf<Int>()
    private val held = HeldButtons()

    /** Wait for this right before another app is opened. See [HeldButtons]. */
    suspend fun buttonsReleased() = held.released()

    fun onKey(event: KeyEvent): Boolean {
        when (event.action) {
            KeyEvent.ACTION_DOWN -> held.down(event.keyCode)
            KeyEvent.ACTION_UP -> held.up(event.keyCode)
        }
        if (event.keyCode == KeyEvent.KEYCODE_BUTTON_THUMBL || event.keyCode == KeyEvent.KEYCODE_BUTTON_THUMBR) {
            return onStickButton(event)
        }
        val action = padActionFor(event.keyCode, profile(), nintendoLetters()) ?: return false
        when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount > 0) {
                    if (action == PadAction.Open && event.isLongPress) open.longPress(event.keyCode)
                    return true
                }
                padInUse = true
                lastPressUptime = event.eventTime
                when {
                    action.isDirection -> repeater.press(action)
                    action == PadAction.Open -> open.down(event.keyCode, event.eventTime)
                    else -> press(action)
                }
            }
            KeyEvent.ACTION_UP -> {
                if (action.isDirection) repeater.release(action)
                if (action == PadAction.Open) {
                    if (event.isCanceled) open.cancel() else open.up(event.keyCode, event.eventTime)
                }
            }
        }
        return true
    }

    fun onMotion(event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.action != MotionEvent.ACTION_MOVE) return false

        val hat = directionOf(event.getAxisValue(MotionEvent.AXIS_HAT_X), event.getAxisValue(MotionEvent.AXIS_HAT_Y))
        if (hat != hatDirection) {
            hatDirection?.let(repeater::release)
            hatDirection = hat
            hat?.let { hold(it, event.eventTime) }
        }

        // Every sample counts: a quick flick can start and end inside one batched event.
        for (i in 0 until event.historySize) {
            onSticks(
                event.getHistoricalAxisValue(MotionEvent.AXIS_X, i),
                event.getHistoricalAxisValue(MotionEvent.AXIS_Y, i),
                event.getHistoricalAxisValue(MotionEvent.AXIS_Z, i),
                event.getHistoricalAxisValue(MotionEvent.AXIS_RZ, i),
                event.getHistoricalEventTime(i),
            )
        }
        onSticks(
            event.getAxisValue(MotionEvent.AXIS_X),
            event.getAxisValue(MotionEvent.AXIS_Y),
            event.getAxisValue(MotionEvent.AXIS_Z),
            event.getAxisValue(MotionEvent.AXIS_RZ),
            event.eventTime,
        )
        return true
    }

    /** For the system Back gesture and on-screen buttons. */
    fun press(action: PadAction) {
        open.cancel()
        onEvent(PadEvent(action))
    }

    fun onTouch() {
        open.cancel()
        padInUse = false
        repeater.stop()
    }

    /** Forget everything held. Called when Loft loses focus, so nothing keeps scrolling behind a game. */
    fun reset() {
        held.clear()
        open.cancel()
        repeater.stop()
        leftStick.reset()
        rightStick.reset()
        stickDirection = null
        hatDirection = null
        stickButtons.clear()
    }

    private fun onSticks(lx: Float, ly: Float, rx: Float, ry: Float, time: Long) {
        val next = leftStick.update(lx, ly) ?: rightStick.update(rx, ry)
        if (next == stickDirection) return
        stickDirection?.let(repeater::release)
        stickDirection = next
        next?.let { hold(it, time) }
    }

    private fun hold(direction: PadAction, time: Long) {
        padInUse = true
        lastPressUptime = time
        repeater.press(direction)
    }

    private fun directionOf(x: Float, y: Float): PadAction? = when {
        abs(x) < 0.5f && abs(y) < 0.5f -> null
        abs(x) >= abs(y) -> if (x < 0) PadAction.Left else PadAction.Right
        else -> if (y < 0) PadAction.Up else PadAction.Down
    }

    /** L3 and R3 pressed together swap the screens. */
    private fun onStickButton(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP) {
            stickButtons -= event.keyCode
        } else if (event.repeatCount == 0) {
            stickButtons += event.keyCode
            if (stickButtons.size == 2) press(PadAction.Swap)
        }
        return true
    }
}
