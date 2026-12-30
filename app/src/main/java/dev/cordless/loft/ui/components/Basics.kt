package dev.cordless.loft.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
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

/** A glass fill with a light catching its top edge. Translucent, never blurred at runtime. */
fun Modifier.glass(fill: Color, edgeTop: Color, edgeBottom: Color, radius: Dp): Modifier = drawBehind {
    val corner = CornerRadius(radius.toPx())
    drawRoundRect(fill, cornerRadius = corner)
    val width = Size.hairline.toPx()
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(edgeTop, edgeBottom)),
        topLeft = androidx.compose.ui.geometry.Offset(width / 2, width / 2),
        size = androidx.compose.ui.geometry.Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius((radius.toPx() - width / 2).coerceAtLeast(0f)),
        style = Stroke(width),
    )
}

@Composable
fun Modifier.glassPanel(radius: Dp): Modifier = glass(
    fill = Loft.colors.bgRaised.copy(alpha = Loft.material.panelAlpha),
    edgeTop = Loft.colors.textPrimary.copy(alpha = Loft.material.edgeTopAlpha),
    edgeBottom = Loft.colors.textPrimary.copy(alpha = Loft.material.edgeBottomAlpha),
    radius = radius,
)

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
