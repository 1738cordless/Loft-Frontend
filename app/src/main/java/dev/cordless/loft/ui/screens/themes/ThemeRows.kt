package dev.cordless.loft.ui.screens.themes

import androidx.annotation.StringRes
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.BarKind
import dev.cordless.loft.core.settings.CardKind
import dev.cordless.loft.core.settings.CornerKind
import dev.cordless.loft.core.settings.CuratedThemes
import dev.cordless.loft.core.settings.CursorKind
import dev.cordless.loft.core.settings.DockKind
import dev.cordless.loft.core.settings.FrameKind
import dev.cordless.loft.core.settings.GroundFill
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.LivingKind
import dev.cordless.loft.core.settings.LivingPlace
import dev.cordless.loft.core.settings.MarqueePlace
import dev.cordless.loft.core.settings.MarqueeSize
import dev.cordless.loft.core.settings.PatternSize
import dev.cordless.loft.core.settings.PictureFit
import dev.cordless.loft.core.settings.PictureStyle
import dev.cordless.loft.core.settings.SceneKind
import dev.cordless.loft.core.settings.ShelfKind
import dev.cordless.loft.core.settings.SurfaceKind
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.core.settings.originalOf

/** The pages of the theme maker. */
enum class MakerTab(@param:StringRes val label: Int) {
    Ground(R.string.maker_ground),
    Colour(R.string.maker_colour),
    Shape(R.string.maker_shape),
    Layout(R.string.maker_layout),
    Top(R.string.maker_top),
    Bottom(R.string.maker_bottom),
    Details(R.string.maker_details),
}

/** Two ends of an accent that go well together, so nobody has to find them on the colour wheel. */
data class AccentPair(@param:StringRes val label: Int, val near: Int, val far: Int, val vivid: Int = ThemeRecipe.STEPS)

private fun starterAccent(@StringRes label: Int, id: String) = CuratedThemes.single { it.id == id }.let {
    AccentPair(label, it.near, it.far, it.vivid)
}

internal val AccentPairs = listOf(
    AccentPair(R.string.accent_loft, ThemeRecipe.NEAR, ThemeRecipe.FAR, 0),
    AccentPair(R.string.accent_iris, ThemeRecipe.NEAR, ThemeRecipe.FAR),
    AccentPair(R.string.accent_ocean, 224, 271, 7),
    AccentPair(R.string.accent_mint, 156, 209, 6),
    AccentPair(R.string.accent_meadow, 108, 162, 5),
    AccentPair(R.string.accent_ember, 62, 21, 7),
    AccentPair(R.string.accent_sunset, 33, 341, 6),
    AccentPair(R.string.accent_rose, 8, 323, 5),
    AccentPair(R.string.accent_grape, 319, 267, 6),
    AccentPair(R.string.accent_gold, 102, 65, 6),
    starterAccent(R.string.accent_atrium, "loft-asagi"),
    starterAccent(R.string.accent_lamp, "loft-kohaku"),
    starterAccent(R.string.accent_blue_hour, "loft-fuji"),
)

/** What stands at the right end of a row, and how Left and Right change it. */
sealed interface Control {
    /** A place on the colour wheel, 0 to 359. */
    data class Wheel(val value: Int, val set: (Int) -> ThemeRecipe) : Control

    data class Steps(val value: Int, val most: Int, val set: (Int) -> ThemeRecipe) : Control

    /** Every option drawn as what it does. [names] says the same in words. */
    data class Pick(val options: List<Any>, val names: List<Int>, val selected: Int, val set: (Int) -> ThemeRecipe) : Control

    data class Switch(val isOn: Boolean, val set: (Boolean) -> ThemeRecipe) : Control

    data class Picture(val isTop: Boolean, val name: String?, val both: Boolean = false) : Control

    data class Name(val name: String) : Control

    /** Takes the accent out of the player's own picture. */
    data object FromPicture : Control
    data class Code(val code: String) : Control

    data class Do(val deed: Deed, @param:StringRes val about: Int) : Control
}

