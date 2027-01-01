package dev.cordless.loft.ui.screens.home.widgets

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.components.CoverDesign
import dev.cordless.loft.ui.components.Lift
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.RaisedMark
import dev.cordless.loft.ui.components.Well
import dev.cordless.loft.ui.components.covered
import dev.cordless.loft.ui.components.drawSolid
import dev.cordless.loft.ui.components.glazed
import dev.cordless.loft.ui.components.piece
import dev.cordless.loft.ui.components.softLift
import dev.cordless.loft.ui.components.tileFrame
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.OnFace
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

private const val PAPER_LIGHT = 0.12f
private const val PAPER_DARK = 0.2f
private const val PATTERN = 0.13f

/** Every large mark leans the same way as the boxes behind the whole app. */
const val LEAN = -14f

/** What a block without art is made of: pale paper with a breath of [hue], or a deep shade of it in the dark. */
fun LoftColors.paper(hue: Color): Color = lerp(bgRaised, hue, if (isLight) PAPER_LIGHT else PAPER_DARK)

/** A colour deepened until white words can be read on it. Only for what is chosen. */
fun Color.asWordFace(): Color {
    var face = copy(alpha = 1f)
    while (face.luminance() > WORDS_READ_BELOW) face = lerp(face, Color.Black, 0.04f)
    return face
}

private const val WORDS_READ_BELOW = 0.18f

/** A block of colour that fills the well of a tile. Whatever stands on it is white. */
@Composable
fun GlazeBlock(hue: Color, modifier: Modifier = Modifier, words: Boolean = true, cut: Boolean = false, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.fillMaxSize().glazed(hue, Loft.colors, words, cut)) { OnFace { content() } }

/** The front of the box of a game without art. Whatever stands on it is white. */
@Composable
fun CoverBlock(title: String, hue: Color, content: @Composable BoxScope.() -> Unit) =
    Box(Modifier.fillMaxSize().covered(CoverDesign.of(title), hue, Loft.colors)) { OnFace { content() } }

/** The same mark again, far too large, leaning out of the lower corner: the pattern of a block without art. */
@Composable
fun BoxScope.CroppedMark(@DrawableRes icon: Int, size: Dp) {
    LoftIcon(
        icon,
        Modifier.align(Alignment.BottomEnd).offset(size * 0.26f, size * 0.24f).requiredSize(size)
            .graphicsLayer { rotationZ = LEAN; alpha = PATTERN },
        size, Loft.colors.faceInk,
    )
}

/** A whole block of glaze with its mark printed large on it. [content] stands on top of it, in white. */
@Composable
fun PaperBlock(@DrawableRes icon: Int, hue: Color, markSize: Dp, content: @Composable BoxScope.() -> Unit) = GlazeBlock(hue) {
    CroppedMark(icon, markSize)
    content()
}

/** What something without art looks like on its own: a glazed tile with one raised mark. */
@Composable
fun MarkTile(@DrawableRes icon: Int, hue: Color, size: Dp, modifier: Modifier = Modifier) {
    val radius = blockRadius(size)
    Box(modifier.size(size).piece(radius)) {
        Well(radius, tileFrame(size), hue) { RaisedMark(icon, size * 0.5f, Modifier.align(Alignment.Center)) }
    }
}

/** Something with a picture of its own, as a tile: the same frame of porcelain that everything on a shelf has. */
@Composable
fun FramedArt(size: Dp, modifier: Modifier = Modifier, lift: Lift = Lift.Float, art: @Composable (inside: Dp) -> Unit) {
    val radius = blockRadius(size)
    val frame = tileFrame(size)
    Box(modifier.size(size).piece(radius, lift)) { Well(radius, frame) { art(size - frame * 2) } }
}

/** Corners grow with the block, in Loft's three steps. */
fun blockRadius(size: Dp): Dp = when {
    size < Size.touch -> Radius.sm
    size < Size.feature * 1.5f -> Radius.md
    else -> Radius.lg
}

/** Darkens the lower part of a picture just enough for white words. */
fun Modifier.wordShade(): Modifier = drawWithContent {
    drawContent()
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)), size.height * 0.3f, size.height))
}

/** A small glazed bead in a corner: play, moved, already added. */
@Composable
fun BoxScope.CornerMark(@DrawableRes icon: Int, at: Alignment, color: Color = Loft.colors.accent, size: Dp = Size.iconMd, description: String? = null) {
    val colors = Loft.colors
    Box(
        Modifier.align(at).padding(Space.x1 + Size.rim).size(size).softLift(Radius.full, Lift.Low).drawBehind { drawSolid(this.size.minDimension / 2, colors, color) },
        Alignment.Center,
    ) { LoftIcon(icon, size = size * 0.6f, tint = colors.solidInk(color), description = description) }
}
