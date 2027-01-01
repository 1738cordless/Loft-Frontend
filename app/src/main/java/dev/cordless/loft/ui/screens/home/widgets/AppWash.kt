package dev.cordless.loft.ui.screens.home.widgets

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntSize
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.PatternSize
import dev.cordless.loft.ui.components.Print
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val SIDE = 3
private const val WINDOW = 6
private const val TINT = 0.28f
private const val MESH = 0.055f

/** Nine overlapping box averages, weighted by coverage so a cut-out never casts a dark halo. */
internal fun appWash(hue: Color, sample: (Float, Float) -> Color): List<Color> {
    val stride = WINDOW / 2
    val extent = WINDOW + (SIDE - 1) * stride
    val pixels = List(extent * extent) { i -> sample((i % extent + 0.5f) / extent, (i / extent + 0.5f) / extent) }
    return List(SIDE * SIDE) { cell ->
        val start = (cell / SIDE * extent + cell % SIDE) * stride
        var red = 0f
        var green = 0f
        var blue = 0f
        var weight = 0f
        for (y in 0 until WINDOW) for (x in 0 until WINDOW) {
            val pixel = pixels[start + y * extent + x]
            red += pixel.red * pixel.alpha
            green += pixel.green * pixel.alpha
            blue += pixel.blue * pixel.alpha
            weight += pixel.alpha
        }
        val colour = if (weight == 0f) hue else lerp(Color(red / weight, green / weight, blue / weight), hue, TINT)
        colour.asWordFace()
    }
}

/** Stretch a tiny, pre-softened copy of the actual icon. No per-frame blur or second icon request. */
@Composable
internal fun Modifier.appWash(icon: ImageBitmap?, hue: Color): Modifier = key(icon, hue) {
    val fallback = remember { hue.asWordFace() }
    val wash by produceState<ImageBitmap?>(null) {
        if (icon != null) value = withContext(Dispatchers.Default) {
            val source = icon.asAndroidBitmap()
            val colours = appWash(hue) { x, y -> Color(source.getPixel((x * source.width).toInt(), (y * source.height).toInt())) }
            val pixels = IntArray(colours.size) { colours[it].toArgb() }
            ImageBitmap(SIDE, SIDE).also { it.asAndroidBitmap().setPixels(pixels, 0, SIDE, 0, 0, SIDE, SIDE) }
        }
    }
    drawWithCache {
        val mesh = with(Print) { printOf(GroundPattern.Grid, Color.Black.copy(alpha = MESH), PatternSize.Fine) }
        val target = IntSize(size.width.roundToInt(), size.height.roundToInt())
        onDrawBehind {
            wash?.let { drawImage(it, dstSize = target) } ?: drawRect(fallback)
            mesh?.let { drawRect(it) }
        }
    }
}