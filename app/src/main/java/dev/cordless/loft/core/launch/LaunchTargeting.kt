package dev.cordless.loft.core.launch

import dev.cordless.loft.core.display.ScreenRoles
import kotlinx.serialization.Serializable

/** How Loft chooses a screen when opening an app or game on a dual-screen device. */
@Serializable
enum class LaunchPreference { Ask, Top, Bottom }

/** What Loft should do right now when the player opens an app or game. */
sealed interface LaunchDecision {
    /** Ask the player which screen to open on, starting focus on [defaultScreen]. */
    data class Ask(val defaultScreen: LaunchScreen = LaunchScreen.Top) : LaunchDecision

    /** Open straight away on [screen]. */
    data class Direct(val screen: LaunchScreen) : LaunchDecision

    /** Open straight away without forcing a display, so an emulator can manage both panels. */
    data object SystemDefault : LaunchDecision
}

/**
 * Decides whether to prompt for a screen or launch an Android app straight away.
 * Single-screen devices never prompt.
 */
fun decideAppLaunch(
    isDual: Boolean,
    global: LaunchPreference,
    tileOverride: LaunchPreference? = null,
    defaultScreen: LaunchScreen = LaunchScreen.Top,
): LaunchDecision {
    if (!isDual) return LaunchDecision.Direct(LaunchScreen.Top)
    return when (tileOverride ?: global) {
        LaunchPreference.Ask -> LaunchDecision.Ask(defaultScreen)
        LaunchPreference.Top -> LaunchDecision.Direct(LaunchScreen.Top)
        LaunchPreference.Bottom -> LaunchDecision.Direct(LaunchScreen.Bottom)
    }
}

/**
 * Decides whether to prompt for a screen or launch a game straight away.
 * Single-screen devices never prompt. When [letEmulatorDecide] is true, Loft leaves display
 * placement to Android and the emulator.
 */
fun decideGameLaunch(
    isDual: Boolean,
    global: LaunchPreference,
    platformOverride: LaunchPreference? = null,
    letEmulatorDecide: Boolean = false,
    defaultScreen: LaunchScreen = LaunchScreen.Top,
): LaunchDecision {
    if (letEmulatorDecide) return LaunchDecision.SystemDefault
    if (!isDual) return LaunchDecision.Direct(LaunchScreen.Top)
    return when (platformOverride ?: global) {
        LaunchPreference.Ask -> LaunchDecision.Ask(defaultScreen)
        LaunchPreference.Top -> LaunchDecision.Direct(LaunchScreen.Top)
        LaunchPreference.Bottom -> LaunchDecision.Direct(LaunchScreen.Bottom)
    }
}

/**
 * The Android display of a [LaunchScreen], or null to let Android choose. Top and bottom are the real screens of the
 * device: after a swap Loft's cards are on the top one, and a game for the top screen still opens there.
 */
fun resolveLaunchDisplayId(roles: ScreenRoles, screen: LaunchScreen?, isSwapped: Boolean): Int? {
    val upper = if (isSwapped) roles.handsId ?: roles.stageId else roles.stageId
    return when (screen) {
        null -> null
        LaunchScreen.Top -> upper
        LaunchScreen.Bottom -> roles.otherThan(upper) ?: upper
    }
}

/**
 * Android stops Loft's main activity when a launched app covers its display. Keep the second
 * screen open in that case (or when Android picks the display), so the other screen stays intact.
 */
fun shouldKeepSecondScreen(targetDisplayId: Int?, mainDisplayId: Int): Boolean =
    targetDisplayId == null || targetDisplayId == mainDisplayId
