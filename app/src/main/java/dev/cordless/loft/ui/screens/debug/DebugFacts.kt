package dev.cordless.loft.ui.screens.debug

import android.view.Display
import androidx.annotation.StringRes
import dev.cordless.loft.R
import dev.cordless.loft.core.display.ScreenInfo
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

/** One named value. The screens and the copied report are both made from these, so they always agree. */
data class Fact(@param:StringRes val label: Int, val value: UiText)

/** The part Loft gave a display. */
fun roleOf(id: Int, roles: ScreenRoles): Int = when {
    id == roles.stageId && !roles.isDual -> R.string.debug_role_both
    id == roles.stageId -> R.string.debug_role_stage
    id == roles.handsId -> R.string.debug_role_hands
    else -> R.string.debug_role_none
}

/** What is really on a display right now, which may differ from its role if a firmware moved a window. */
fun drawnOn(id: Int, stage: Int?, hands: Int?): Int = when {
    id == stage && id == hands -> R.string.debug_role_both
    id == stage -> R.string.debug_role_stage
    id == hands -> R.string.debug_role_hands
    else -> R.string.debug_drawn_nothing
}

fun screenFacts(screen: ScreenInfo, roles: ScreenRoles, stage: Int?, hands: Int?): List<Fact> {
    val scale = screen.densityDpi / 160f
    return listOf(
        Fact(R.string.debug_role, text(roleOf(screen.id, roles))),
        Fact(R.string.debug_drawn, text(drawnOn(screen.id, stage, hands))),
        Fact(R.string.debug_pixels, text("${screen.widthPx} x ${screen.heightPx}")),
        Fact(
            R.string.debug_dp,
            text(if (scale > 0) "${(screen.widthPx / scale).roundToInt()} x ${(screen.heightPx / scale).roundToInt()}" else "0"),
        ),
        Fact(R.string.debug_density, text("${screen.densityDpi} dpi")),
        Fact(R.string.debug_xy_dpi, text("${one(screen.xDpi)} x ${one(screen.yDpi)}")),
        Fact(R.string.debug_diagonal, diagonalInches(screen)?.let { text(R.string.debug_inches, one(it)) } ?: text(R.string.debug_unknown)),
        Fact(R.string.debug_refresh, text("${one(screen.refreshRate)} Hz")),
        Fact(R.string.debug_rotation, text(R.string.debug_degrees, screen.rotation)),
        Fact(R.string.debug_state, text(stateName(screen.state))),
        Fact(R.string.debug_kind, text(if (screen.isExternal) R.string.debug_external else R.string.debug_built_in)),
        Fact(
            R.string.debug_flags,
            if (screen.flagNames.isEmpty()) text(R.string.debug_none) else text(screen.flagNames.joinToString(", ")),
        ),
    )
}

/** Only as true as the pixel density the firmware reports, which some handhelds make up. */
fun diagonalInches(screen: ScreenInfo): Float? {
    if (screen.xDpi <= 0 || screen.yDpi <= 0) return null
    return hypot(screen.widthPx / screen.xDpi, screen.heightPx / screen.yDpi)
}

/** Android's own words, so a photo of this screen can be looked up. */
fun stateName(state: Int): String = when (state) {
    Display.STATE_OFF -> "off"
    Display.STATE_ON -> "on"
    Display.STATE_DOZE -> "doze"
    Display.STATE_DOZE_SUSPEND -> "doze suspended"
    Display.STATE_VR -> "vr"
    Display.STATE_ON_SUSPEND -> "on suspended"
    else -> "unknown ($state)"
}

fun controllerFacts(controller: Controller): List<Fact> = listOf(
    Fact(R.string.debug_ids, text(String.format(Locale.ROOT, "%04x:%04x", controller.vendorId, controller.productId))),
    Fact(R.string.debug_sources, text(controller.sources.joinToString(", "))),
    Fact(R.string.debug_vibrates, text(if (controller.vibrates) R.string.debug_yes else R.string.debug_no)),
    Fact(
        R.string.debug_axes,
        if (controller.axes.isEmpty()) text(R.string.debug_none)
        else text(controller.axes.joinToString(", ") { "${it.name} ${one(it.min)} to ${one(it.max)}" }),
    ),
)

fun frameFacts(stats: FrameStats): List<Fact> = listOf(
    Fact(R.string.debug_fps, text(one(stats.fps))),
    Fact(R.string.debug_worst_frame, text(R.string.debug_ms, one(stats.worst))),
    Fact(R.string.debug_over_16, text(stats.over16.toString())),
    Fact(R.string.debug_over_32, text(stats.over32.toString())),
    Fact(R.string.debug_missed, text(stats.missed.toString())),
    Fact(R.string.debug_refresh, text("${one(stats.refreshRate)} Hz")),
    Fact(R.string.debug_frames_counted, text(stats.frames.toString())),
)

fun timingFacts(stats: LatencyStats): List<Fact> = listOf(
    Fact(R.string.debug_press_to_loft, spread(stats.pressToLoft)),
    Fact(R.string.debug_loft_to_sound, spread(stats.loftToSound)),
    Fact(R.string.debug_press_to_frame, spread(stats.pressToFrame)),
)

private fun spread(spread: Spread?): UiText =
    if (spread == null) text(R.string.debug_not_measured) else text(R.string.debug_spread, one(spread.median), one(spread.worst))

/** One decimal, the same in every language, so reports can be compared. */
fun one(value: Float): String = String.format(Locale.ROOT, "%.1f", value)
