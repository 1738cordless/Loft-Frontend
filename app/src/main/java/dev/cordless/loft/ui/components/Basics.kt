package dev.cordless.loft.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Size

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

/**
 * Loft's one material: a solid block with a clean edge, a little paler at the top where light falls and
 * a thin lower side, so it looks like something you could press. Its shadow comes from [lifted].
 */
fun Modifier.puffy(face: Color, colors: LoftColors, radius: Dp, rim: Dp = Size.rim): Modifier = drawBehind {
    val corner = radius.toPx().coerceAtMost(size.minDimension / 2)
    val edge = rim.toPx()
    val rimColor = lerp(if (colors.isLight) colors.rim else colors.edge, face, if (colors.isLight) 0f else 0.4f)
    drawRoundRect(lerp(rimColor, colors.shade, 0.35f), Offset(0f, Size.lip.toPx() * 2), size, CornerRadius(corner))
    drawRoundRect(rimColor, cornerRadius = CornerRadius(corner))
    drawRoundRect(
        Brush.verticalGradient(listOf(lerp(face, Color.White, if (colors.isLight) 0.1f else 0.06f), face)),
        Offset(edge, edge), androidx.compose.ui.geometry.Size(size.width - edge * 2, size.height - edge * 2),
        CornerRadius((corner - edge).coerceAtLeast(0f)),
    )
}

/** A coloured plate with a white icon: how Loft shows what something is. */
@Composable
fun IconPlate(@DrawableRes icon: Int, hue: Color, size: Dp, modifier: Modifier = Modifier) {
    val radius = size * 0.24f
    Box(
        modifier.size(size).lifted(radius, Size.lift / 2).puffy(hue, Loft.colors, radius, Size.lip * 2),
        Alignment.Center,
    ) { LoftIcon(icon, size = size * 0.56f, tint = Color.White) }
}

/** A soft tinted shadow, drawn by the system. */
@Composable
fun Modifier.lifted(radius: Dp, height: Dp = Size.lift): Modifier {
    val shade = Loft.colors.shade
    return shadow(height, RoundedCornerShape(radius), clip = false, ambientColor = shade, spotColor = shade)
}

/** A floating plain surface: menus, the dock, the clock and hints all rest on one. */
@Composable
fun Modifier.puffyPanel(radius: Dp): Modifier {
    val colors = Loft.colors
    return lifted(radius).drawBehind {
        val corner = CornerRadius(radius.toPx().coerceAtMost(size.minDimension / 2))
        val line = Size.edge.toPx()
        drawRoundRect(colors.bgRaised, cornerRadius = corner)
        drawRoundRect(
            colors.edge, Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(size.width - line, size.height - line),
            CornerRadius((corner.x - line / 2).coerceAtLeast(0f)), Stroke(line),
        )
    }
}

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

/** The same at the lower edge, for lists that run on behind the dock of a single screen. */
fun Modifier.softBottom(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val depth = Size.gap.toPx()
        drawRect(
            Brush.verticalGradient(listOf(Color.Black, Color.Transparent), size.height - depth, size.height),
            Offset(0f, size.height - depth), androidx.compose.ui.geometry.Size(size.width, depth), blendMode = BlendMode.DstIn,
        )
    }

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
