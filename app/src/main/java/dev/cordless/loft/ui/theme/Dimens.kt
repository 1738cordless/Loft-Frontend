package dev.cordless.loft.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.components.get

/** The only spacing steps Loft uses. */
object Space {
    val x1 = 4.dp
    val x2 = 8.dp
    val x3 = 12.dp
    val x4 = 16.dp
    val x6 = 24.dp
    val x8 = 32.dp
    val x12 = 48.dp
}

/** The three measures a theme may change. They are state, so whatever is drawn from them follows at once. */
object Cut {
    var corners by mutableFloatStateOf(1f)
        private set
    var frame by mutableFloatStateOf(1f)
        private set
    var cursor by mutableStateOf(5.dp)
        private set

    fun of(recipe: ThemeRecipe) {
        corners = recipe.corners.scale
        frame = recipe.frame.scale
        cursor = cursorOf(recipe)
    }

    /** From a fine line to a bold one. */
    fun cursorOf(recipe: ThemeRecipe): Dp = 3.dp + 1.dp * recipe.cursorWidth.coerceIn(0, ThemeRecipe.WIDEST)
}

object Radius {
    val sm get() = 10.dp * Cut.corners
    val md get() = 16.dp * Cut.corners
    val lg get() = 26.dp * Cut.corners

    /** The bars of Loft: round ends, unless a theme has square corners. */
    val bar get() = if (Cut.corners < 0.5f) md else full

    /** Rounds any shape until its ends are half circles. */
    val full = 100.dp
}

object Shapes {
    val sm get() = RoundedCornerShape(Radius.sm)
    val md get() = RoundedCornerShape(Radius.md)
    val lg get() = RoundedCornerShape(Radius.lg)
}

object Size {
    val hairline = 1.dp

    /** The line around tiles, panels and bars. */
    val edge = 1.5.dp

    /** The porcelain around a picture. */
    val frame get() = 4.5.dp * Cut.frame

    /** The pale edge of a tile, the shade under it, and how far it floats. */
    val rim = 2.dp
    val lip = 1.dp
    val lift = 3.dp
    /** Every floating bar is this high and keeps this far from the edge of the screen. */
    val bar = 42.dp
    val barMargin = 12.dp

    /** What the bars take from the top and the bottom of a screen, with their margins. */
    val statusRow = 60.dp
    val hintRow = 62.dp
    val dock = 52.dp

    /** The name over the hands, with its margins. */
    val titleRoom = 60.dp
    val tabs = 52.dp
    val touch = 48.dp
    val gap = 12.dp
    val marginStage = 36.dp
    val marginHands = 16.dp
    val iconXs = 16.dp
    val iconSm = 20.dp
    val iconMd = 24.dp
    val iconLg = 48.dp
    val focusStroke get() = Cut.cursor

    /** How far the ring reaches in over the edge of the piece it holds, so the two are one thing. */
    val focusBite = 1.dp

    /** How far the ring stands out around a piece. */
    val focusReach get() = focusStroke - focusBite
    val dot = 6.dp
    val pill = 3.dp
    val sheetWidth = 416.dp
    val sheetMargin = 16.dp
    val row = 52.dp
    val option = 44.dp
    val feature = 80.dp
    val blockBar = 40.dp
}
