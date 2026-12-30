package dev.cordless.loft.ui.shell

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadHandler
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace

/** Everywhere you can be. The first two live in the dock; the others are opened from somewhere. */
enum class Place(@param:StringRes val label: Int, @param:DrawableRes val icon: Int, val inDock: Boolean) {
    Home(R.string.place_home, R.drawable.ic_home, true),
    Systems(R.string.place_systems, R.drawable.ic_systems, true),
    Android(R.string.place_android, R.drawable.ic_grid, true),
    Setup(R.string.setup_title, R.drawable.ic_folder, false),
    Settings(R.string.place_settings, R.drawable.ic_settings, false),
    Debug(R.string.place_debug, R.drawable.ic_bug, false),
    Update(R.string.update_title, R.drawable.ic_update, false),
    ;

    /** Y trades panels on Home, without stealing the library's favourite action. */
    internal fun route(action: PadAction) = if (this == Home && action == PadAction.Favourite) PadAction.Swap else action

    companion object {
        val dock = entries.filter { it.inDock }
    }
}

/** Keep the original dock destination when a secondary page opens another, e.g. Settings → Updates. */
internal fun List<Place>.opening(from: Place, target: Place): List<Place> = when {
    target.inDock -> emptyList()
    target in this -> take(indexOf(target))
    else -> this + from
}

/**
 * Every screen is designed as a pair: the stage (top, mostly read) and the hands (bottom, where
 * focus lives). Both draw the same state, so they can sit on two displays or share one.
 *
 * Input arrives through [onPad]. Return Ignored for anything this screen has no use for, and Edge
 * when focus cannot go further: an Edge towards the dock moves focus there.
 */
interface LoftScreen : PadHandler {
    /** Share of the height above the dock when the two panes use one display. */
    val singleStageShare: Float get() = 0.42f

    /** Up to three, shown on the stage. */
    val hints: List<Hint>

    /** The mood of the focused thing, washed faintly over both backdrops. Null for none. */
    val tint: Color? get() = null

    /** True while a long list may scroll faster than the steady pace. */
    val mayGoFast: Boolean get() = false

    /** Stable identity while a short Open and a held Open mean different things. */
    val openHoldTarget: String? get() = null

    /** What has focus, for the top of the page that Start opens. Null for nothing in particular. */
    fun subject(): SheetFace? = null

    /** What can be done with it straight away. */
    fun subjectRows(): List<RowItem> = emptyList()

    /** The page Select opens: everything that can be changed about what has focus. */
    fun details(): MenuSpec? = null

    @Composable
    fun Stage(modifier: Modifier)

    @Composable
    fun Hands(modifier: Modifier)

    fun onEnter() {}
    fun onLeave() {}
}

/** True when the stage and the hands share one display, so there is less height for both. */
val LocalSingleScreen = staticCompositionLocalOf { false }

/** True when dock, menu or another layer has focus, so the hands should not draw an outline. */
val LocalHandsActive = androidx.compose.runtime.compositionLocalOf { true }
