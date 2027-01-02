package dev.cordless.loft.core.settings

import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.ui.components.get
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Theme codes store these by their place in the list, so new ones only ever go to the end.

/** What the ground behind everything is printed with. */
@Serializable
enum class GroundPattern { Dots, Stripes, Grid, Plus, Crates, None, Waves, Hive, Rings, Peaks, Pads }

@Serializable
enum class PatternSize(val scale: Float) { Fine(0.7f), Normal(1f), Bold(1.8f) }

/** What the ground itself is: quiet paper, a soft run from one end of the accent to the other, or both ends at full strength. */
@Serializable
enum class GroundFill { Calm, Fade, Deep }

/** What lives on the ground: drawn in code, in the colours of the theme, and always slow. */
@Serializable
enum class LivingKind { None, Glow, Waves, Bubbles, Confetti, Stars, Beams, Blocks, Rain }

/** Which of the two screens it lives on. */
@Serializable
enum class LivingPlace { Both, Top, Bottom }

/** A picture of the player's own covers the screen, or is shown whole. */
@Serializable
enum class PictureFit { Fill, Whole }

/** Local adjustments to a wallpaper, not the blur or tint of the controls above it. */
@Serializable
data class PictureStyle(val dim: Int, val blur: Int, val fit: PictureFit)

/** What a console on the top screen stands in front of. */
@Serializable
enum class SceneKind { Band, Disc, Wave, Plain }

/** How the platforms beside the one in front stand: in a line, on a hill, or turned towards it like open doors. */
@Serializable
enum class ShelfKind { Straight, Arc, Turn }

/** Where a marquee stands on the background of its platform or game. The names in files are those of older versions. */
@Serializable
enum class MarqueePlace {
    Middle,
    @SerialName("Corner") Left,
    @SerialName("Low") Right,
}

@Serializable
enum class MarqueeSize(val scale: Float) { Small(0.72f), Normal(1f), Large(1.28f) }

/** Bars that grow out of the edge of the screen, or only what stands on them. */
@Serializable
enum class BarKind { Panel, Bare }

/** The places in the dock as little models or as flat marks. */
@Serializable
enum class DockKind { Models, Marks }

/** What pieces are made of: raised porcelain, flat paper, or panes the ground shines through. */
@Serializable
enum class SurfaceKind {
    Solid, Flat, Glass, Transparent;

    val transmitsLight get() = this == Glass || this == Transparent
}

@Serializable
enum class CornerKind(val scale: Float) { Square(0.34f), Soft(1f), Round(1.5f) }

@Serializable
enum class FrameKind(val scale: Float) { Slim(0.5f), Normal(1f), Wide(1.6f) }

/** The outline around what has focus: two colours running round it, one plain line, four corners, or a thin line with a strong light. */
@Serializable
enum class CursorKind {
    Ring, Plain, Corners, Glow;

    val hasTwoColours get() = this == Ring || this == Corners
}

/** What marks and plates are coloured with: black and white, the accent, or a colour of their own each. */
@Serializable
enum class IconKind { Mono, Accent, Colour }

/** The cards of the platforms, which come as a white and a black set. By itself a theme takes the one that matches it. */
@Serializable
enum class CardKind { Match, White, Black }

/**
 * Everything a player can change about how Loft looks, in a handful of choices. Every colour on screen is
 * worked out from these, so no combination can end up with words nobody can read.
 */
