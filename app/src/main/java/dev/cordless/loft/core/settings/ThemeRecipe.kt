package dev.cordless.loft.core.settings

import androidx.compose.ui.unit.coerceIn
import dev.cordless.loft.ui.components.get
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

/** What a console on the top screen stands in front of. */
@Serializable
enum class SceneKind { Band, Disc, Wave, Plain }

/** How the platforms beside the one in front stand: in a line, on a hill, or turned towards it like open doors. */
@Serializable
enum class ShelfKind { Straight, Arc, Turn }

/** Where a marquee stands on the background of its platform or game. */
@Serializable
enum class MarqueePlace { Middle, Corner, Low }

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
enum class SurfaceKind { Solid, Flat, Glass }

@Serializable
enum class CornerKind(val scale: Float) { Square(0.34f), Soft(1f), Round(1.5f) }

@Serializable
enum class FrameKind(val scale: Float) { Slim(0.5f), Normal(1f), Wide(1.6f) }

/** The outline around what has focus: two colours running round it, one plain line, four corners, or a thin line with a strong light. */
@Serializable
enum class CursorKind { Ring, Plain, Corners, Glow }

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
) {
    val isOwn get() = id != SHIRO && id != KURO && MoreThemes.none { it.id == id }

    val hasPaleCards get() = cards == CardKind.White || (cards == CardKind.Match && !dark)

    /** How much more or less of a shade than Loft would lay over a background, from 0 to 2. */
    val shadeScale get() = shade * 2f / STEPS

    val pictures get() = listOfNotNull(topPicture, bottomPicture)

    /** The same with every number inside its range, whatever a file says. */
    fun clean() = copy(
        near = near.mod(360), far = far.mod(360), vivid = vivid.coerceIn(0, STEPS), tintHue = tintHue.mod(360), tint = tint.coerceIn(0, STEPS),
        dim = dim.coerceIn(0, STEPS), shade = shade.coerceIn(0, STEPS), cursorWidth = cursorWidth.coerceIn(0, WIDEST), name = name.take(LONGEST_NAME),
    )

    companion object {
        const val SHIRO = "Shiro"
        const val KURO = "Kuro"
        const val STEPS = 10
        const val WIDEST = 4
        const val LONGEST_NAME = 20
        const val NEAR = 248
        const val FAR = 298
        const val TINT = 268
    }
}

/** Shiro is light and Kuro is dark. These two come with Loft and never change. */
val ShiroRecipe = ThemeRecipe(ThemeRecipe.SHIRO)
val KuroRecipe = ThemeRecipe(ThemeRecipe.KURO, dark = true)

val BuiltInThemes = listOf(ShiroRecipe, KuroRecipe)

/** Shiro and Kuro, the player's in the order they were made, and the others by Loft. */
val LoftSettings.allThemes: List<ThemeRecipe> get() = BuiltInThemes + themes.filter { it.isOwn } + MoreThemes

/** The theme in use, which may be another one at night. One that is gone leaves Shiro behind. */
val LoftSettings.recipe: ThemeRecipe get() = (allThemes.firstOrNull { it.id == wornId } ?: ShiroRecipe).clean()

private val LoftSettings.wornId get() = nightTheme?.takeIf { isNight } ?: theme

/** Wears the theme [id] now: by day or by night, when those are kept apart. */
fun LoftSettings.wearing(id: String) = if (nightTheme != null && isNight) copy(nightTheme = id) else copy(theme = id)

/** From seven in the evening to seven in the morning. */
fun isNightAt(hour: Int) = hour !in DAWN until DUSK

private const val DAWN = 7
private const val DUSK = 19
