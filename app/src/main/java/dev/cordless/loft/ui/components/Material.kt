package dev.cordless.loft.ui.components

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.NinePatch
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.SurfaceKind
import dev.cordless.loft.ui.screens.home.shelves.Tile
import dev.cordless.loft.ui.theme.Cut
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Optics
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Loft is made of one material: pieces of porcelain (or graphite, with the lights out) that lie in a
 * tray. How far something stands up from what is under it decides its shadow, and there are only these three.
 */
enum class Lift(val drop: Dp, val blur: Dp, val light: Float, val dark: Float) {
    /** Keys and small marks. */
    Low(1.5.dp, 4.dp, 0.22f, 0.5f),

    /** Tiles and boxes. */
    Tile(4.dp, 9.dp, 0.26f, 0.6f),

    /** Bars, trays and pages. */
    Float(7.dp, 18.dp, 0.24f, 0.62f),
}

/**
 * Real soft shadows. Each shape is blurred once, kept as a stretchable picture and only tinted after that,
 * so a screen full of tiles costs no more than drawing a few small images.
 */
internal object SoftShadow {
    private data class Shape(val radius: Int, val blur: Int, val wide: Int, val high: Int, val hollow: Boolean)

    private val made = LruCache<Shape, NinePatch>(64)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val to = android.graphics.Rect()

    fun DrawScope.softShadow(at: Rect, radius: Float, blur: Float, color: Color, alpha: Float, hollow: Boolean = false) {
        if (at.width < 2f || at.height < 2f || alpha <= 0f || blur < 1f) return
        // Large blurs hold no detail, so they are made at a fraction of the size.
        val scale = if (blur > 16f) 4f else if (blur > 7f) 2f else 1f
        val soft = (blur / scale).roundToInt().coerceAtLeast(1)
        val round = (radius.coerceAtMost(minOf(at.width, at.height) / 2) / scale).roundToInt()
        val reach = (round + soft) * 2 + 2
        fun fixed(side: Float): Int = ceil(side / scale).toInt().let { if (it <= reach) it else 0 }
        val shape = Shape(round, soft, fixed(at.width), fixed(at.height), hollow)
        val patch = made.get(shape) ?: make(shape).also { made.put(shape, it) }
        paint.alpha = (alpha * 255).roundToInt().coerceIn(0, 255)
        paint.colorFilter = PorterDuffColorFilter(color.toArgb(), PorterDuff.Mode.SRC_IN)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val saved = native.save()
            native.translate(at.left, at.top)
            native.scale(scale, scale)
            to.set(-soft, -soft, (at.width / scale + soft).roundToInt(), (at.height / scale + soft).roundToInt())
            patch.draw(native, to, paint)
            native.restoreToCount(saved)
        }
    }

    private fun make(shape: Shape): NinePatch {
        val edge = shape.radius + shape.blur
        val wide = if (shape.wide > 0) shape.wide else edge * 2 + 2
        val high = if (shape.high > 0) shape.high else edge * 2 + 2
        val soft = shape.blur.toFloat()
        val picture = Bitmap.createBitmap(wide + shape.blur * 2, high + shape.blur * 2, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(picture)
        val box = RectF(soft, soft, soft + wide, soft + high)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK }
        ink.maskFilter = BlurMaskFilter(soft, BlurMaskFilter.Blur.NORMAL)
        canvas.drawRoundRect(box, shape.radius.toFloat(), shape.radius.toFloat(), ink)
        if (shape.hollow) {
            ink.maskFilter = null
            ink.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            canvas.drawRoundRect(box, shape.radius.toFloat(), shape.radius.toFloat(), ink)
        }
        return NinePatch(picture, chunk(middle(picture.width, shape.wide), middle(picture.height, shape.high)))
    }

    /** The two pixels that stretch. A side that is made to measure stretches as a whole, which is not at all. */
    private fun middle(side: Int, fixed: Int) = if (fixed > 0) 0 to side else side / 2 - 1 to side / 2 + 1

    /** The layout Android itself writes for a stretchable picture. */
    private fun chunk(across: Pair<Int, Int>, down: Pair<Int, Int>): ByteArray {
        val buffer = ByteBuffer.allocate(84).order(ByteOrder.nativeOrder())
        buffer.put(1).put(2).put(2).put(9)
        repeat(7) { buffer.putInt(0) }
        buffer.putInt(across.first).putInt(across.second).putInt(down.first).putInt(down.second)
        repeat(9) { buffer.putInt(1) }
        return buffer.array()
    }
}

