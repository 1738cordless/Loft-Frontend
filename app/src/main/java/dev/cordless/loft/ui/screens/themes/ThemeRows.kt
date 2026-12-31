package dev.cordless.loft.ui.screens.themes

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.BarKind
import dev.cordless.loft.core.settings.CardKind
import dev.cordless.loft.core.settings.CornerKind
import dev.cordless.loft.core.settings.CursorKind
import dev.cordless.loft.core.settings.DockKind
import dev.cordless.loft.core.settings.FrameKind
import dev.cordless.loft.core.settings.GroundFill
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.MarqueePlace
import dev.cordless.loft.core.settings.MarqueeSize
import dev.cordless.loft.core.settings.PatternSize
import dev.cordless.loft.core.settings.SceneKind
import dev.cordless.loft.core.settings.ShelfKind
import dev.cordless.loft.core.settings.SurfaceKind
import dev.cordless.loft.core.settings.ThemeCode
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.components.Ground
import dev.cordless.loft.ui.components.get

/** The pages of the theme maker. */
enum class MakerTab(@param:StringRes val label: Int) {
    Colour(R.string.maker_colour),
    Ground(R.string.maker_ground),
    Shape(R.string.maker_shape),
    Layout(R.string.maker_layout),
    Details(R.string.maker_details),
}

/** Two ends of an accent that go well together, so nobody has to find them on the colour wheel. */
data class AccentPair(@param:StringRes val label: Int, val near: Int, val far: Int, val vivid: Int = ThemeRecipe.STEPS)

internal val AccentPairs = listOf(
    AccentPair(R.string.accent_loft, ThemeRecipe.NEAR, ThemeRecipe.FAR),
    AccentPair(R.string.accent_ocean, 215, 262),
    AccentPair(R.string.accent_mint, 165, 215),
    AccentPair(R.string.accent_meadow, 130, 165),
    AccentPair(R.string.accent_ember, 55, 25),
    AccentPair(R.string.accent_sunset, 25, 345),
    AccentPair(R.string.accent_rose, 355, 320),
    AccentPair(R.string.accent_grape, 312, 272),
    AccentPair(R.string.accent_gold, 84, 62, 8),
    AccentPair(R.string.accent_ink, ThemeRecipe.NEAR, ThemeRecipe.FAR, 0),
)

/** What stands at the right end of a row, and how Left and Right change it. */
sealed interface Control {
    /** A place on the colour wheel, 0 to 359. */
    data class Wheel(val value: Int, val set: (Int) -> ThemeRecipe) : Control

    data class Steps(val value: Int, val most: Int, val set: (Int) -> ThemeRecipe) : Control

    /** Every option drawn as what it does. [names] says the same in words. */
    data class Pick(val options: List<Any>, val names: List<Int>, val selected: Int, val set: (Int) -> ThemeRecipe) : Control {
        /** So many that they get a line of their own under the words. */
        val isLong: Boolean get() = options.size > MOST_BESIDE && options.first() !is AccentPair
    }

    data class Switch(val isOn: Boolean, val set: (Boolean) -> ThemeRecipe) : Control

    data class Picture(val isTop: Boolean, val name: String?) : Control

    data class Name(val name: String) : Control

    /** Takes the accent out of the player's own picture. */
    data object FromPicture : Control
    data class Code(val code: String) : Control
}

private const val MOST_BESIDE = 4

class MakerRow(val id: String, @param:StringRes val label: Int, val control: Control)

