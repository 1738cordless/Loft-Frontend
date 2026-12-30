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
import kotlin.math.hypot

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
    val pixelArea: Float get() = widthPx.toFloat() * heightPx.toFloat()
    val diagonalInches: Float?
        get() = if (xDpi > 0f && yDpi > 0f && widthPx > 0 && heightPx > 0) {
            hypot(widthPx / xDpi, heightPx / yDpi)
        } else {
            null
        }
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
    fun otherThan(id: Int): Int? = when {
        !isDual -> null
        id == stageId -> handsId
        id == handsId -> stageId
        else -> null
    }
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
    val secondIsLarger = if (first.areaInches > 0f && second.areaInches > 0f) {
        second.areaInches > first.areaInches * 1.05f
    } else {
        second.pixelArea > first.pixelArea * 1.05f
    }
    return if (secondIsLarger != swapped) ScreenRoles(second.id, first.id) else ScreenRoles(first.id, second.id)
}

/**
 * Distinguishes an external TV, desktop monitor, or wireless cast from the second half of a
 * dual-screen handheld.
 *
 * Handheld second screens (e.g. AYN Thor's DP-bridged bottom panel or the Retroid Dual Screen
 * USB-C add-on) often report [DeviceProductInfo.CONNECTION_TO_SINK_DIRECT], carry generic
 * Snapdragon DisplayHAL names like "HDMI Screen", and fall back to 160 dpi (13.8" at 1080p) or
 * 0 dpi when EDID physical dimensions are absent. Filtering monitor/TV-sized panels (18"+),
 * transitive dock/AVR links, wireless/virtual displays, and explicit TV names keeps handheld
 * dual-screen attachments working without mistaking a TV or desktop monitor for a second half.
 */
internal fun isExternalDisplay(
    displayId: Int,
    name: String,
    diagonalInches: Float?,
    connectionToSinkType: Int?,
): Boolean {
    if (displayId == Display.DEFAULT_DISPLAY) return false
    if (isVirtualOrWirelessName(name)) return true
    if (connectionToSinkType == DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE) return true
    if (diagonalInches != null && diagonalInches >= EXTERNAL_MONITOR_INCHES) return true
    return diagonalInches == null && isTvLikeName(name)
}

private fun isVirtualOrWirelessName(name: String): Boolean =
    VIRTUAL_OR_WIRELESS_NAMES.any { name.contains(it, ignoreCase = true) }

private fun isTvLikeName(name: String): Boolean =
    TV_LIKE_NAMES.any { name.contains(it, ignoreCase = true) }

/** Safely above 1080p at Android's 160 dpi fallback (13.77"), while filtering 21"+ monitors and TVs. */
private const val EXTERNAL_MONITOR_INCHES = 18f
private val VIRTUAL_OR_WIRELESS_NAMES = listOf("Miracast", "Wireless", "Cast", "Virtual", "DisplayLink")
private val TV_LIKE_NAMES = listOf("TV", "Television")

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
        logAll()
    }

    /** Re-reads the current displays from [DisplayManager]. Safe to call on resume or relaunch. */
    fun refresh() = refresh(null)

    private fun refresh(what: String?) {
        what?.let { DebugLog.add("Screens", it) }
        all = read()
    }

    private fun logAll() {
        manager.displays.forEach { display ->
            val info = all.firstOrNull { it.id == display.displayId } ?: return@forEach
            val conn = if (Build.VERSION.SDK_INT >= 31) display.deviceProductInfo?.connectionToSinkType else null
            val diag = info.diagonalInches?.let { String.format(java.util.Locale.ROOT, "%.1f\"", it) } ?: "?"
            DebugLog.add(
                "Screens",
                "${info.id} ${info.name} ${info.widthPx}x${info.heightPx} ${info.densityDpi}dpi diag=$diag conn=$conn external=${info.isExternal}",
            )
        }
    }

    private fun read(): List<ScreenInfo> = manager.displays.map { display ->
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display.getRealMetrics(metrics)
        // Metrics take the size of the window Loft was opened in, even for the other display. The mode is the
        // panel itself, as it was built, so a turned one trades its sides.
        val mode = display.mode
        val isTurned = display.rotation == Surface.ROTATION_90 || display.rotation == Surface.ROTATION_270
        val widthPx = if (isTurned) mode.physicalHeight else mode.physicalWidth
        val heightPx = if (isTurned) mode.physicalWidth else mode.physicalHeight
        val diagonal = if (metrics.xdpi > 0f && metrics.ydpi > 0f && widthPx > 0 && heightPx > 0) {
            hypot(widthPx / metrics.xdpi, heightPx / metrics.ydpi)
        } else {
            null
        }
        val connectionType = if (Build.VERSION.SDK_INT >= 31) {
            display.deviceProductInfo?.connectionToSinkType
        } else {
            null
        }
        ScreenInfo(
            id = display.displayId,
            name = display.name,
            widthPx = widthPx,
            heightPx = heightPx,
            densityDpi = metrics.densityDpi,
            xDpi = metrics.xdpi,
            yDpi = metrics.ydpi,
            refreshRate = display.refreshRate,
            rotation = display.rotation * 90,
            flags = display.flags,
            state = display.state,
            isExternal = isExternalDisplay(display.displayId, display.name, diagonal, connectionType),
        )
    }
}
