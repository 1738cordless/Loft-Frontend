package dev.cordless.loft.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import dev.cordless.loft.core.settings.SceneKind

/** The coloured face of a scene and the lines that run along it, each with its width. */
internal class SceneCut(val face: Path, val lines: List<Pair<Path, Float>>)

/**
 * How [kind] cuts a screen of [size]. The subject stands at [x] and [y], in shares of it. Without a [band] only the
 * lower right corner is coloured, for a page that uses its whole width. Null leaves the ground as it is.
 */
internal fun sceneCut(kind: SceneKind, size: Size, x: Float, y: Float, band: Boolean, thick: Float): SceneCut? = when (kind) {
    SceneKind.Band -> if (band) leaning(size, x, thick) else corner(size, thick)
    SceneKind.Disc -> disc(size, x, y, band, thick)
    SceneKind.Wave -> wave(size, x, band, thick)
    SceneKind.Plain -> null
}

private fun leaning(size: Size, x: Float, thick: Float): SceneCut {
    val lean = size.height * BAND_LEAN
    val at = size.width * (x - BAND_BEFORE)
    fun edge(away: Float) = Path().apply {
        // Runs on past both ends, so its own square ends are never seen.
        val slope = -2 * lean / size.height
        moveTo(at + lean - away - slope * thick, -thick)
        lineTo(at - lean - away + slope * thick, size.height + thick)
    }
    val face = Path().apply {
        moveTo(at + lean, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, size.height)
        lineTo(at - lean, size.height)
        close()
    }
    return SceneCut(face, listOf(edge(thick * 3.2f) to thick, edge(thick * 5.6f) to thick * THIN))
}

private fun corner(size: Size, thick: Float): SceneCut {
    val reach = size.height * CORNER
    val face = Path().apply {
        moveTo(size.width, size.height - reach)
        lineTo(size.width, size.height)
        lineTo(size.width - reach, size.height)
        close()
    }
    val along = reach + thick * 4
    val line = Path().apply {
        moveTo(size.width - along - thick, size.height + thick)
        lineTo(size.width + thick, size.height - along - thick)
    }
    return SceneCut(face, listOf(line to thick))
}

private fun disc(size: Size, x: Float, y: Float, band: Boolean, thick: Float): SceneCut {
    val middle = if (band) Offset(size.width * x, size.height * y) else Offset(size.width * 0.98f, size.height * 1.02f)
    val radius = size.height * if (band) 0.47f else 0.36f
    fun ring(reach: Float) = Path().apply { addOval(Rect(middle, radius + reach)) }
    return SceneCut(ring(0f), listOf(ring(thick * 3.2f) to thick, ring(thick * 6.4f) to thick * THIN))
}

private fun wave(size: Size, x: Float, band: Boolean, thick: Float): SceneCut {
    val from = size.width * if (band) x - 0.36f else 0.62f
    val low = size.height * if (band) 0.34f else 0.68f
    val wide = size.width - from

    /** One hill that rises to the right and rolls over near the edge of the screen. */
    fun crest(path: Path, up: Float) = path.apply {
        moveTo(from - up * 1.6f, size.height + thick)
        cubicTo(from + wide * 0.24f - up, size.height * 0.98f - up, from + wide * 0.2f - up, low - up * 0.8f, from + wide * 0.56f, low - up)
        cubicTo(from + wide * 0.78f, low - up, size.width - wide * 0.12f, low + (size.height - low) * 0.22f - up, size.width + thick, low * 0.7f - up)
    }
    val face = crest(Path(), 0f).apply {
        lineTo(size.width + thick, size.height + thick)
        close()
    }
    return SceneCut(face, listOf(crest(Path(), thick * 3.2f) to thick, crest(Path(), thick * 5.8f) to thick * THIN))
}

/** How far before its subject the band begins, as a share of the width, and how much it leans, as a share of the height. */
private const val BAND_BEFORE = 0.2f
private const val BAND_LEAN = 0.17f

/** The cut corner, as a share of the height. */
private const val CORNER = 0.42f
private const val THIN = 0.375f
