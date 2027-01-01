package dev.cordless.loft.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.theme.Cut
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.glaze

@Composable
fun LoftText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Loft.colors.textPrimary,
    maxLines: Int = 1,
    align: TextAlign = TextAlign.Start,
) {
    BasicText(
        text = text,
        modifier = modifier,
        style = style.copy(color = color, textAlign = align),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A name as the top screen sets it: in capitals when the theme says so. */
@Composable
@ReadOnlyComposable
internal fun String.asName(): String = if (Loft.recipe.capitals) uppercase() else this

@Composable
fun LoftIcon(
    @DrawableRes icon: Int,
    modifier: Modifier = Modifier,
    size: Dp = Size.iconSm,
    tint: Color = Loft.colors.textPrimary,
    description: String? = null,
) {
    Image(
        painter = painterResource(icon),
        contentDescription = description,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}

/** A piece in any colour, for something that brings its own shadow. */
fun Modifier.puffy(face: Color, colors: LoftColors, radius: Dp): Modifier = drawBehind {
    val corner = radius.toPx().coerceAtMost(size.minDimension / 2)
    val plain = face == colors.bgRaised || face == colors.surface || face == colors.surfaceFocused
    if (plain) return@drawBehind drawPiece(corner, colors)
    val (top, low) = face.glaze(!colors.isLight)
    drawRoundRect(Brush.verticalGradient(listOf(top, low)), cornerRadius = CornerRadius(corner))
}

/** A small plate with an icon cut out of it: how Loft shows what something is. */
@Composable
fun IconPlate(@DrawableRes icon: Int, hue: Color, size: Dp, modifier: Modifier = Modifier) {
    val radius = (size * 0.28f * Cut.corners).coerceAtMost(size / 2)
    Box(modifier.size(size).piece(radius, if (size < Size.iconLg) Lift.Low else Lift.Tile, hue), Alignment.Center) {
        LoftIcon(icon, size = size * 0.56f, tint = Loft.colors.chipOf(hue).third)
    }
}

/** The shadow of a tile. */
@Composable
fun Modifier.lifted(radius: Dp): Modifier = softLift(radius)

/** A floating plain surface: menus, the dock, the clock and hints all rest on one. */
@Composable
fun Modifier.puffyPanel(radius: Dp): Modifier = piece(radius, Lift.Float)

/** Lets scrolled content melt away under the dock instead of being cut. Costs nothing while [isScrolled] is false. */
fun Modifier.softTop(isScrolled: () -> Boolean): Modifier = this
    .graphicsLayer { compositingStrategy = if (isScrolled()) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
    .drawWithContent {
        drawContent()
        if (isScrolled()) {
            val depth = Size.gap.toPx() * 2
            drawRect(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black), endY = depth),
                size = androidx.compose.ui.geometry.Size(size.width, depth), blendMode = BlendMode.DstIn,
            )
        }
    }

/**
 * What floats over the ends of a page with one screen: the hints along its lower edge. A list runs on behind it to the
 * edge of the screen and only comes to rest clear of it, so nothing is ever cut off above a bar.
 */
val LocalPageEnds = compositionLocalOf { PaddingValues() }

/** The lower of [LocalPageEnds]. */
val pageFoot: Dp @Composable get() = LocalPageEnds.current.calculateBottomPadding()

/** What runs on under the hints grows faint there, so the words in front of it can be read. */
@Composable
internal fun Modifier.softFoot(): Modifier {
    val foot = pageFoot
    if (foot == 0.dp) return this
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val deep = foot.toPx() * 1.2f
        val from = size.height - deep
        drawRect(
            Brush.verticalGradient(0f to Color.Black, 0.5f to Color.Black.copy(alpha = FAINT), 1f to Color.Black.copy(alpha = FAINT), startY = from, endY = size.height),
            androidx.compose.ui.geometry.Offset(0f, from), androidx.compose.ui.geometry.Size(size.width, deep), blendMode = BlendMode.DstIn,
        )
    }
}

private const val FAINT = 0.22f

/** Reports any finger on the screen, so focus outlines step aside while touch is in use. */
val LocalOnTouch = staticCompositionLocalOf<() -> Unit> { {} }

/** A tap for touch players. The controller never goes through here. */
@Composable
fun Modifier.onTap(onLongPress: (() -> Unit)? = null, onTap: () -> Unit): Modifier {
    val touch = LocalOnTouch.current
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLongPress)
    val hasLong = onLongPress != null
    return this
        .semantics {
            role = Role.Button
            onClick { tap(); true }
        }
        .pointerInput(hasLong) {
            detectTapGestures(
                onPress = { touch() },
                onLongPress = if (hasLong) { { long?.invoke() } } else null,
                onTap = { tap() },
            )
        }
}

@Composable
fun ProvideTouch(onTouch: () -> Unit, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalOnTouch provides onTouch, content = content)
