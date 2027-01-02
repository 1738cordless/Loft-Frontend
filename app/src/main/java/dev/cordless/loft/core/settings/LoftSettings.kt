package dev.cordless.loft.core.settings

import dev.cordless.loft.core.launch.LaunchPreference
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class HapticLevel { Off, Light, Full }

@Serializable
enum class GlyphStyle { Nintendo, Xbox }

@Serializable
enum class SecondScreen { Auto, Always, Off }

/** Home turns a page at a time, or slides along with the outline. */
@Serializable
enum class HomeMoves { Pages, Continuous }

@Serializable
data class LoftSettings(
    /** The id of a theme. The two that come with Loft are called Shiro and Kuro here too, as they always were. */
    val theme: String = ThemeRecipe.SHIRO,
    /** The theme for the hours after dark. Null wears the same one all day. */
    val nightTheme: String? = null,
    /** Whether it is dark outside. Loft keeps this in step with the clock. */
    val isNight: Boolean = false,
    val themes: List<ThemeRecipe> = emptyList(),
    /** Which of Loft's own looks these were last saved with. See [settled]. */
    val look: Int = 0,
    /** After how many minutes without a touch the screens show the clock and the library's pictures. 0 is never. */
    val restAfter: Int = 5,
    /** The letters of Loft dropping in when it starts. */
    val intro: Boolean = true,
    val soundsOn: Boolean = true,
    /** 0 to 10. */
    val soundVolume: Int = 7,
    val haptics: HapticLevel = HapticLevel.Light,
    val glyphs: GlyphStyle = GlyphStyle.Nintendo,
    /** 0.8.13 wrote true even without a choice. Only opt in on pads reporting literal letters. */
    @SerialName("reportNintendoXYByLetter") val nintendoLetters: Boolean = false,
    val reduceMotion: Boolean = false,
    /** The outline takes the colour of what it stands on, and light runs round it. */
    val dynamicOutline: Boolean = false,
    val outlineWeight: Int = 1,
    val uiHints: Boolean = true,
    val faceHints: Boolean = false,
    val showEmptyCells: Boolean = false,
    val secondScreen: SecondScreen = SecondScreen.Auto,
    /** True when the player has swapped the screens from Loft's first guess. */
    val screensSwapped: Boolean = false,
    /** Where apps and games open on dual-screen devices unless overridden per item or platform. */
    val launchScreen: LaunchPreference = LaunchPreference.Ask,
    /** How the grid of Home moves along. */
    val homeMoves: HomeMoves = HomeMoves.Pages,
    val checkForUpdates: Boolean = true,
    val lastUpdateCheck: Long = 0,
    val setupDone: Boolean = false,
    val mediaVolume: String = "internal",
    val mediaLimitMb: Int = 4096,
)

private const val GREY_LOOK = 1

/**
 * Settings from an older version, brought up to this one. Shiro and Kuro used to be blue and purple, so a player who
 * changed something else about one of them still has those two colours saved, and gets the new greys. Colours the
 * player chose stay.
 */
fun LoftSettings.settled(): LoftSettings = if (look >= GREY_LOOK) this else copy(
    look = GREY_LOOK,
    themes = themes.map {
        val isLofts = it.id == ThemeRecipe.SHIRO || it.id == ThemeRecipe.KURO
        if (isLofts && it.near == ThemeRecipe.NEAR && it.far == ThemeRecipe.FAR && it.vivid == ThemeRecipe.STEPS) it.copy(vivid = 0) else it
    },
)
