package dev.cordless.loft.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.cordless.loft.R

@OptIn(ExperimentalTextApi::class)
private fun variable(font: Int, vararg weights: FontWeight) = FontFamily(
    weights.map { Font(font, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight))) },
)

private val Manrope = variable(R.font.manrope, FontWeight.SemiBold, FontWeight.Bold)
private val Inter = variable(R.font.inter, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold)

/** The six text styles. `caption` belongs to the top screen only. */
@Immutable
data class LoftType(
    val display: TextStyle,
    val title: TextStyle,
    val headline: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
)

private fun style(
    family: FontFamily,
    weight: FontWeight,
    size: Int,
    line: Int,
    tracking: TextUnit = 0.em,
) = TextStyle(
    fontFamily = family,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking,
    // Tabular figures, so clocks and counters never nudge their neighbours.
    fontFeatureSettings = "tnum",
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)

val NightType = LoftType(
    display = style(Manrope, FontWeight.Bold, 34, 40, (-0.01).em),
    title = style(Manrope, FontWeight.SemiBold, 24, 30, (-0.005).em),
    headline = style(Inter, FontWeight.SemiBold, 20, 26),
    body = style(Inter, FontWeight.Normal, 16, 22),
    label = style(Inter, FontWeight.Medium, 14, 18),
    caption = style(Inter, FontWeight.Medium, 12, 16, 0.01.em),
)