/** Everything that can be changed on one page of the maker, for the theme as it is now. */
internal fun rowsOf(tab: MakerTab, r: ThemeRecipe): List<MakerRow> = when (tab) {
    MakerTab.Colour -> listOf(
        pick("dark", R.string.theme_light_dark, listOf(false, true), listOf(R.string.theme_light, R.string.theme_dark), r.dark) { r.copy(dark = it) },
        MakerRow(
            "pair", R.string.theme_accent,
            Control.Pick(
                AccentPairs, AccentPairs.map { it.label },
                AccentPairs.indexOfFirst { it.near == r.near && it.far == r.far && it.vivid == r.vivid },
            ) { i -> AccentPairs[i].let { r.copy(near = it.near, far = it.far, vivid = it.vivid) } },
        ),
        MakerRow("near", R.string.theme_near, Control.Wheel(r.near) { r.copy(near = it) }),
        MakerRow("far", R.string.theme_far, Control.Wheel(r.far) { r.copy(far = it) }),
        steps("vivid", R.string.theme_vivid, r.vivid) { r.copy(vivid = it) },
        pick(
            "icons", R.string.theme_icons, IconKind.entries,
            listOf(R.string.icons_mono, R.string.icons_accent, R.string.icons_colour), r.icons,
        ) { r.copy(icons = it) },
    )
    MakerTab.Ground -> listOfNotNull(
        pick("fill", R.string.theme_fill, GroundFill.entries, listOf(R.string.fill_calm, R.string.fill_fade, R.string.fill_deep), r.fill) { r.copy(fill = it) },
        pick("pattern", R.string.theme_pattern, Patterns.map { it.first }, Patterns.map { it.second }, r.pattern) { r.copy(pattern = it) },
        pick(
            "patternSize", R.string.theme_pattern_size, PatternSize.entries,
            listOf(R.string.size_small, R.string.size_normal, R.string.size_large), r.patternSize,
        ) { r.copy(patternSize = it) }.takeIf { r.pattern != GroundPattern.None },
        MakerRow("drifts", R.string.theme_drifts, Control.Switch(r.drifts) { r.copy(drifts = it) }).takeIf { r.pattern != GroundPattern.None },
        steps("tint", R.string.theme_tint, r.tint) { r.copy(tint = it) },
        MakerRow("tintHue", R.string.theme_tint_hue, Control.Wheel(r.tintHue) { r.copy(tintHue = it) }).takeIf { r.tint > 0 },
        MakerRow("top", R.string.theme_top_picture, Control.Picture(true, r.topPicture)),
        MakerRow("bottom", R.string.theme_bottom_picture, Control.Picture(false, r.bottomPicture)),
        MakerRow("colours", R.string.theme_from_picture, Control.FromPicture).takeIf { r.pictures.isNotEmpty() },
        steps("dim", R.string.theme_dim, r.dim) { r.copy(dim = it) }.takeIf { r.pictures.isNotEmpty() },
    )
    MakerTab.Shape -> listOf(
        pick(
            "surface", R.string.theme_surface, SurfaceKind.entries,
            listOf(R.string.surface_solid, R.string.surface_flat, R.string.surface_glass), r.surface,
        ) { r.copy(surface = it) },
        pick(
            "corners", R.string.theme_corners, CornerKind.entries,
            listOf(R.string.corners_square, R.string.corners_soft, R.string.corners_round), r.corners,
        ) { r.copy(corners = it) },
        pick(
            "frame", R.string.theme_frame, FrameKind.entries,
            listOf(R.string.frame_slim, R.string.frame_normal, R.string.frame_wide), r.frame,
        ) { r.copy(frame = it) },
        pick(
            "cursor", R.string.theme_cursor, CursorKind.entries,
            listOf(R.string.cursor_ring, R.string.cursor_plain, R.string.cursor_corners, R.string.cursor_glow), r.cursor,
        ) { r.copy(cursor = it) },
        steps("width", R.string.theme_cursor_width, r.cursorWidth, ThemeRecipe.WIDEST) { r.copy(cursorWidth = it) },
    )
    MakerTab.Layout -> listOf(
        pick(
            "shelf", R.string.theme_shelf, ShelfKind.entries,
            listOf(R.string.shelf_straight, R.string.shelf_arc, R.string.shelf_turn), r.shelf,
        ) { r.copy(shelf = it) },
        pick(
            "cards", R.string.theme_cards, CardKind.entries,
            listOf(R.string.cards_match, R.string.cards_white, R.string.cards_black), r.cards,
        ) { r.copy(cards = it) },
        pick(
            "scene", R.string.theme_scene, SceneKind.entries,
            listOf(R.string.scene_band, R.string.scene_disc, R.string.scene_wave, R.string.scene_plain), r.scene,
        ) { r.copy(scene = it) },
        pick("dock", R.string.theme_dock, DockKind.entries, listOf(R.string.dock_models, R.string.dock_marks), r.dock) { r.copy(dock = it) },
        pick("bars", R.string.theme_bars, BarKind.entries, listOf(R.string.bars_panel, R.string.bars_bare), r.bars) { r.copy(bars = it) },
        pick(
            "marquee", R.string.theme_marquee, MarqueePlace.entries,
            listOf(R.string.marquee_middle, R.string.marquee_corner, R.string.marquee_low), r.marquee,
        ) { r.copy(marquee = it) },
        pick(
            "marqueeSize", R.string.theme_marquee_size, MarqueeSize.entries,
            listOf(R.string.size_small, R.string.size_normal, R.string.size_large), r.marqueeSize,
        ) { r.copy(marqueeSize = it) },
        steps("shade", R.string.theme_shade, r.shade) { r.copy(shade = it) },
    )
    MakerTab.Details -> listOf(
        MakerRow("name", R.string.theme_name, Control.Name(r.name)),
        MakerRow("code", R.string.theme_code, Control.Code(ThemeCode.of(r))),
        MakerRow("capitals", R.string.theme_capitals, Control.Switch(r.capitals) { r.copy(capitals = it) }),
        MakerRow("date", R.string.theme_date, Control.Switch(r.showsDate) { r.copy(showsDate = it) }),
        MakerRow("percent", R.string.theme_percent, Control.Switch(r.showsPercent) { r.copy(showsPercent = it) }),
    )
}