internal enum class OutlineMode { Automatic, Custom }

internal data class OutlinePreset(val near: Int, val far: Int)

/**
 * One thing to change. [group] is the heading it stands under, if its page has any. [take] copies what the row changes,
 * and nothing else, from one theme to another: that is how a single row goes back to how it came.
 */
class MakerRow(
    val id: String, @param:StringRes val label: Int, val control: Control, @param:StringRes val group: Int? = null,
    val take: (from: ThemeRecipe, to: ThemeRecipe) -> ThemeRecipe = { _, to -> to },
) {
    fun isChanged(original: ThemeRecipe, now: ThemeRecipe) = take(original, now) != now
}

/** What a row does when it is pressed, for the few that change no value. */
enum class Deed { SaveAsNew, Reset, Save, Picture, ClearMedia }

/** Everything that can be changed on one page of the maker, for the theme as it is now. [isChanged] is about one of Loft's. */
internal fun rowsOf(
    tab: MakerTab, r: ThemeRecipe, isChanged: Boolean = false, dynamicOutline: Boolean = false, saved: List<ThemeRecipe> = emptyList(),
): List<MakerRow> = when (tab) {
    MakerTab.Ground -> buildList {
        addAll(pictureRows(r))
        // Keep the animation in the recipe. Removing the last picture brings its controls back.
        if (r.pictures.isEmpty()) addAll(livingRows(r))
        if (r.topPicture == null || r.bottomPicture == null) addAll(groundRows(r))
    }
    MakerTab.Colour -> listOf(
        pick("dark", R.string.theme_light_dark, listOf(false, true), listOf(R.string.theme_light, R.string.theme_dark), r.dark, { a, b -> b.copy(dark = a.dark) }) { r.copy(dark = it) },
        MakerRow(
            "pair", R.string.theme_accent,
            Control.Pick(
                AccentPairs, AccentPairs.map { it.label },
                AccentPairs.indexOfFirst { it.near == r.near && it.far == r.far && it.vivid == r.vivid },
            ) { i -> AccentPairs[i].let { r.copy(near = it.near, far = it.far, vivid = it.vivid) } },
        ) { a, b -> b.copy(near = a.near, far = a.far, vivid = a.vivid) },
        MakerRow("near", R.string.theme_near, Control.Wheel(r.near) { r.copy(near = it) }) { a, b -> b.copy(near = a.near) },
        MakerRow("far", R.string.theme_far, Control.Wheel(r.far) { r.copy(far = it) }) { a, b -> b.copy(far = a.far) },
        steps("vivid", R.string.theme_vivid, r.vivid, take = { a, b -> b.copy(vivid = a.vivid) }) { r.copy(vivid = it) },
        steps("tint", R.string.theme_tint, r.tint, take = { a, b -> b.copy(tint = a.tint) }) { r.copy(tint = it) },
        MakerRow("tintHue", R.string.theme_tint_hue, Control.Wheel(r.tintHue) { r.copy(tintHue = it) }) { a, b -> b.copy(tintHue = a.tintHue) },
        pick(
            "icons", R.string.theme_icons, IconKind.entries,
            listOf(R.string.icons_mono, R.string.icons_accent, R.string.icons_colour), r.icons, { a, b -> b.copy(icons = a.icons) },
        ) { r.copy(icons = it) },
    ).filter { it.id != "tintHue" || r.tint > 0 }
    MakerTab.Shape -> outlineRows(r, dynamicOutline, saved) + listOfNotNull(
        pick(
            "surface", R.string.theme_surface, SurfaceKind.entries,
            listOf(R.string.surface_solid, R.string.surface_flat, R.string.surface_glass, R.string.surface_transparent), r.surface, { a, b -> b.copy(surface = a.surface) },
        ) { r.copy(surface = it) },
        steps("glassBlur", R.string.theme_glass_blur, r.glassBlur, take = { a, b -> b.copy(glassBlur = a.glassBlur) }) { r.copy(glassBlur = it) }
            .takeIf { r.surface == SurfaceKind.Glass },
        steps("glassTint", R.string.theme_glass_tint, r.glassTint, take = { a, b -> b.copy(glassTint = a.glassTint) }) { r.copy(glassTint = it) }
            .takeIf { r.surface.transmitsLight },
        pick(
            "corners", R.string.theme_corners, CornerKind.entries,
            listOf(R.string.corners_square, R.string.corners_soft, R.string.corners_round), r.corners, { a, b -> b.copy(corners = a.corners) },
        ) { r.copy(corners = it) },
        pick(
            "frame", R.string.theme_frame, FrameKind.entries,
            listOf(R.string.frame_slim, R.string.frame_normal, R.string.frame_wide), r.frame, { a, b -> b.copy(frame = a.frame) },
        ) { r.copy(frame = it) },
    )
    MakerTab.Top, MakerTab.Bottom -> panelRows(r, tab == MakerTab.Top)
    MakerTab.Layout -> listOf(
        pick(
            "shelf", R.string.theme_shelf, ShelfKind.entries,
            listOf(R.string.shelf_straight, R.string.shelf_arc, R.string.shelf_turn), r.shelf, { a, b -> b.copy(shelf = a.shelf) },
        ) { r.copy(shelf = it) },
        pick(
            "cards", R.string.theme_cards, CardKind.entries,
            listOf(R.string.cards_match, R.string.cards_white, R.string.cards_black), r.cards, { a, b -> b.copy(cards = a.cards) },
        ) { r.copy(cards = it) },
        pick(
            "scene", R.string.theme_scene, SceneKind.entries,
            listOf(R.string.scene_band, R.string.scene_disc, R.string.scene_wave, R.string.scene_plain), r.scene, { a, b -> b.copy(scene = a.scene) },
        ) { r.copy(scene = it) },
        pick("dock", R.string.theme_dock, DockKind.entries, listOf(R.string.dock_models, R.string.dock_marks), r.dock, { a, b -> b.copy(dock = a.dock) }) { r.copy(dock = it) },
        pick("bars", R.string.theme_bars, BarKind.entries, listOf(R.string.bars_panel, R.string.bars_bare), r.bars, { a, b -> b.copy(bars = a.bars) }) { r.copy(bars = it) },
        pick(
            "marquee", R.string.theme_marquee, MarqueePlace.entries,
            listOf(R.string.marquee_middle, R.string.marquee_left, R.string.marquee_right), r.marquee, { a, b -> b.copy(marquee = a.marquee) },
        ) { r.copy(marquee = it) },
        pick(
            "marqueeSize", R.string.theme_marquee_size, MarqueeSize.entries,
            listOf(R.string.size_small, R.string.size_normal, R.string.size_large), r.marqueeSize, { a, b -> b.copy(marqueeSize = a.marqueeSize) },
        ) { r.copy(marqueeSize = it) },
        steps("shade", R.string.theme_shade, r.shade, take = { a, b -> b.copy(shade = a.shade) }) { r.copy(shade = it) },
    )
    MakerTab.Details -> listOfNotNull(
        MakerRow("name", R.string.theme_name, Control.Name(r.name)).takeIf { r.isOwn },
        MakerRow("save", R.string.theme_save, Control.Do(Deed.Save, R.string.theme_save_about)).takeIf { r.isOwn },
        MakerRow("reset", R.string.theme_reset, Control.Do(Deed.Reset, R.string.theme_reset_about)).takeIf { isChanged },
        MakerRow("new", R.string.theme_save_new, Control.Do(Deed.SaveAsNew, R.string.theme_save_new_about)),
        switch("capitals", R.string.theme_capitals, r.capitals, { a, b -> b.copy(capitals = a.capitals) }) { r.copy(capitals = it) },
        switch("date", R.string.theme_date, r.showsDate, { a, b -> b.copy(showsDate = a.showsDate) }) { r.copy(showsDate = it) },
        switch("percent", R.string.theme_percent, r.showsPercent, { a, b -> b.copy(showsPercent = a.showsPercent) }) { r.copy(showsPercent = it) },
        MakerRow("code", R.string.theme_code, Control.Code(r.shareCode())),
    )
}