private fun DrawScope.shadowOf(radius: Float, lift: Lift, colors: LoftColors, strength: Float = 1f) = with(SoftShadow) {
    if (colors.kind == SurfaceKind.Flat) return@with
    val drop = lift.drop.toPx()
    val shade = (if (colors.isLight) lift.light else lift.dark) * strength
    // Glass shows what is behind it, so its shadow may only lie around it.
    if (colors.kind.transmitsLight) {
        softShadow(Rect(0f, 0f, size.width, size.height), radius, lift.blur.toPx(), colors.shade, shade * 0.9f, hollow = true)
        return@with
    }
    softShadow(Rect(0f, drop, size.width, size.height + drop), radius, lift.blur.toPx(), colors.shade, shade)
    // The thin dark line where a piece meets the ground is what makes it lie there instead of hover.
    softShadow(Rect(0f, Size.lip.toPx(), size.width, size.height + Size.lip.toPx()), radius, 2.dp.toPx(), colors.shade, shade * 0.9f)
}

/** The shadow alone, for something that paints itself. */
@Composable
fun Modifier.softLift(radius: Dp, lift: Lift = Lift.Tile, strength: Float = 1f): Modifier {
    val colors = Loft.colors
    return drawBehind { shadowOf(cornerOf(radius), lift, colors, strength) }
}

private fun DrawScope.cornerOf(radius: Dp) = radius.toPx().coerceAtMost(size.minDimension / 2)

/** A raised piece: light falls on its upper edge, and the lower edge turns away from it. */
@Composable
fun Modifier.piece(radius: Dp, lift: Lift = Lift.Tile, face: Color? = null): Modifier {
    val colors = Loft.colors
    val tint = Loft.recipe.glassTint
    val glass = when {
        colors.kind == SurfaceKind.Transparent -> if (lift == Lift.Float) Optics.clearMenu(tint) else Optics.clearBar(tint, dock = false)
        lift == Lift.Float -> Optics.menu(tint, hasFrost())
        else -> Optics.bar(tint, dock = false)
    }
    return drawBehind {
        shadowOf(cornerOf(radius), lift, colors)
        drawPiece(cornerOf(radius), colors, face, glass)
    }
}

/** How much of the ground a pane keeps out. What carries a page of words keeps out more. */
private const val GLASS_PAGE = 0.9f

internal fun DrawScope.drawPiece(
    corner: Float, colors: LoftColors, face: Color? = null,
    glass: Float = if (colors.kind == SurfaceKind.Transparent) Optics.clearMenu(4) else GLASS_PAGE,
) {
    if (face != null) {
        val (top, low) = colors.chipOf(face)
        drawRoundRect(Brush.verticalGradient(listOf(top, low)), cornerRadius = CornerRadius(corner))
        if (colors.kind != SurfaceKind.Flat) drawRim(corner, Color.White.copy(alpha = 0.4f), colors.shade.copy(alpha = if (colors.isLight) 0.16f else 0.4f))
        return
    }
    when (colors.kind) {
        SurfaceKind.Solid -> {
            drawRoundRect(Brush.verticalGradient(listOf(colors.pieceTop, colors.pieceLow)), cornerRadius = CornerRadius(corner))
            drawRim(corner, colors.glint, colors.shade.copy(alpha = if (colors.isLight) 0.16f else 0.4f))
        }
        SurfaceKind.Flat -> {
            drawRoundRect(if (colors.isLight) colors.pieceTop else colors.pieceLow, cornerRadius = CornerRadius(corner))
            drawEdge(corner, SolidColor(colors.line), Size.edge.toPx())
        }
        SurfaceKind.Transparent -> {
            drawRoundRect(colors.surface.copy(alpha = glass), cornerRadius = CornerRadius(corner))
            drawEdge(corner, SolidColor(colors.line), Size.edge.toPx())
        }
        SurfaceKind.Glass -> {
            drawRoundRect(Brush.verticalGradient(listOf(colors.pieceTop.copy(alpha = glass), colors.pieceLow.copy(alpha = glass))), cornerRadius = CornerRadius(corner))
            val light = if (colors.isLight) Color.White else colors.glint
            drawEdge(corner, Brush.verticalGradient(listOf(light, light.copy(alpha = 0.25f))), Size.edge.toPx())
        }
    }
}

