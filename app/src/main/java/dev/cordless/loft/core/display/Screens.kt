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
    val isVirtualOrWireless: Boolean = false,
) {
    val diagonalInches: Float?
        get() = trustedDiagonalInches(widthPx, heightPx, densityDpi, xDpi, yDpi)
    val areaInches: Float
        get() {
            // Android falls back to exact 160 dpi when EDID physical size is absent; don't let a
            // synthetic 160 dpi fallback outweigh a real high-DPI primary panel when picking Stage.
            val syntheticFallback = densityDpi == DisplayMetrics.DENSITY_DEFAULT &&
                xDpi == DisplayMetrics.DENSITY_DEFAULT.toFloat() &&
                yDpi == DisplayMetrics.DENSITY_DEFAULT.toFloat()
            return if (!syntheticFallback && diagonalInches != null) (widthPx / xDpi) * (heightPx / yDpi) else 0f
        }
    val pixelArea: Float get() = widthPx.toFloat() * heightPx.toFloat()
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
fun assignRoles(
    screens: List<ScreenInfo>,
    mainId: Int,
    allowSecond: Boolean,
    swapped: Boolean,
    includeExternal: Boolean = false,
): ScreenRoles {
    val single = ScreenRoles(mainId, null)
    if (!allowSecond) return single
    val panels = screens.filterNot { it.isPrivate || it.isVirtualOrWireless }
    val main = panels.firstOrNull { it.id == mainId } ?: return single
    val candidates = panels.filterNot { it.id == mainId }
    // A bridged panel can report monitor-sized dimensions or still be waking up. When
    // there is only one possible partner, pair it regardless of which screen opened Loft.
    val eligible = if (includeExternal || candidates.size == 1) candidates else candidates.filterNot { it.isExternal }
    val other = eligible.firstOrNull { it.state != Display.STATE_OFF }
        ?: eligible.firstOrNull()
        ?: return single
    val (first, second) = listOf(main, other).sortedBy { it.id }
    val secondIsLarger = if (first.areaInches > 0f && second.areaInches > 0f) {
        second.areaInches > first.areaInches * 1.05f
    } else {
        second.pixelArea > first.pixelArea * 1.05f
    }
    return if (secondIsLarger != swapped) ScreenRoles(second.id, first.id) else ScreenRoles(first.id, second.id)
}

/**
 * Computes physical diagonal in inches when the reported x/y DPI look physically plausible, or
 * null when EDID physical dimensions are missing or clearly bogus.
 *
 * Some handheld DisplayHALs report bogus physical DPI (e.g. 25.4 or 72 dpi on a 320-420 dpi
 * panel) when EDID physical dimensions are absent or scaled incorrectly, which would falsely
 * inflate a 4"-6" handheld panel into a 25"+ TV.
 */
internal fun trustedDiagonalInches(
    widthPx: Int,
    heightPx: Int,
    densityDpi: Int,
    xDpi: Float,
    yDpi: Float,
): Float? {
    if (widthPx <= 0 || heightPx <= 0 || xDpi <= 0f || yDpi <= 0f) return null
    val pixels = widthPx.toLong() * heightPx.toLong()
    val bogusHandheldDpi = pixels <= HANDHELD_MAX_PIXELS &&
        densityDpi >= HIGH_DENSITY_HANDHELD_DPI &&
        (xDpi < densityDpi * MIN_TRUSTED_DPI_RATIO || yDpi < densityDpi * MIN_TRUSTED_DPI_RATIO)
    if (bogusHandheldDpi) return null
    val diag = hypot(widthPx / xDpi, heightPx / yDpi)
    return diag.takeIf { it in MIN_VALID_DIAGONAL_INCHES..MAX_VALID_DIAGONAL_INCHES }
}

/**
 * Distinguishes an external TV, desktop monitor, or wireless cast from the second half of a
 * dual-screen handheld.
 *
 * Built-in panels ([DeviceProductInfo.CONNECTION_TO_SINK_BUILT_IN]) are never external.
 * Handheld second screens (e.g. AYN Thor's DP-bridged bottom panel or the Retroid Dual Screen
 * USB-C add-on with passthrough charging) often report [DeviceProductInfo.CONNECTION_TO_SINK_DIRECT]
 * or [DeviceProductInfo.CONNECTION_TO_SINK_TRANSITIVE], carry generic Snapdragon DisplayHAL names
 * like "HDMI Screen", and fall back to 160 dpi (10.3" at 1240x1080 or 13.8" at 1080p) or 0 dpi
 * when EDID physical dimensions are absent. Filtering monitor/TV-sized panels (18"+),
 * wireless/virtual displays, and explicit TV names keeps handheld dual-screen attachments working
 * symmetrically regardless of which screen Loft is launched on, without mistaking a TV or desktop
 * monitor for a second half.
 */
internal fun isExternalDisplay(
    displayId: Int,
    name: String,
    diagonalInches: Float?,
    connectionToSinkType: Int?,
): Boolean {
    if (displayId == Display.DEFAULT_DISPLAY) return false
    if (connectionToSinkType == DeviceProductInfo.CONNECTION_TO_SINK_BUILT_IN) return false
    if (isVirtualOrWirelessName(name)) return true
    if (diagonalInches != null && diagonalInches >= EXTERNAL_MONITOR_INCHES) return true
    return diagonalInches == null && isTvLikeName(name)
}

internal fun isVirtualOrWirelessName(name: String): Boolean =
    VIRTUAL_OR_WIRELESS_NAMES.any { name.contains(it, ignoreCase = true) }

private fun isTvLikeName(name: String): Boolean = TV_LIKE_REGEX.containsMatchIn(name)

/** Safely above 1080p at Android's 160 dpi fallback (13.77"), while filtering 21"+ monitors and TVs. */
private const val EXTERNAL_MONITOR_INCHES = 18f
private const val HANDHELD_MAX_PIXELS = 2_500_000L
private const val HIGH_DENSITY_HANDHELD_DPI = 240
private const val MIN_TRUSTED_DPI_RATIO = 0.5f
private const val MIN_VALID_DIAGONAL_INCHES = 1f
private const val MAX_VALID_DIAGONAL_INCHES = 120f
private val VIRTUAL_OR_WIRELESS_NAMES = listOf("Miracast", "Wireless", "Cast", "Virtual", "DisplayLink")
private val TV_LIKE_REGEX = Regex("""(?:^|[^a-zA-Z])(hd)?tv(?:$|[^a-zA-Z])|\btelevision\b""", RegexOption.IGNORE_CASE)

class Screens(
    context: Context,
    private val onTopologyChanged: () -> Unit = {},
) {
    private val manager = context.getSystemService(DisplayManager::class.java)

    var all by mutableStateOf(read())
        private set

    init {
        manager.registerDisplayListener(
            object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) = refresh("added $displayId", topologyChanged = true)
                override fun onDisplayRemoved(displayId: Int) = refresh("removed $displayId", topologyChanged = true)
                override fun onDisplayChanged(displayId: Int) = refresh(null, topologyChanged = false)
            },
            Handler(Looper.getMainLooper()),
        )
        logAll()
    }

    /** Re-reads the current displays from [DisplayManager]. Safe to call on resume or relaunch. */
    fun refresh() = refresh(null, topologyChanged = false)

    private fun refresh(what: String?, topologyChanged: Boolean) {
        what?.let { DebugLog.add("Screens", it) }
        val previousIds = all.map { it.id }.toSet()
        val updated = read()
        val changed = updated != all
        all = updated
        val currentIds = updated.map { it.id }.toSet()
        if (topologyChanged || currentIds != previousIds) {
            onTopologyChanged()
        }
        if (what != null || (changed && currentIds != previousIds)) {
            logAll()
        }
    }

    private fun logAll() {
        manager.displays.forEach { display ->
            val info = all.firstOrNull { it.id == display.displayId } ?: return@forEach
            val (conn, productDesc) = if (Build.VERSION.SDK_INT >= 31) {
                val product = display.deviceProductInfo
                product?.connectionToSinkType to
                    (product?.let { "${it.manufacturerPnpId}/${it.productId}/${it.name ?: ""}" } ?: "none")
            } else {
                null to "none"
            }
            val diag = info.diagonalInches?.let { String.format(java.util.Locale.ROOT, "%.1f\"", it) } ?: "?"
            val xyDpi = String.format(java.util.Locale.ROOT, "%.0fx%.0f", info.xDpi, info.yDpi)
            val flags = info.flagNames.joinToString(",").ifEmpty { "none" }
            DebugLog.add(
                "Screens",
                "${info.id} ${info.name} ${info.widthPx}x${info.heightPx} ${info.densityDpi}dpi xy=$xyDpi diag=$diag conn=$conn prod=$productDesc state=${info.state} flags=$flags external=${info.isExternal} virtual=${info.isVirtualOrWireless}",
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
        val diagonal = trustedDiagonalInches(widthPx, heightPx, metrics.densityDpi, metrics.xdpi, metrics.ydpi)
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
            isVirtualOrWireless = isVirtualOrWirelessName(display.name),
        )
    }
}
