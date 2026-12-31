package dev.cordless.loft.core.settings

import dev.cordless.loft.core.launch.LaunchPreference
import kotlinx.serialization.Serializable

@Serializable
enum class HapticLevel { Off, Light, Full }

@Serializable
enum class GlyphStyle { Nintendo, Xbox }

@Serializable
enum class SecondScreen { Auto, Always, Off }

@Serializable
data class LoftSettings(
    /** The id of a theme. The two that come with Loft are called Shiro and Kuro here too, as they always were. */
    val theme: String = ThemeRecipe.SHIRO,
    /** The theme for the hours after dark. Null wears the same one all day. */
    val nightTheme: String? = null,
    /** Whether it is dark outside. Loft keeps this in step with the clock. */
    val isNight: Boolean = false,
    val themes: List<ThemeRecipe> = emptyList(),
    /** After how many minutes without a touch the screens show the clock and the library's pictures. 0 is never. */
    val restAfter: Int = 5,
    /** The letters of Loft dropping in when it starts. */
    val intro: Boolean = true,
    val soundsOn: Boolean = true,
    /** 0 to 10. */
    val soundVolume: Int = 7,
    val haptics: HapticLevel = HapticLevel.Light,
    val glyphs: GlyphStyle = GlyphStyle.Nintendo,
    val reduceMotion: Boolean = false,
    val secondScreen: SecondScreen = SecondScreen.Auto,
    /** True when the player has swapped the screens from Loft's first guess. */
    val screensSwapped: Boolean = false,
    /** Where apps and games open on dual-screen devices unless overridden per item or platform. */
    val launchScreen: LaunchPreference = LaunchPreference.Ask,
    val checkForUpdates: Boolean = true,
    val lastUpdateCheck: Long = 0,
    val setupDone: Boolean = false,
    val mediaVolume: String = "internal",
    val mediaLimitMb: Int = 4096,
)
