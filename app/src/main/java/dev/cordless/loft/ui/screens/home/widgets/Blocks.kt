package dev.cordless.loft.ui.screens.home.widgets

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

private const val PAPER_LIGHT = 0.12f
private const val PAPER_DARK = 0.2f
private const val EDGE_LIGHT = 0.55f
private const val EDGE_DARK = 0.6f
private const val PATTERN = 0.1f

/** Every large mark leans the same way as the boxes behind the whole app. */
const val LEAN = -14f

/** What a block without art is made of: pale paper with a breath of [hue], or a deep shade of it in the dark. */
fun LoftColors.paper(hue: Color): Color = lerp(bgRaised, hue, if (isLight) PAPER_LIGHT else PAPER_DARK)

/** The line around that paper, in the same colour but clear. */
fun LoftColors.paperEdge(hue: Color): Color = lerp(paper(hue), hue, if (isLight) EDGE_LIGHT else EDGE_DARK)

/** A colour deepened until white words can be read on it. Only for what is chosen. */
fun Color.asWordFace(): Color {
    var face = copy(alpha = 1f)
    while (face.luminance() > WORDS_READ_BELOW) face = lerp(face, Color.Black, 0.04f)
    return face
}

private const val WORDS_READ_BELOW = 0.18f

/** Paper that fills a tile up to its edge. The tile itself rounds the corners. */
@Composable
fun Modifier.paper(hue: Color, radius: Dp): Modifier {
    val colors = Loft.colors
    val face = colors.paper(hue)
    val edge = colors.paperEdge(hue)
    return drawBehind {
        drawRect(face)
        drawEdge(edge, radius, Size.rim)
    }
}

/** A thin line over art, so a white picture still ends somewhere on a white screen. */
@Composable
fun Modifier.artEdge(radius: Dp): Modifier {
    val line = Loft.colors.textPrimary.copy(alpha = if (Loft.colors.isLight) 0.12f else 0.16f)
    return drawWithContent {
        drawContent()
        drawEdge(line, radius, Size.hairline)
    }
}

private fun DrawScope.drawEdge(color: Color, radius: Dp, width: Dp) {
    val line = width.toPx()
    drawRoundRect(
        color, Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
        CornerRadius((radius.toPx() - line / 2).coerceAtLeast(0f)), Stroke(line),
    )
}

/** The same mark again, far too large, leaning out of the lower corner: the pattern of a block without art. */
@Composable
fun BoxScope.CroppedMark(@DrawableRes icon: Int, hue: Color, size: Dp) {
    LoftIcon(
        icon,
        Modifier.align(Alignment.BottomEnd).offset(size * 0.26f, size * 0.24f).requiredSize(size)
            .graphicsLayer { rotationZ = LEAN; alpha = PATTERN },
        size, Loft.colors.ringFor(hue),
    )
}

/** A whole block of tinted paper with its pattern. [content] stands on top of it. */
@Composable
fun PaperBlock(@DrawableRes icon: Int, hue: Color, markSize: Dp, radius: Dp = Radius.lg, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().paper(hue, radius)) {
        CroppedMark(icon, hue, markSize)
        content()
    }
}

/** What something without art looks like on its own: a square of paper with one large mark. */
@Composable
fun MarkTile(@DrawableRes icon: Int, hue: Color, size: Dp, modifier: Modifier = Modifier) {
    val radius = blockRadius(size)
    Box(modifier.size(size).clip(RoundedCornerShape(radius)).paper(hue, radius), Alignment.Center) {
        LoftIcon(icon, size = size * 0.56f, tint = Loft.colors.ringFor(hue))
    }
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

/** A small solid block in a corner: play, moved, already added. Its pale ring keeps it apart from any art. */
@Composable
fun BoxScope.CornerMark(@DrawableRes icon: Int, at: Alignment, color: Color = Loft.colors.accent, size: Dp = Size.iconMd, description: String? = null) {
    Box(
        Modifier.align(at).padding(Space.x2).size(size).drawBehind {
            val ring = Size.rim.toPx()
            val corner = Radius.sm.toPx() * 0.8f
            drawRoundRect(
                Color.White, Offset(-ring, -ring), androidx.compose.ui.geometry.Size(this.size.width + ring * 2, this.size.height + ring * 2),
                CornerRadius(corner + ring),
            )
            drawRoundRect(color, cornerRadius = CornerRadius(corner))
        },
        Alignment.Center,
    ) { LoftIcon(icon, size = size * 0.6f, tint = Color.White, description = description) }
}
