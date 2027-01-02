package dev.cordless.loft.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.BarKind
import dev.cordless.loft.core.settings.ShelfKind
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.screens.themes.outlinePair
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.theme.Cut
import dev.cordless.loft.ui.theme.InTheme
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/**
 * Both screens of a handheld wearing a theme, drawn small: the stage with its slanted light and a console,
 * and the hands with a platform in front. Every part comes from [recipe], not from the theme in use.
 * With [isWide] they stand next to each other, which shows them larger on a stage of their own.
 */
@Composable
fun ThemePicture(recipe: ThemeRecipe, modifier: Modifier = Modifier, isWide: Boolean = false) = InTheme(recipe) {
    BoxWithConstraints(modifier, Alignment.Center) {
        // The upper screen is wide and the lower one nearly square, like the devices Loft is made for.
        val wide = if (isWide) minOf((maxWidth - APART) / (1 + HANDS_WIDE), maxHeight / HANDS) else minOf(maxWidth, (maxHeight - HINGE) / (STAGE + HANDS))
        val corner = wide * 0.045f * recipe.corners.scale.coerceAtLeast(0.6f)
        val stage = @Composable {
            Box(Modifier.size(wide, wide * STAGE).bezel(corner)) {
                Ground(isTop = true)
                SmallStage(wide)
            }
        }
        val hands = @Composable {
            Box(Modifier.size(wide * HANDS_WIDE, wide * HANDS).bezel(corner)) {
                Ground(isTop = false)
                SmallHands(recipe, wide)
            }
        }
        if (isWide) Row(horizontalArrangement = Arrangement.spacedBy(APART), verticalAlignment = Alignment.CenterVertically) { stage(); hands() }
        else Column(verticalArrangement = Arrangement.spacedBy(HINGE), horizontalAlignment = Alignment.CenterHorizontally) { stage(); hands() }
    }
}

/** The dark glass around a screen, the same in every theme: it belongs to the handheld. */
private fun Modifier.bezel(corner: Dp) = clip(RoundedCornerShape(corner + BEZEL)).background(GLASS)
    .border(Size.hairline, Color.White.copy(alpha = 0.22f), RoundedCornerShape(corner + BEZEL)).padding(BEZEL).clip(RoundedCornerShape(corner))

private val GLASS = Color(0xFF23252E)
private val BEZEL = 3.dp
private val HINGE = Space.x1
private val APART = Space.x6
private const val STAGE = 0.5f
private const val HANDS_WIDE = 0.86f
private const val HANDS = 0.6f

@Composable
private fun SmallStage(wide: Dp) = Box(Modifier.fillMaxSize()) {
    val colors = Loft.colors
    val hasPicture = Loft.recipe.topPicture != null
    val scene = Loft.recipe.scene
    val console = consoleOf("switch2")
    Canvas(Modifier.fillMaxSize()) {
        if (!hasPicture) sceneCut(scene, size, 0.74f, 0.5f, band = true, size.height * 0.02f)?.let { cut ->
            val fill = Brush.linearGradient(colors.sceneOf(colors.accent).toList(), Offset(size.width * 0.5f, size.height), Offset(size.width, 0f))
            clipRect {
                drawPath(cut.face, fill)
                for ((line, width) in cut.lines) drawPath(line, fill, style = Stroke(width))
            }
        }
        val left = size.width * 0.07f
        val line = size.height * 0.1f
        drawRoundRect(colors.textPrimary, Offset(left, size.height * 0.42f), DrawSize(size.width * 0.32f, line), CornerRadius(line / 2))
        drawRoundRect(colors.textSecondary, Offset(left, size.height * 0.6f), DrawSize(size.width * 0.2f, line * 0.6f), CornerRadius(line / 2), alpha = 0.7f)
    }
    if (console != null) StageConsole(console, colors.accent, Modifier.align(Alignment.CenterEnd).padding(end = wide * 0.05f).size(wide * 0.42f))
}