private fun outlineRows(r: ThemeRecipe, dynamic: Boolean, saved: List<ThemeRecipe>) = buildList {
    add(pick(
        "cursor", R.string.theme_cursor, CursorKind.entries,
        listOf(R.string.cursor_ring, R.string.cursor_plain, R.string.cursor_corners, R.string.cursor_glow), r.cursor, { a, b -> b.copy(cursor = a.cursor) },
    ) { r.copy(cursor = it) })
    add(pick(
        "outlineMode", R.string.theme_outline_source, OutlineMode.entries,
        listOf(if (dynamic) R.string.theme_outline_dynamic else R.string.theme_outline_default, R.string.theme_outline_custom),
        if (r.customOutline) OutlineMode.Custom else OutlineMode.Automatic, { a, b -> b.copy(customOutline = a.customOutline) },
    ) { r.copy(customOutline = it == OutlineMode.Custom) })
    if (r.customOutline) {
        val two = r.cursor.hasTwoColours
        fun transfer(from: ThemeRecipe, to: ThemeRecipe) = to.copy(outlineNear = from.outlineNear, outlineFar = if (two) from.outlineFar else to.outlineFar)
        val presets = AccentPairs.drop(1)
        add(pick(
            "outlinePalette", R.string.theme_outline_palette,
            presets.map { OutlinePreset(it.near, if (two) it.far else r.outlineFar) }, presets.map { it.label },
            OutlinePreset(r.outlineNear, r.outlineFar), ::transfer,
        ) { r.copy(outlineNear = it.near, outlineFar = it.far) })
        add(MakerRow("outlineNear", if (two) R.string.theme_outline_first else R.string.theme_outline_single,
            Control.Wheel(r.outlineNear) { r.copy(outlineNear = it) }) { a, b -> b.copy(outlineNear = a.outlineNear) })
        if (two) add(MakerRow("outlineFar", R.string.theme_outline_second,
            Control.Wheel(r.outlineFar) { r.copy(outlineFar = it) }) { a, b -> b.copy(outlineFar = a.outlineFar) })
        // Other saved themes are the swatch library. Never change its order as this theme is edited.
        val pairs = saved.filter { it.id != r.id && (it.customOutline || it.outlineNear != ThemeRecipe.NEAR || it.outlineFar != ThemeRecipe.FAR) }
            .map { it.clean() }.distinctBy { it.outlineNear to if (two) it.outlineFar else it.outlineNear }
            .map { source -> originalOf(source.id)?.let { source.copy(name = it.name) } ?: source }
        if (pairs.isNotEmpty()) {
            val selected = pairs.indexOfFirst { transfer(it, r) == r }
            add(MakerRow("savedColours", R.string.theme_saved_colours,
                Control.Pick(pairs, pairs.map { R.string.theme_saved_colours }, selected) { transfer(pairs[it], r) }, take = ::transfer))
        }
    }
    add(steps("width", R.string.theme_cursor_width, r.cursorWidth, ThemeRecipe.WIDEST, take = { a, b -> b.copy(cursorWidth = a.cursorWidth) }) { r.copy(cursorWidth = it) })
}