/** Every pattern in the order it is offered, with the plain ground last. */
private val Patterns = listOf(
    GroundPattern.Dots to R.string.pattern_dots, GroundPattern.Stripes to R.string.pattern_stripes, GroundPattern.Grid to R.string.pattern_grid,
    GroundPattern.Plus to R.string.pattern_plus, GroundPattern.Crates to R.string.pattern_crates, GroundPattern.Waves to R.string.pattern_waves,
    GroundPattern.Hive to R.string.pattern_hive, GroundPattern.Rings to R.string.pattern_rings, GroundPattern.Peaks to R.string.pattern_peaks,
    GroundPattern.Pads to R.string.pattern_pads, GroundPattern.None to R.string.pattern_none,
)

private fun steps(id: String, label: Int, value: Int, most: Int = ThemeRecipe.STEPS, set: (Int) -> ThemeRecipe) =
    MakerRow(id, label, Control.Steps(value, most, set))

private fun <T : Any> pick(id: String, label: Int, options: List<T>, names: List<Int>, now: T, set: (T) -> ThemeRecipe) =
    MakerRow(id, label, Control.Pick(options, names, options.indexOf(now)) { set(options[it]) })

/** What Left and Right make of a control. Null when there is nothing further that way. The colour wheel has no end. */
internal fun Control.turned(by: Int, isFast: Boolean): ThemeRecipe? = when (this) {
    is Control.Wheel -> set((value + by * if (isFast) FAST_TURN else TURN).mod(360))
    is Control.Steps -> (value + by).takeIf { it in 0..most }?.let(set)
    is Control.Pick -> if (selected < 0) set(if (by > 0) 0 else options.lastIndex) else (selected + by).takeIf { it in options.indices }?.let(set)
    is Control.Switch -> if (isOn == by > 0) null else set(by > 0)
    is Control.Picture, is Control.Name, is Control.Code, Control.FromPicture -> null
}

/** What a press makes of it: the next option, from the last one back to the first. */
internal fun Control.pressed(): ThemeRecipe? = when (this) {
    is Control.Pick -> set((selected + 1) % options.size)
    is Control.Switch -> set(!isOn)
    else -> null
}

private const val TURN = 6
private const val FAST_TURN = 12
