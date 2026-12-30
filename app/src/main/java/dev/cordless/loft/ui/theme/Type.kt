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

/** Rounded ends like the wordmark, but calm enough to read all day. */
private val Nunito = variable(R.font.nunito, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)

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

val PuffyType = LoftType(
    display = style(Nunito, FontWeight.ExtraBold, 32, 38, (-0.01).em),
    title = style(Nunito, FontWeight.ExtraBold, 23, 28, (-0.005).em),
    headline = style(Nunito, FontWeight.ExtraBold, 18, 24),
    body = style(Nunito, FontWeight.Bold, 16, 22),
    label = style(Nunito, FontWeight.Bold, 14, 18),
    caption = style(Nunito, FontWeight.ExtraBold, 12, 16, 0.01.em),
)