private fun livingRows(r: ThemeRecipe): List<MakerRow> {
    val moves = r.living != LivingKind.None
    return listOfNotNull(
        pick("living", R.string.theme_living, LivingKind.entries, LivingNames, r.living, { a, b -> b.copy(living = a.living) }, R.string.group_living) { r.copy(living = it) },
        pick(
            "livingPlace", R.string.theme_living_place, LivingPlace.entries,
            listOf(R.string.place_both, R.string.place_top, R.string.place_bottom), r.livingPlace, { a, b -> b.copy(livingPlace = a.livingPlace) }, R.string.group_living,
        ) { r.copy(livingPlace = it) }.takeIf { moves },
        steps("pace", R.string.theme_pace, r.pace, group = R.string.group_living, take = { a, b -> b.copy(pace = a.pace) }) { r.copy(pace = it) }.takeIf { moves },
        steps("presence", R.string.theme_presence, r.presence, group = R.string.group_living, take = { a, b -> b.copy(presence = a.presence) }) { r.copy(presence = it) }
            .takeIf { moves },
    )
}

private fun panelRows(r: ThemeRecipe, isTop: Boolean) = buildList {
    val linked = r.screensLinked
    add(MakerRow("link", R.string.theme_link_backgrounds, Control.Switch(linked) { r.linkScreens(it, isTop) }))
    val label = when {
        linked -> R.string.place_both
        isTop -> R.string.place_top
        else -> R.string.place_bottom
    }
    val picture = r.pictureOn(isTop)
    add(MakerRow(if (isTop) "top" else "bottom", label, Control.Picture(isTop, picture, linked)) { _, b ->
        when {
            linked -> b.copy(topPicture = null, bottomPicture = null)
            isTop -> b.copy(topPicture = null)
            else -> b.copy(bottomPicture = null)
        }
    })
    if (picture != null) addAll(adjustments(r, isTop))
    // These are shortcuts to existing layout controls, not second copies of those settings.
    val layout = if (isTop) setOf("scene", "marquee", "marqueeSize", "shade") else setOf("shelf", "cards", "dock")
    addAll(rowsOf(MakerTab.Layout, r).filter { it.id in layout })
}

