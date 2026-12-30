package dev.cordless.loft.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/**
 * What a game shows until it has art: a plain label, like the one on a real box. The caller gives
 * it the shape the real cover would have.
 */
@Composable
fun TitleCard(title: String, shortName: String, hue: Color, modifier: Modifier = Modifier, radius: Dp = Radius.md) {
    val shape = RoundedCornerShape(radius)
    Box(modifier.clip(shape).background(Loft.colors.surface).border(Size.hairline, Loft.colors.line, shape)) {
        Column(Modifier.fillMaxSize().padding(Space.x3), Arrangement.SpaceBetween) {
            LoftText(title, Loft.type.headline, maxLines = 3)
            Column(verticalArrangement = Arrangement.spacedBy(Space.x2)) {
                Box(
                    Modifier.size(Space.x6, Space.x1)
                        .drawBehind { drawRoundRect(hue, cornerRadius = CornerRadius(size.height / 2)) },
                )
                LoftText(shortName, Loft.type.label, color = Loft.colors.textSecondary)
            }
        }
    }
}
