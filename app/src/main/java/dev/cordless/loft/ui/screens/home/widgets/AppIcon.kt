package dev.cordless.loft.ui.screens.home.widgets

import android.graphics.Bitmap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.InstalledApps
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.SystemHues
import dev.cordless.loft.ui.theme.asAccent

/** How much of its block an old cut-out icon takes. The rest is the block's own colour. */
private const val CUT_OUT_SHARE = 0.74f
private const val PALE_ABOVE = 0.82f
private const val DARK_BELOW = 0.16f
private const val SAMPLES = 12

/** What an icon needs to fill a square block. */
internal enum class IconGround {
    /** It covers the whole square by itself. */
    None,

    /** It has a shape of its own, so it stands on paper in its own colour. */
    Paper,

    /** The same, but it is nearly white and needs something strong behind it. */
    Strong,

    /** The same, but it is nearly black and needs something pale when the lights are out. */
    Pale,
}

/** [border] and [inside] are ARGB samples from the rim of the icon and from all over it. */
internal fun groundFor(border: IntArray, inside: IntArray): IconGround {
    if (border.none { it ushr 24 < 128 }) return IconGround.None
    val solid = inside.filter { it ushr 24 >= 128 }
    if (solid.isEmpty()) return IconGround.Paper
    val light = solid.sumOf { pixel ->
        ((pixel shr 16 and 0xFF) * 0.299 + (pixel shr 8 and 0xFF) * 0.587 + (pixel and 0xFF) * 0.114) / 255
    } / solid.size
    return when {
        light > PALE_ABOVE -> IconGround.Strong
        light < DARK_BELOW -> IconGround.Pale
        else -> IconGround.Paper
    }
}

private fun groundFor(icon: Bitmap): IconGround {
    val last = icon.width - 1
    val steps = List(5) { last * it / 4 }
    val border = steps.flatMap { listOf(icon.getPixel(it, 0), icon.getPixel(it, last), icon.getPixel(0, it), icon.getPixel(last, it)) }
    if (border.none { it ushr 24 < 128 }) return IconGround.None
    val inside = IntArray(SAMPLES * SAMPLES) { icon.getPixel(last * (it % SAMPLES) / (SAMPLES - 1), last * (it / SAMPLES) / (SAMPLES - 1)) }
    return groundFor(border.toIntArray(), inside)
}

private fun LoftColors.ground(kind: IconGround, hue: Color): Color = when (kind) {
    IconGround.None -> Color.Transparent
    IconGround.Paper -> paper(hue)
    IconGround.Strong -> hue.asWordFace()
    IconGround.Pale -> if (isLight) paper(hue) else textSecondary
}

/** The colour an app lends to everything around it. Icons without a colour get a calm slate. */
fun InstalledApps.hueOf(ref: AppRef): Color = tintOf(ref)?.asAccent() ?: SystemHues.last()

/**
 * An app's icon as a full square block with Loft's corners. Icons that are not square themselves stand
 * on a block in their own colour. A quiet block holds the place while the icon is read. [shown] is for a
 * faint copy that may be larger than the icon is decoded, so one icon in memory does for both.
 */
@Composable
fun AppIcon(apps: InstalledApps, ref: AppRef, size: Dp, radius: Dp = blockRadius(size), shown: Dp = size) {
    val icon = rememberAppIcon(apps, ref, size)
    AppIconBlock(icon, apps.hueOf(ref), shown, radius)
}

@Composable
internal fun rememberAppIcon(apps: InstalledApps, ref: AppRef, size: Dp): ImageBitmap? {
    val px = with(LocalDensity.current) { size.roundToPx().coerceAtLeast(1) }
    return key(ref.packageName, ref.activity, px) {
        val known = apps.cachedIcon(ref, px)
        val icon by produceState(known, apps.changes) { value = apps.icon(ref, px) ?: value }
        icon
    }
}

@Composable
internal fun AppIconBlock(icon: ImageBitmap?, hue: Color, shown: Dp, radius: Dp) {
    val alpha by animateFloatAsState(if (icon == null) 0f else 1f, Motion.fast(), label = "icon")
    icon?.let { Block(it, hue, shown, radius) { alpha } } ?: Skeleton(radius, Modifier.size(shown))
}

@Composable
private fun Block(picture: ImageBitmap, hue: Color, size: Dp, radius: Dp, alpha: () -> Float) {
    val kind = remember(picture) { groundFor(picture.asAndroidBitmap()) }
    val ground = Loft.colors.ground(kind, hue)
    Box(
        Modifier.size(size).graphicsLayer { this.alpha = alpha() }.clip(RoundedCornerShape(radius)).drawBehind { drawRect(ground) },
        Alignment.Center,
    ) {
        Image(picture, null, if (kind == IconGround.None) Modifier.fillMaxSize() else Modifier.size(size * CUT_OUT_SHARE))
    }
}