@Serializable
data class ThemeRecipe(
    val id: String,
    /** Empty for Loft's own themes, whose names are translated. */
    val name: String = "",
    val dark: Boolean = false,
    /** The two ends of the accent, as places on the colour wheel from 0 to 359. */
    val near: Int = NEAR,
    val far: Int = FAR,
    /** How strong the accent is, 0 for grey up to [STEPS]. */
    val vivid: Int = STEPS,
    /** The colour mixed into white and black, and how much of it. */
    val tintHue: Int = TINT,
    val tint: Int = 0,
    val fill: GroundFill = GroundFill.Calm,
    val pattern: GroundPattern = GroundPattern.Dots,
    val patternSize: PatternSize = PatternSize.Normal,
    /** The print moves slowly across the ground. */
    val drifts: Boolean = false,
    val topPicture: String? = null,
    val bottomPicture: String? = null,
    /** How far the player's own pictures step back behind what stands on them. */
    val dim: Int = 4,
    val surface: SurfaceKind = SurfaceKind.Solid,
    val corners: CornerKind = CornerKind.Soft,
    val frame: FrameKind = FrameKind.Normal,
    val cursor: CursorKind = CursorKind.Ring,
    /** 0 to [WIDEST]. */
    val cursorWidth: Int = 2,
    val icons: IconKind = IconKind.Mono,
    val cards: CardKind = CardKind.Match,
    val scene: SceneKind = SceneKind.Band,
    val shelf: ShelfKind = ShelfKind.Straight,
    val marquee: MarqueePlace = MarqueePlace.Middle,
    val marqueeSize: MarqueeSize = MarqueeSize.Normal,
    /** How dark a background gets behind its marquee. In the middle it is as dark as Loft finds right. */
    val shade: Int = STEPS / 2,
    /** Names on the top screen in capitals. */
    val capitals: Boolean = false,
    val bars: BarKind = BarKind.Panel,
    val dock: DockKind = DockKind.Models,
    val showsDate: Boolean = true,
    val showsPercent: Boolean = true,
    val living: LivingKind = LivingKind.None,
    val livingPlace: LivingPlace = LivingPlace.Both,
    /** 0 stands still, [PACE] is how fast Loft would have it. */
    val pace: Int = PACE,
    /** How clearly it stands out from the ground. */
    val presence: Int = STEPS / 2,
    val pictureFit: PictureFit = PictureFit.Fill,
    /** How far the player's own pictures are out of focus. */
    val blur: Int = 0,
    /** The theme by Loft that a theme of the player's own started from. */
    val from: String? = null,
    /** Surface optics, independent of the wallpaper and its dimmer. */
    val glassBlur: Int = 6,
    val glassTint: Int = 4,
    /** The last hand-picked colours stay with the theme even while following the global setting. */
    val customOutline: Boolean = false,
    val outlineNear: Int = NEAR,
    val outlineFar: Int = FAR,
    /** Unlinking snapshots the bottom settings. The original fields keep their meaning for old files and codes. */
    val bottomStyle: PictureStyle? = null,
) {
    fun usesDynamicOutline(enabled: Boolean) = enabled && !customOutline

    /** False for Loft's own themes, also for the player's version of one. */
    val isOwn get() = originalOf(id) == null

    /** Only white, grey and black. */
    val isGrey get() = vivid <= 0

    val hasPaleCards get() = cards == CardKind.White || (cards == CardKind.Match && !dark)

    /** How much more or less of a shade than Loft would lay over a background, from 0 to 2. */
    val shadeScale get() = shade * 2f / STEPS

    /** What moves on this screen. A picture of the player's own takes its place. */
    fun livingOn(isTop: Boolean): LivingKind {
        val isHere = livingPlace == LivingPlace.Both || (livingPlace == LivingPlace.Top) == isTop
        return if (isHere && pictureOn(isTop) == null) living else LivingKind.None
    }

    fun pictureOn(isTop: Boolean) = if (isTop) topPicture else bottomPicture

    // Older versions allowed different media but only one set of adjustments. Don't overwrite either picture.
    val screensLinked get() = bottomStyle == null && topPicture == bottomPicture
    fun pictureFitOn(isTop: Boolean) = if (isTop) pictureFit else bottomStyle?.fit ?: pictureFit
    fun blurOn(isTop: Boolean) = if (isTop) blur else bottomStyle?.blur ?: blur
    fun dimOn(isTop: Boolean) = if (isTop) dim else bottomStyle?.dim ?: dim

    internal fun styleOn(isTop: Boolean) = PictureStyle(dimOn(isTop), blurOn(isTop), pictureFitOn(isTop))

    /** Re-link from the tab the player chose, never implicitly from the top. */
    internal fun linkScreens(link: Boolean, isTop: Boolean): ThemeRecipe {
        if (link == screensLinked) return this
        if (!link) return copy(bottomStyle = styleOn(false))
        val picture = pictureOn(isTop)
        return copy(topPicture = picture, bottomPicture = picture, bottomStyle = null,
            dim = dimOn(isTop), blur = blurOn(isTop), pictureFit = pictureFitOn(isTop))
    }

    /** The local override stays on the device with its media. Keep the existing portable format. */
    fun shareCode() = ThemeCode.of(this)

    val pictures get() = listOfNotNull(topPicture, bottomPicture)

    /** The same with every number inside its range, whatever a file says. */
    fun clean() = copy(
        near = near.mod(360), far = far.mod(360), vivid = vivid.coerceIn(0, STEPS), tintHue = tintHue.mod(360), tint = tint.coerceIn(0, STEPS),
        pace = pace.coerceIn(0, STEPS), presence = presence.coerceIn(0, STEPS), blur = blur.coerceIn(0, STEPS),
        bottomStyle = bottomStyle?.let { it.copy(dim = it.dim.coerceIn(0, STEPS), blur = it.blur.coerceIn(0, STEPS)) },
        glassBlur = glassBlur.coerceIn(0, STEPS), glassTint = glassTint.coerceIn(0, STEPS),
        outlineNear = outlineNear.mod(360), outlineFar = outlineFar.mod(360),
        dim = dim.coerceIn(0, STEPS), shade = shade.coerceIn(0, STEPS), cursorWidth = cursorWidth.coerceIn(0, WIDEST), name = name.take(LONGEST_NAME),
    )

    companion object {
        const val SHIRO = "Shiro"
        const val KURO = "Kuro"
        const val STEPS = 10
        const val PACE = 4
        const val WIDEST = 4
        const val LONGEST_NAME = 20
        const val NEAR = 248
        const val FAR = 298
        const val TINT = 268
    }
}

