package dev.cordless.loft.ui.theme

import dev.cordless.loft.core.settings.ThemeRecipe

/** The same tint setting leaves room for artwork on a bar and protects longer copy in a menu. */
internal object Optics {
    private fun fraction(step: Int) = step.coerceIn(0, ThemeRecipe.STEPS).toFloat() / ThemeRecipe.STEPS

    fun radius(step: Int, sheet: Boolean) = fraction(step) * if (sheet) 32f else 14f
    fun bar(step: Int, dock: Boolean) = if (dock) 0.34f + fraction(step) * 0.54f else 0.56f + fraction(step) * 0.38f
    fun menu(step: Int, filtered: Boolean) = if (filtered) 0.63f + fraction(step) * 0.33f else 0.88f + fraction(step) * 0.10f
    fun tray(step: Int) = 0.36f + fraction(step) * 0.45f
}
