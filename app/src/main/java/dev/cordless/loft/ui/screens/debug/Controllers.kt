package dev.cordless.loft.ui.screens.debug

import android.content.Context
import android.hardware.input.InputManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

data class Axis(val name: String, val min: Float, val max: Float, val flat: Float)

data class Controller(
    val id: Int,
    val name: String,
    val vendorId: Int,
    val productId: Int,
    val sources: List<String>,
    val axes: List<Axis>,
    val vibrates: Boolean,
)

private val knownSources = listOf(
    InputDevice.SOURCE_GAMEPAD to "gamepad",
    InputDevice.SOURCE_JOYSTICK to "joystick",
    InputDevice.SOURCE_DPAD to "d-pad",
    InputDevice.SOURCE_KEYBOARD to "keyboard",
    InputDevice.SOURCE_MOUSE to "mouse",
    InputDevice.SOURCE_TOUCHSCREEN to "touchscreen",
    InputDevice.SOURCE_TOUCHPAD to "touchpad",
    InputDevice.SOURCE_STYLUS to "stylus",
)
private val controllerSources = setOf("gamepad", "joystick", "d-pad")

/** A source is a set of bits, and several share some, so all of them have to match. */
fun sourceNames(sources: Int): List<String> = knownSources.filter { (bits, _) -> sources and bits == bits }.map { it.second }

fun isController(sources: Int): Boolean = sourceNames(sources).any { it in controllerSources }

/** Everything Android offers as a controller, kept current while the Debug screen is open. */
class Controllers(context: Context, private val background: CoroutineScope) {
    private val manager = context.getSystemService(InputManager::class.java)
    private var listening = false

    var all by mutableStateOf<List<Controller>>(emptyList())
        private set

    private val listener = object : InputManager.InputDeviceListener {
        override fun onInputDeviceAdded(deviceId: Int) = refresh()
        override fun onInputDeviceRemoved(deviceId: Int) = refresh()
        override fun onInputDeviceChanged(deviceId: Int) = refresh()
    }

    fun start() {
        if (listening) return
        listening = true
        manager.registerInputDeviceListener(listener, Handler(Looper.getMainLooper()))
        refresh()
    }

    fun stop() {
        if (!listening) return
        listening = false
        manager.unregisterInputDeviceListener(listener)
    }

    private fun refresh() {
        background.launch {
            all = InputDevice.getDeviceIds().toList()
                .mapNotNull(InputDevice::getDevice)
                .filter { isController(it.sources) }
                .map(::read)
        }
    }

    private fun read(device: InputDevice) = Controller(
        id = device.id,
        name = device.name,
        vendorId = device.vendorId,
        productId = device.productId,
        sources = sourceNames(device.sources),
        axes = device.motionRanges
            .filter { it.isFromSource(InputDevice.SOURCE_JOYSTICK) || it.isFromSource(InputDevice.SOURCE_GAMEPAD) }
            .map { Axis(MotionEvent.axisToString(it.axis).removePrefix("AXIS_"), it.min, it.max, it.flat) },
        vibrates = canVibrate(device),
    )

    private fun canVibrate(device: InputDevice): Boolean =
        if (Build.VERSION.SDK_INT >= 31) {
            device.vibratorManager.vibratorIds.isNotEmpty()
        } else {
            @Suppress("DEPRECATION")
            device.vibrator.hasVibrator()
        }
}
