package dev.cordless.loft.core.update

import java.util.Locale

/** "0.1.0 (3)" is version 0.1.0, build 3. */
private fun shortName(versionName: String) = versionName.substringBefore(" (").trim()

/** The version without its build number, unless [other] would then read the same. */
fun versionLabel(versionName: String, other: String?): String {
    val short = shortName(versionName)
    return if (other != null && other != versionName && shortName(other) == short) versionName else short
}

private const val MB = 1_000_000.0

/** Megabytes with one decimal for small files, so progress still moves. [scale] is the whole file. */
fun megabytes(bytes: Long, scale: Long = bytes, locale: Locale = Locale.getDefault()): String {
    val decimals = if (scale < 10 * MB) 1 else 0
    val smallest = if (bytes == 0L) 0.0 else if (decimals == 1) 0.1 else 1.0
    return String.format(locale, "%.${decimals}f", (bytes / MB).coerceAtLeast(if (bytes == scale) smallest else 0.0))
}
