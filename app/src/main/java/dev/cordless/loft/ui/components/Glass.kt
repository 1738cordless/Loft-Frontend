package dev.cordless.loft.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.SurfaceKind
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Optics
import kotlin.math.ceil

// Display lists, never screenshots. Each window owns its own pair, released by Compose.
private val Ground = compositionLocalOf<GraphicsLayer?> { null }
internal val GlassContent = compositionLocalOf<GraphicsLayer?> { null }

@Composable
internal fun hasFrost() = Ground.current != null

@Composable
internal fun GlassWindow(background: @Composable () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val active = Loft.colors.kind == SurfaceKind.Glass && Loft.recipe.glassBlur > 0 &&
        Build.VERSION.SDK_INT >= 31 && LocalView.current.isHardwareAccelerated
    val ground = if (active) rememberGraphicsLayer() else null
    val page = if (active) rememberGraphicsLayer() else null
    Box(Modifier.fillMaxSize().recordForGlass(ground)) { background() }
    CompositionLocalProvider(Ground provides ground, GlassContent provides page) {
        Box(Modifier.fillMaxSize(), content = content)
    }
}

/** A live sample in the editor uses the current ground, but never replays the surrounding editor. */
@Composable
internal fun GlassSample(content: @Composable () -> Unit, overlay: @Composable BoxScope.() -> Unit) {
    val sample = if (hasFrost()) rememberGraphicsLayer() else null
    Box(Modifier.fillMaxSize().recordForGlass(sample)) { content() }
    CompositionLocalProvider(GlassContent provides sample) { Box(Modifier.fillMaxSize(), content = overlay) }
}

/** Page titles can sample the wallpaper, never the page that contains them. */
@Composable
internal fun GlassPage(content: @Composable (Modifier) -> Unit) {
    val layer = GlassContent.current
    CompositionLocalProvider(GlassContent provides null) { content(Modifier.recordForGlass(layer)) }
}

private fun Modifier.recordForGlass(layer: GraphicsLayer?): Modifier = if (layer == null) this else drawWithContent {
    layer.record { this@drawWithContent.drawContent() }
    drawLayer(layer)
}

/** Sample a padded patch in window coordinates. Only this patch is filtered, never the ink above it. */
@Composable
internal fun Modifier.frost(radius: Dp, sheet: Boolean = false, open: Boolean = false): Modifier {
    val ground = Ground.current ?: return this
    val page = GlassContent.current
    val patch = rememberGraphicsLayer()
    val blur = Optics.radius(Loft.recipe.glassBlur, sheet).dp
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInRoot() }.drawWithCache {
        val sigma = blur.toPx()
        val step = (sigma / 5f).coerceIn(1f, 4f)
        val pad = ceil(sigma * 2f)
        val bounds = IntSize(ceil((size.width + 2 * pad) / step).toInt(), ceil((size.height + 2 * pad) / step).toInt())
        val corner = radius.toPx().coerceAtMost(size.minDimension / 2)
        val outline = Path().apply {
            addRoundRect(RoundRect(Rect(0f, 0f, size.width, size.height + if (open) corner else 0f), CornerRadius(corner)))
        }
        patch.renderEffect = BlurEffect(sigma / step, sigma / step, TileMode.Clamp)
        onDrawBehind {
            val at = origin
            patch.record(size = bounds) {
                scale(1f / step, pivot = Offset.Zero) {
                    translate(pad - at.x, pad - at.y) {
                        drawLayer(ground)
                        if (page != null) drawLayer(page)
                    }
                }
            }
            clipPath(outline) {
                translate(-pad, -pad) { scale(step, pivot = Offset.Zero) { drawLayer(patch) } }
            }
        }
    }
}