@Composable
private fun SmallHands(recipe: ThemeRecipe, wide: Dp) = Box(Modifier.fillMaxSize()) {
    val colors = Loft.colors
    val big = wide * 0.29f
    val middle = wide * HANDS * 0.47f - BEZEL
    Canvas(Modifier.fillMaxSize()) {
        val bar = DrawSize(size.width * 0.28f, size.height * 0.115f)
        val round = CornerRadius(if (recipe.corners.scale < 0.5f) bar.height * 0.24f else bar.height / 2)
        // The bar sits at the bottom, where it comes up on Home, and the name of the platform above the cards.
        val at = Offset((size.width - bar.width) / 2, size.height * 0.83f)
        if (recipe.bars == BarKind.Panel) drawRoundRect(colors.pieceTop, at, bar, round)
        drawRoundRect(Brush.linearGradient(listOf(colors.solidNear, colors.solidFar)), at, DrawSize(bar.width * 0.4f, bar.height), round)
        for (i in 0..2) {
            val middle = at + Offset(bar.width * (0.2f + 0.31f * i), bar.height / 2)
            val mark = bar.height * 0.42f
            drawRoundRect(if (i == 0) colors.onSolid else colors.textPrimary, middle - Offset(mark / 2, mark / 2), DrawSize(mark, mark), CornerRadius(mark * 0.3f))
        }
        val pill = DrawSize(size.width * 0.12f, size.height * 0.035f)
        drawRoundRect(colors.textPrimary, Offset(size.width / 2 - pill.width, size.height * 0.085f), DrawSize(pill.width * 2, pill.height), CornerRadius(pill.height))
    }
    Row(
        Modifier.align(Alignment.TopCenter).offset(y = middle - big / 2).requiredSize(wide * 1.1f, big),
        Arrangement.spacedBy(wide * 0.06f, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        for ((side, id) in listOf(-1 to "ps2", 0 to "switch2", 1 to "n64")) {
            Box(
                Modifier.graphicsLayer {
                    if (recipe.shelf == ShelfKind.Turn) rotationY = side * -48f
                    if (recipe.shelf == ShelfKind.Arc) {
                        rotationZ = side * 7f
                        translationY = if (side == 0) 0f else big.toPx() * 0.07f
                    }
                },
            ) { SmallCard(id, recipe, if (side == 0) big else big * if (recipe.shelf == ShelfKind.Turn) 0.72f else 0.58f, isHeld = side == 0) }
        }
    }
}

/** A platform with the corners and the outline of [recipe] instead of the ones in use. */
@Composable
internal fun SmallCard(id: String, recipe: ThemeRecipe, side: Dp, isHeld: Boolean) {
    val console = consoleOf(id) ?: return
    val colors = Loft.colors
    val hue = colors.accent
    val corner = side * 0.065f * recipe.corners.scale
    val line = Cut.cursorOf(recipe) * (side / CARD).coerceIn(0.3f, 1f)
    val dynamic = recipe.usesDynamicOutline(LocalDynamicOutline.current)
    val pair = if (isHeld) remember(recipe, colors, dynamic) { recipe.outlinePair(colors, dynamic, hue) } else null
    Box(
        Modifier.size(side).drawBehind {
            if (pair == null) return@drawBehind
            val stroke = line.toPx()
            cursorShape(
                recipe.cursor, Rect(Offset.Zero, size).inflate(stroke / 2), corner.toPx() + stroke / 2, stroke,
                Brush.sweepGradient(listOf(pair.first, pair.second, pair.first), center), lerp(pair.first, pair.second, 0.5f),
                light = if (colors.isLight) 0.5f else 0.75f, isDynamic = dynamic,
            )
        }.clip(RoundedCornerShape(corner)),
    ) { PlatformCard(console, hue, Modifier.fillMaxSize()) }
}

/** The size at which a card wears the outline as it is on the hands. */
private val CARD = 180.dp