private fun pictureRows(r: ThemeRecipe): List<MakerRow> {
    val group = R.string.group_own
    return listOf(
        MakerRow("picture", R.string.start_picture, Control.Do(Deed.Picture, R.string.start_picture_about), group),
        // Remove must work even on a copy that already had a picture when the maker opened.
        MakerRow("top", R.string.theme_top_picture, Control.Picture(true, r.topPicture), group) { _, b -> b.copy(topPicture = null) },
        MakerRow("bottom", R.string.theme_bottom_picture, Control.Picture(false, r.bottomPicture), group) { _, b -> b.copy(bottomPicture = null) },
    ) + if (r.pictures.isEmpty()) emptyList() else buildList {
        add(MakerRow("clearMedia", R.string.theme_clear_media, Control.Do(Deed.ClearMedia, R.string.theme_clear_media_about), group))
        if (r.bottomStyle == null) addAll(adjustments(r, isTop = null))
        add(MakerRow("colours", R.string.theme_from_picture, Control.FromPicture, group))
    }
}

/** The original Background page adjusts both. A split tab adjusts only its own screen. */
private fun adjustments(r: ThemeRecipe, isTop: Boolean?): List<MakerRow> {
    val group = if (isTop == null) R.string.group_own else null
    val top = isTop != false
    val current = r.styleOn(top)
    fun ThemeRecipe.adjust(change: (PictureStyle) -> PictureStyle): ThemeRecipe {
        val style = change(styleOn(top))
        if (style == styleOn(top)) return this
        return when {
            isTop == null || screensLinked -> copy(dim = style.dim, blur = style.blur, pictureFit = style.fit)
            top -> copy(dim = style.dim, blur = style.blur, pictureFit = style.fit, bottomStyle = styleOn(false))
            else -> copy(bottomStyle = style)
        }
    }
    return listOf(
        pick("fit", R.string.theme_fit, PictureFit.entries, listOf(R.string.fit_fill, R.string.fit_whole), current.fit,
            { a, b -> b.adjust { it.copy(fit = a.pictureFitOn(top)) } }, group) { fit -> r.adjust { it.copy(fit = fit) } },
        steps("dim", R.string.theme_dim, current.dim, group = group, take = { a, b -> b.adjust { it.copy(dim = a.dimOn(top)) } }) { dim -> r.adjust { it.copy(dim = dim) } },
        steps("blur", R.string.theme_blur, current.blur, group = group, take = { a, b -> b.adjust { it.copy(blur = a.blurOn(top)) } }) { blur -> r.adjust { it.copy(blur = blur) } },
    )
}