/** Shiro is white and Kuro is black, with greys in between and no other colour: the games bring theirs. Everything else starts from one of these. */
val ShiroRecipe = ThemeRecipe(ThemeRecipe.SHIRO, vivid = 0)
val KuroRecipe = ThemeRecipe(ThemeRecipe.KURO, dark = true, vivid = 0)

val BuiltInThemes = listOf(ShiroRecipe, KuroRecipe)

/** How Loft made the theme [id]. Null for a theme of the player's own. */
fun originalOf(id: String?): ThemeRecipe? = BuiltInThemes.firstOrNull { it.id == id } ?: MoreThemes.firstOrNull { it.id == id }

/**
 * Shiro and Kuro, the player's in the order they were made, and the others by Loft. One of Loft's that the player
 * changed is saved among the player's under its own id, and stands in the place of the original here.
 */
val LoftSettings.allThemes: List<ThemeRecipe> get() = BuiltInThemes.map(::versionOf) + themes.filter { it.isOwn } + MoreThemes.map(::versionOf)

/** The name stays Loft's, so it is always clear which theme it was. */
private fun LoftSettings.versionOf(original: ThemeRecipe) = themes.firstOrNull { it.id == original.id }?.copy(name = original.name) ?: original

/** True for a theme by Loft that the player made different. */
fun LoftSettings.isChanged(id: String) = originalOf(id)?.let { versionOf(it).clean() != it } == true

/** Keeps [theme] in place of the one with its id. One of Loft's that is as it came again needs no keeping. */
fun LoftSettings.keeping(theme: ThemeRecipe): LoftSettings {
    val kept = theme.clean()
    val original = originalOf(theme.id) ?: return copy(themes = if (themes.any { it.id == kept.id }) themes.map { if (it.id == kept.id) kept else it } else themes + kept)
    val others = themes.filterNot { it.id == original.id }
    return copy(themes = if (kept.copy(name = original.name) == original) others else others + kept.copy(name = original.name))
}

/** Undoes everything the player changed about one of Loft's themes. */
fun LoftSettings.asItCame(id: String) = if (originalOf(id) == null) this else copy(themes = themes.filterNot { it.id == id })

/** The theme in use, which may be another one at night. One that is gone leaves Shiro behind. */
val LoftSettings.recipe: ThemeRecipe get() = (allThemes.firstOrNull { it.id == wornId } ?: versionOf(ShiroRecipe)).clean()

private val LoftSettings.wornId get() = nightTheme?.takeIf { isNight } ?: theme

/** Wears the theme [id] now: by day or by night, when those are kept apart. */
fun LoftSettings.wearing(id: String) = if (nightTheme != null && isNight) copy(nightTheme = id) else copy(theme = id)

/** From seven in the evening to seven in the morning. */
fun isNightAt(hour: Int) = hour !in DAWN until DUSK

private const val DAWN = 7
private const val DUSK = 19
