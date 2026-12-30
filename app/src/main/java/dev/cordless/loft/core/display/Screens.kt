package dev.cordless.loft.core.display

import android.content.Context
import android.hardware.display.DeviceProductInfo
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.DisplayMetrics
import android.view.Display
import android.view.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.device.DebugLog

/** Everything Android tells us about one display. */
data class ScreenInfo(
    val id: Int,
    val name: String,
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val xDpi: Float,
    val yDpi: Float,
    val refreshRate: Float,
    val rotation: Int,
    val flags: Int,
    val state: Int,
    val isExternal: Boolean,
) {
    val areaInches: Float get() = if (xDpi > 0 && yDpi > 0) (widthPx / xDpi) * (heightPx / yDpi) else 0f
    val isPrivate get() = flags and Display.FLAG_PRIVATE != 0

    val flagNames: List<String>
        get() = buildList {
            if (flags and Display.FLAG_SECURE != 0) add("secure")
            if (flags and Display.FLAG_SUPPORTS_PROTECTED_BUFFERS != 0) add("protected buffers")
            if (flags and Display.FLAG_PRESENTATION != 0) add("presentation")
            if (flags and Display.FLAG_PRIVATE != 0) add("private")
            if (flags and Display.FLAG_ROUND != 0) add("round")
        }
}

/** Which display plays which part. [handsId] is null when one screen shows both. */
data class ScreenRoles(val stageId: Int, val handsId: Int?) {
    val isDual get() = handsId != null
    fun otherThan(id: Int): Int? = if (id == stageId) handsId else stageId.takeIf { isDual }
}

/**
 * Picks the stage (top) and the hands (bottom). Display ids and "primary" say nothing about which
 * panel is on top, so this is only a first guess: the larger panel, or Android's default one when they
 * match. The guess never depends on which screen Loft was opened from. [swapped] is the player's answer.
 */
fun assignRoles(screens: List<ScreenInfo>, mainId: Int, allowSecond: Boolean, swapped: Boolean): ScreenRoles {
    val main = screens.firstOrNull { it.id == mainId }
    val other = screens.firstOrNull { it.id != mainId && !it.isPrivate && !it.isExternal }
    if (!allowSecond || main == null || other == null) return ScreenRoles(mainId, null)
    val (first, second) = listOf(main, other).sortedBy { it.id }
    val secondIsLarger = second.areaInches > first.areaInches * 1.05f
    return if (secondIsLarger != swapped) ScreenRoles(second.id, first.id) else ScreenRoles(first.id, second.id)
}

class Screens(context: Context) {
    private val manager = context.getSystemService(DisplayManager::class.java)

    var all by mutableStateOf(read())
        private set

    init {
        manager.registerDisplayListener(
            object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = refresh("added $displayId")
                override fun onDisplayRemoved(displayId: Int) = refresh("removed $displayId")
                override fun onDisplayChanged(displayId: Int) = refresh(null)
            },
            Handler(Looper.getMainLooper()),
        )
        all.forEach { DebugLog.add("Screens", "${it.id} ${it.name} ${it.widthPx}x${it.heightPx} ${it.densityDpi}dpi") }
    }

    private fun refresh(what: String?) {
        what?.let { DebugLog.add("Screens", it) }
        all = read()
    }

    private fun read(): List<ScreenInfo> = manager.displays.map { display ->
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        // Metrics take the size of the window Loft was opened in, even for the other display. The mode is the
        // panel itself, as it was built, so a turned one trades its sides.
        val mode = display.mode
        val isTurned = display.rotation == Surface.ROTATION_90 || display.rotation == Surface.ROTATION_270
        ScreenInfo(
            id = display.displayId,
            name = display.name,
            widthPx = if (isTurned) mode.physicalHeight else mode.physicalWidth,
            heightPx = if (isTurned) mode.physicalWidth else mode.physicalHeight,
            densityDpi = metrics.densityDpi,
            xDpi = metrics.xdpi,
            yDpi = metrics.ydpi,
            refreshRate = display.refreshRate,
            rotation = display.rotation * 90,
            flags = display.flags,
            state = display.state,
            isExternal = isExternal(display),
        )
    }

    /** A TV on a cable is not the second half of the handheld. */
    private fun isExternal(display: Display): Boolean {
        if (display.displayId == Display.DEFAULT_DISPLAY) return false
        if (display.name.contains("HDMI", ignoreCase = true)) return true
        if (Build.VERSION.SDK_INT < 31) return false
        return when (display.deviceProductInfo?.connectionToSinkType) {
            DeviceProductInfo.CONNECTION_TO_SINK_DIRECT, DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE -> true
            else -> false
        }
    }
}
