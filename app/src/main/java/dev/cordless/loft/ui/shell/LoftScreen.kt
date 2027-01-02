package dev.cordless.loft.ui.shell

import android.os.Debug
import android.provider.Settings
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
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get

/** The model of a place, with the shadow and the rim each theme needs. */
internal enum class PlaceModel(@param:DrawableRes val onLight: Int, @param:DrawableRes val onDark: Int) {
    Home(R.drawable.nav_home_light, R.drawable.nav_home_dark),
    Platforms(R.drawable.nav_platforms_light, R.drawable.nav_platforms_dark),
    Apps(R.drawable.nav_apps_light, R.drawable.nav_apps_dark),
    Settings(R.drawable.nav_settings_light, R.drawable.nav_settings_dark),
}

/** What the title bar over the hands says: a name, and one short fact about it. */
class Nameplate(val name: UiText, val fact: UiText? = null, val onTap: (() -> Unit)? = null)

/** Everywhere you can be. The first two live in the dock; the others are opened from somewhere. */
enum class Place(@param:StringRes val label: Int, @param:DrawableRes val icon: Int, val inDock: Boolean, internal val model: PlaceModel = PlaceModel.Settings) {
    Home(R.string.place_home, R.drawable.ic_home, true, PlaceModel.Home),
    Systems(R.string.place_systems, R.drawable.ic_systems, true, PlaceModel.Platforms),
    Android(R.string.place_android, R.drawable.ic_grid, true, PlaceModel.Apps),
    Setup(R.string.setup_title, R.drawable.ic_folder, false),
    Settings(R.string.place_settings, R.drawable.ic_settings, false),
    Themes(R.string.place_themes, R.drawable.ic_palette, false),
    Debug(R.string.place_debug, R.drawable.ic_bug, false),
    Update(R.string.update_title, R.drawable.ic_update, false),
    ;

    /** The place L or R leads to. Null at both ends of the bar, and outside it. */
    internal fun beside(by: Int): Place? = dock.indexOf(this).takeIf { it >= 0 }?.let { dock.getOrNull(it + by) }

    companion object {
        val dock = entries.filter { it.inDock }
    }
}

/** The left face button, Y on Nintendo and X on Xbox, trades the two screens on every page. In a menu it opens Settings, and with one screen there is nothing to trade. */
internal fun routed(action: PadAction, inMenu: Boolean, isDual: Boolean) =
    if (action == PadAction.Favourite && isDual && !inMenu) PadAction.Swap else action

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
    /** Share of the height the stage gets when the two panes use one display. Nothing for a page that wants all of it and keeps clear of the bars itself. */
    val singleStageShare: Float get() = 0.42f

    /** Up to three, shown on the stage. The one for Y, which does the same everywhere, is added to them. */
    val hints: List<Hint>

    /** What has focus, in words, for the top of the hands. Null for nothing to say. */
    val nameplate: Nameplate? get() = null

    /** The same over the hands, where a screen whose page speaks for itself can leave it away. */
    val handsPlate: Nameplate? get() = nameplate

    /** True for a screen that keeps clear of the name by itself, so that nothing jumps when the name comes or goes. */
    val keepsTitleRoom: Boolean get() = false

    /** The mood of the focused thing, washed faintly over both backdrops. Null for none. */
    val tint: Color? get() = null
    val appLight: Color? get() = null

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

/** True where the clock and the button hints lie over the hands: with one screen, and after the two traded places. */
val LocalBarsHere = staticCompositionLocalOf { false }

/** False while a menu or another layer has focus, so the hands should not draw an outline. */
val LocalHandsActive = androidx.compose.runtime.compositionLocalOf { true }
