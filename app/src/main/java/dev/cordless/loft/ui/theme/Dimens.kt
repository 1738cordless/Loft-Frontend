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
    val md = 14.dp
    val lg = 22.dp
}

object Shapes {
    val sm = RoundedCornerShape(Radius.sm)
    val md = RoundedCornerShape(Radius.md)
    val lg = RoundedCornerShape(Radius.lg)
}

object Size {
    val hairline = 1.dp
    val statusRow = 32.dp
    val hintRow = 40.dp
    val dock = 44.dp
    val touch = 48.dp
    val gap = 12.dp
    val marginStage = 24.dp
    val marginHands = 16.dp
    val iconXs = 16.dp
    val iconSm = 20.dp
    val iconMd = 24.dp
    val iconLg = 48.dp
    val focusStroke = 2.5.dp
    val focusGap = 3.dp
    val dot = 6.dp
    val pill = 3.dp
    val menuWidth = 320.dp
}