private fun DrawScope.drawEdge(corner: Float, brush: Brush, width: Float) = drawRoundRect(
    brush, Offset(width / 2, width / 2), DrawSize(size.width - width, size.height - width),
    CornerRadius((corner - width / 2).coerceAtLeast(0f)), style = Stroke(width),
)

/** Light along the upper edge, shade along the lower one. */
private fun DrawScope.drawRim(corner: Float, lit: Color, shaded: Color, width: Float = Size.edge.toPx()) = drawRoundRect(
    Brush.verticalGradient(0f to lit, 0.5f to lit.copy(alpha = 0f), 0.5f to shaded.copy(alpha = 0f), 1f to shaded),
    Offset(width / 2, width / 2), DrawSize(size.width - width, size.height - width), CornerRadius((corner - width / 2).coerceAtLeast(0f)), style = Stroke(width),
)

/**
 * The large shallow tray things lie in. [open] runs it on below the edge of the screen. A [page] lies over
 * others, so it needs denser tint when blur is unavailable. At a [strength] of 0 there is only the ground.
 */
@Composable
fun Modifier.tray(radius: Dp, open: Boolean = false, page: Boolean = false, strength: () -> Float = { 1f }): Modifier {
    val colors = Loft.colors
    val tint = Loft.recipe.glassTint
    val glass = when {
        colors.kind == SurfaceKind.Transparent -> if (page) Optics.clearMenu(tint) else Optics.clearTray(tint)
        !page -> Optics.tray(tint)
        else -> Optics.menu(tint, hasFrost())
    }
    val base = if (colors.kind == SurfaceKind.Glass && page) frost(radius, sheet = true, open = open) else this
    return base.drawBehind {
        val there = strength()
        if (there <= 0f) return@drawBehind
        val corner = radius.toPx()
        val high = size.height + if (open) corner * 2 else 0f
        val whole = DrawSize(size.width, high)
        val isGlass = colors.kind.transmitsLight
        if (colors.kind != SurfaceKind.Flat) with(SoftShadow) {
            softShadow(
                Rect(0f, Lift.Float.drop.toPx() / 2, size.width, high), corner, Lift.Float.blur.toPx(), colors.shade,
                (if (colors.isLight) 0.2f else 0.55f) * there, hollow = isGlass,
            )
        }
        val solid = there * if (isGlass) glass else 1f
        if (colors.kind == SurfaceKind.Transparent) {
            drawRoundRect(colors.surface.copy(alpha = solid), size = whole, cornerRadius = CornerRadius(corner))
            drawRoundRect(colors.line, size = whole, cornerRadius = CornerRadius(corner), alpha = there, style = Stroke(Size.edge.toPx()))
            return@drawBehind
        }
        drawRoundRect(
            Brush.verticalGradient(listOf(colors.trayTop.copy(alpha = solid), colors.trayLow.copy(alpha = solid)), endY = size.height),
            size = whole, cornerRadius = CornerRadius(corner),
        )
        val line = Size.edge.toPx()
        drawRoundRect(
            Brush.verticalGradient(listOf(colors.glint.copy(alpha = there), colors.glint.copy(alpha = 0.12f * there)), endY = size.height),
            Offset(line / 2, line / 2), DrawSize(size.width - line, high - line), CornerRadius(corner - line / 2), style = Stroke(line),
        )
    }
}

