package dev.cordless.loft.core.settings

import dev.cordless.loft.core.launch.LaunchPreference
import kotlinx.serialization.Serializable

@Serializable
enum class HapticLevel { Off, Light, Full }

@Serializable
enum class GlyphStyle { Nintendo, Xbox }

/** Shiro is light and Kuro is dark. */
@Serializable
enum class ThemeChoice { Shiro, Kuro }

@Serializable
enum class SecondScreen { Auto, Always, Off }

@Serializable
data class LoftSettings(
    val theme: ThemeChoice = ThemeChoice.Shiro,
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