private fun groundRows(r: ThemeRecipe): List<MakerRow> {
    val group = R.string.group_ground
    val hasPrint = r.pattern != GroundPattern.None
    return listOfNotNull(
        pick(
            "fill", R.string.theme_fill, GroundFill.entries, listOf(R.string.fill_calm, R.string.fill_fade, R.string.fill_deep), r.fill, { a, b -> b.copy(fill = a.fill) }, group,
        ) { r.copy(fill = it) },
        pick("pattern", R.string.theme_pattern, Patterns.map { it.first }, Patterns.map { it.second }, r.pattern, { a, b -> b.copy(pattern = a.pattern) }, group) {
            r.copy(pattern = it)
        },
        pick(
            "patternSize", R.string.theme_pattern_size, PatternSize.entries,
            listOf(R.string.size_small, R.string.size_normal, R.string.size_large), r.patternSize, { a, b -> b.copy(patternSize = a.patternSize) }, group,
        ) { r.copy(patternSize = it) }.takeIf { hasPrint },
        switch("drifts", R.string.theme_drifts, r.drifts, { a, b -> b.copy(drifts = a.drifts) }, group) { r.copy(drifts = it) }.takeIf { hasPrint && r.pictures.isEmpty() },
    )
}

internal val LivingNames = listOf(
    R.string.living_none, R.string.living_glow, R.string.living_waves, R.string.living_bubbles, R.string.living_confetti,
    R.string.living_stars, R.string.living_beams, R.string.living_blocks, R.string.living_rain,
)

/** Every pattern in the order it is offered, with the plain ground last. */
private val Patterns = listOf(
    GroundPattern.Dots to R.string.pattern_dots, GroundPattern.Stripes to R.string.pattern_stripes, GroundPattern.Grid to R.string.pattern_grid,
    GroundPattern.Plus to R.string.pattern_plus, GroundPattern.Crates to R.string.pattern_crates, GroundPattern.Waves to R.string.pattern_waves,
    GroundPattern.Hive to R.string.pattern_hive, GroundPattern.Rings to R.string.pattern_rings, GroundPattern.Peaks to R.string.pattern_peaks,
    GroundPattern.Pads to R.string.pattern_pads, GroundPattern.None to R.string.pattern_none,
)

private typealias Take = (ThemeRecipe, ThemeRecipe) -> ThemeRecipe

private fun steps(id: String, label: Int, value: Int, most: Int = ThemeRecipe.STEPS, group: Int? = null, take: Take, set: (Int) -> ThemeRecipe) =
    MakerRow(id, label, Control.Steps(value, most, set), group, take)

private fun switch(id: String, label: Int, isOn: Boolean, take: Take, group: Int? = null, set: (Boolean) -> ThemeRecipe) =
    MakerRow(id, label, Control.Switch(isOn, set), group, take)

private fun <T : Any> pick(id: String, label: Int, options: List<T>, names: List<Int>, now: T, take: Take, group: Int? = null, set: (T) -> ThemeRecipe) =
    MakerRow(id, label, Control.Pick(options, names, options.indexOf(now)) { set(options[it]) }, group, take)

/** Move only the displayed value. Its setter stays bound to the committed recipe, even on a reversal. */
internal fun Control.turned(by: Int, isFast: Boolean): Control? = when (this) {
    is Control.Wheel -> copy(value = (value + by * if (isFast) FAST_TURN else TURN).mod(360))
    is Control.Steps -> (value + by).takeIf { it in 0..most }?.let { copy(value = it) }
    is Control.Pick -> {
        val next = if (selected >= 0) selected + by else if (by > 0) 0 else options.lastIndex
        if (next in options.indices) copy(selected = next) else null
    }
    is Control.Switch -> if (isOn == (by > 0)) null else copy(isOn = by > 0)
    is Control.Picture, is Control.Name, is Control.Code, is Control.Do, Control.FromPicture -> null
}

private const val TURN = 6
private const val FAST_TURN = 12