/**
 * A well filled with colour: the face of one of Loft's cards, printed with fine stripes. With [words] it is
 * deep enough for white ones. With [cut] it has the cut corner as well.
 */
internal fun Modifier.glazed(hue: Color, colors: LoftColors, words: Boolean = false, cut: Boolean = false): Modifier = drawBehind {
    val (top, low) = colors.plateOf(hue, words)
    drawRect(Brush.linearGradient(listOf(top, low), Offset.Zero, Offset(size.width * 0.7f, size.height)))
    if (size.minDimension < PRINTED.toPx()) return@drawBehind
    with(Print) { printOf(GroundPattern.Stripes, Color.White.copy(alpha = 0.07f)) }?.let { drawRect(it) }
    if (!cut) return@drawBehind
    val face = if (colors.icons == IconKind.Mono && !colors.isGrey) lerp(colors.solidNear, colors.solidFar, 0.5f) else Color.White.copy(alpha = 0.9f)
    cornerCut(face, size.minDimension * 0.26f, Size.rim.toPx(), Space.x1.toPx())
}

/** The accent from edge to edge, printed like the plates. */
internal fun Modifier.accented(colors: LoftColors): Modifier = drawBehind {
    drawRect(Brush.linearGradient(colors.plateSolid.toList(), Offset.Zero, Offset(size.width, size.height)))
    if (size.minDimension >= PRINTED.toPx()) with(Print) { printOf(GroundPattern.Stripes, Color.White.copy(alpha = 0.08f)) }?.let { drawRect(it) }
}

/** Anything smaller than this is plain, or the stripes would only be noise. */
private val PRINTED = 64.dp

/** The inner edge of a well, over whatever fills it: a shade under the upper lip and light on the lower one. */
fun Modifier.wellEdge(radius: Dp): Modifier = drawWithContent {
    drawContent()
    val corner = cornerOf(radius)
    drawRim(corner, Color(0xFF14161C).copy(alpha = 0.24f), Color.White.copy(alpha = 0.34f), Size.rim.toPx())
}

/** A whole piece glazed in one colour, for words in its own ink: what is chosen, switched on, or the one thing to do. */
internal fun DrawScope.drawSolid(corner: Float, colors: LoftColors, hue: Color, alpha: Float = 1f) {
    val (near, far) = colors.solidOf(hue)
    drawRoundRect(Brush.linearGradient(listOf(near, far), Offset.Zero, Offset(size.width, size.height)), cornerRadius = CornerRadius(corner), alpha = alpha)
    if (colors.kind == SurfaceKind.Flat) return
    val line = Size.edge.toPx()
    drawRoundRect(
        Brush.verticalGradient(0f to Color.White.copy(alpha = 0.55f), 0.5f to Color.White.copy(alpha = 0f)),
        Offset(line / 2, line / 2), DrawSize(size.width - line, size.height - line), CornerRadius((corner - line / 2).coerceAtLeast(0f)), style = Stroke(line), alpha = alpha,
    )
}

/** A shallow channel cut into the tray, for tabs and tracks to lie in. */
@Composable
fun Modifier.channel(radius: Dp): Modifier {
    val colors = Loft.colors
    return drawBehind {
        val corner = cornerOf(radius)
        val floor = (if (colors.isLight) lerp(colors.trayLow, colors.shade, 0.1f) else lerp(colors.trayLow, Color.Black, 0.22f))
            .copy(alpha = if (colors.kind.transmitsLight) 0.6f else 1f)
        drawRoundRect(floor, cornerRadius = CornerRadius(corner))
        drawRim(corner, colors.shade.copy(alpha = if (colors.isLight) 0.24f else 0.7f), colors.glint.copy(alpha = if (colors.isLight) 1f else 0.4f))
    }
}

/** How wide the frame of a tile is. It grows a little with the tile. */
fun tileFrame(side: Dp): Dp = (side * 0.04f).coerceIn(3.dp, 8.dp) * Cut.frame

/** What is left for the corner of a well inside a piece. */
fun innerRadius(radius: Dp, frame: Dp): Dp = (radius - frame).coerceAtLeast(minOf(4.dp, radius))
