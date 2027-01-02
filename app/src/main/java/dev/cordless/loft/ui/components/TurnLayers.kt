package dev.cordless.loft.ui.components

/** Keep the solid backdrop and the most visible part of a blend, never a stack of old bitmaps.
 * If the backdrop is itself fading, keep the newest visible page and its strongest neighbour. */
internal fun turnLayers(alpha: List<Float>): List<Int> {
    val last = alpha.indexOfLast { it > 0f }
    if (last < 0) return emptyList()
    val opaque = alpha.indexOfLast { it >= 1f }
    if (opaque == last) return listOf(last)
    val base = if (opaque >= 0) opaque else (0 until last).maxByOrNull { alpha[it] }
    return if (base == null || alpha[base] <= 0f) listOf(last) else listOf(base, last)
}
