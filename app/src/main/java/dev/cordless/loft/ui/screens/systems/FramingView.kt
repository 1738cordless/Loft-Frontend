package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as Room
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import coil3.compose.AsyncImage
import dev.cordless.loft.data.scrape.Framing
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import java.io.File

/** The whole picture, with the part that shows in a frame and the rest in the shade. A finger can move it too. */
@Composable
internal fun FramingView(file: File, picture: Float, window: Float, now: Framing, onChange: (Framing) -> Unit, modifier: Modifier = Modifier) {
    val latest by rememberUpdatedState(now)
    val change by rememberUpdatedState(onChange)
    val shade = Loft.colors.scrim
    Box(modifier.fillMaxSize().padding(Space.x3), Alignment.Center) {
        AsyncImage(
            file, contentDescription = null,
            Modifier.aspectRatio(picture, matchHeightConstraintsFirst = picture < 1f).clip(Shapes.sm)
                .pointerInput(picture, window) {
                    detectDragGestures { touch, by ->
                        touch.consume()
                        val (wide, high) = latest.share(picture, window)
                        change(latest.pushed(-by.x / (size.width * wide), -by.y / (size.height * high), picture, window))
                    }
                }
                .drawWithContent {
                    val (wide, high) = now.share(picture, window)
                    val part = Room(size.width * wide, size.height * high)
                    val at = Offset((size.width - part.width) * (now.x + 1f) / 2f, (size.height - part.height) * (now.y + 1f) / 2f)
                    drawContent()
                    drawRect(shade, alpha = 0.62f)
                    clipRect(at.x, at.y, at.x + part.width, at.y + part.height) { this@drawWithContent.drawContent() }
                    val line = Size.focusStroke.toPx()
                    drawRect(Color.White, at + Offset(line / 2, line / 2), Room(part.width - line, part.height - line), style = Stroke(line))
                },
        )
    }
}
