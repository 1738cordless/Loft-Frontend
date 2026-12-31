package dev.cordless.loft.ui.screens.systems

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter

/**
 * The large marks printed on tiles without art. A shelf shows hundreds of tiles with the same few marks,
 * so each is drawn once for every size and then only stamped. Only used while drawing, on the main thread.
 */
internal object MarkPrints {
    private const val KEPT = 16

    private val made = object : LinkedHashMap<Pair<Int, Int>, ImageBitmap>(KEPT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Int, Int>, ImageBitmap>?) = size > KEPT
    }

    /** [mark] as a mask of [side] pixels. [icon] tells the marks apart. */
    fun DrawScope.printOf(icon: Int, mark: Painter, side: Int): ImageBitmap = made.getOrPut(icon to side) {
        ImageBitmap(side, side, ImageBitmapConfig.Alpha8).also { sheet ->
            val whole = Size(side.toFloat(), side.toFloat())
            CanvasDrawScope().draw(this, layoutDirection, Canvas(sheet), whole) { with(mark) { draw(whole) } }
        }
    }
}
