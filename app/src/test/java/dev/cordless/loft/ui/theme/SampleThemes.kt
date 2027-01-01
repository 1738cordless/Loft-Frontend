package dev.cordless.loft.ui.theme

import dev.cordless.loft.core.settings.GroundFill
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.LivingKind
import dev.cordless.loft.core.settings.MoreThemes
import dev.cordless.loft.core.settings.ThemeRecipe

/** Loft's own themes and a wide spread of what players can make: every kind of accent and tint, light and dark. */
val SampleThemes: List<LoftThemeSpec> = listOf(ShiroTheme, KuroTheme) + MoreThemes.map(::themeOf) + buildList {
    for (dark in listOf(false, true)) for (tint in listOf(0, 5, 10)) for (hue in 0 until 360 step 45) {
        for ((turn, vivid) in listOf(0 to 10, 50 to 10, 180 to 5, 90 to 0)) {
            add(
                themeOf(
                    ThemeRecipe(
                        "sample dark=$dark tint=$tint hue=$hue turn=$turn vivid=$vivid", dark = dark, near = hue, far = (hue + turn) % 360,
                        vivid = vivid, tint = tint, tintHue = (hue + tint * 13) % 360, icons = IconKind.entries[(hue / 45 + turn) % 3], fill = GroundFill.entries[(hue / 45 + tint / 5) % 3],
                        living = LivingKind.entries[(hue / 45 + turn / 10 + tint / 5) % 3 * 4],
                    ),
                ),
            )
        }
    }
}
