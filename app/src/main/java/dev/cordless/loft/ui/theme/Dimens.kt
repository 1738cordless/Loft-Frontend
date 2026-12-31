package dev.cordless.loft.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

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

object Radius {
    val sm = 10.dp
    val md = 16.dp
    val lg = 26.dp

    /** Rounds any shape until its ends are half circles. */
    val full = 100.dp
}

object Shapes {
    val sm = RoundedCornerShape(Radius.sm)
    val md = RoundedCornerShape(Radius.md)
    val lg = RoundedCornerShape(Radius.lg)
}

object Size {
    val hairline = 1.dp

    /** The line around tiles, panels and bars. */
    val edge = 1.5.dp

    /** The porcelain around a picture. */
    val frame = 4.5.dp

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
    val dockRoom = 68.dp
    val tabs = 52.dp
    val touch = 48.dp
    val gap = 12.dp
    val marginStage = 36.dp
    val marginHands = 16.dp
    val iconXs = 16.dp
    val iconSm = 20.dp
    val iconMd = 24.dp
    val iconLg = 48.dp
    val focusStroke = 5.dp

    /** How far the ring reaches in over the edge of the piece it holds, so the two are one thing. */
    val focusBite = 1.dp

    /** How far the ring stands out around a piece. */
    val focusReach = 4.dp
    val dot = 6.dp
    val pill = 3.dp
    val sheetWidth = 416.dp
    val sheetMargin = 16.dp
    val row = 52.dp
    val option = 44.dp
    val feature = 80.dp
    val blockBar = 40.dp
}
