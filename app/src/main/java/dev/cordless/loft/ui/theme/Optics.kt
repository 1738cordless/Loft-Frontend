package dev.cordless.loft.ui.theme

import androidx.compose.ui.geometry.Offset
import dev.cordless.loft.core.settings.ThemeRecipe

/** The same tint setting leaves room for artwork on a bar and protects longer copy in a menu. */
internal object Optics {
    // A fading layer clips to its own bounds. The shade must already be clear at each edge.
    fun marqueeRadii(width: Float, height: Float) = Offset(width / 2, height / 2)

    private fun fraction(step: Int) = step.coerceIn(0, ThemeRecipe.STEPS).toFloat() / ThemeRecipe.STEPS

    fun radius(step: Int, sheet: Boolean) = fraction(step) * if (sheet) 32f else 14f
    fun bar(step: Int, dock: Boolean) = if (dock) 0.20f + fraction(step) * 0.68f else 0.42f + fraction(step) * 0.51f
    fun menu(step: Int, filtered: Boolean) = if (filtered) 0.56f + fraction(step) * 0.40f else 0.70f + fraction(step) * 0.29f
    fun tray(step: Int) = 0.22f + fraction(step) * 0.65f

    // Transparent has no diffusion. Keep the picture sharp and the reading surface denser.
    fun clearBar(step: Int, dock: Boolean) = if (dock) fraction(step) * 0.36f else 0.08f + fraction(step) * 0.44f
    fun clearMenu(step: Int) = 0.38f + fraction(step) * 0.40f
    fun clearTray(step: Int) = fraction(step) * 0.44f
}
