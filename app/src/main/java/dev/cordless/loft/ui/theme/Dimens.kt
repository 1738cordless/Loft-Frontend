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
    val sm = 8.dp
    val md = 12.dp
    val lg = 18.dp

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

    /** The pale edge of a tile, the shade under it, and how far it floats. */
    val rim = 2.dp
    val lip = 1.dp
    val lift = 3.dp
    val statusRow = 40.dp
    val hintRow = 44.dp
    val dock = 56.dp
    val tabs = 52.dp
    val touch = 48.dp
    val gap = 10.dp
    val marginStage = 24.dp
    val marginHands = 16.dp
    val iconXs = 16.dp
    val iconSm = 20.dp
    val iconMd = 24.dp
    val iconLg = 48.dp
    val focusStroke = 3.5.dp

    /** The solid line on both sides of the outline, which keeps it clear of any art. */
    val focusGap = 1.5.dp
    val dot = 6.dp
    val pill = 3.dp
    val sheetWidth = 416.dp
    val sheetMargin = 16.dp
    val row = 52.dp
    val option = 44.dp
    val feature = 80.dp
    val blockBar = 40.dp
}
