package dev.cordless.loft.ui.screens.themes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size as DrawSize
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.settings.BarKind
import dev.cordless.loft.core.settings.CardKind
import dev.cordless.loft.core.settings.CornerKind
import dev.cordless.loft.core.settings.CursorKind
import dev.cordless.loft.core.settings.DockKind
import dev.cordless.loft.core.settings.FrameKind
import dev.cordless.loft.core.settings.GroundFill
import dev.cordless.loft.core.settings.GroundPattern
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.LivingKind
import dev.cordless.loft.core.settings.LivingPlace
import dev.cordless.loft.core.settings.MarqueePlace
import dev.cordless.loft.core.settings.MarqueeSize
import dev.cordless.loft.core.settings.PatternSize
import dev.cordless.loft.core.settings.PictureFit
import dev.cordless.loft.core.settings.SceneKind
import dev.cordless.loft.core.settings.ShelfKind
import dev.cordless.loft.core.settings.SurfaceKind
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.components.Ground
import dev.cordless.loft.ui.components.LocalDrift
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.OwnGround
import dev.cordless.loft.ui.components.Print
import dev.cordless.loft.ui.components.cursorShape
import dev.cordless.loft.ui.components.innerRadius
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.sceneCut
import dev.cordless.loft.ui.theme.InTheme
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftColors
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues
import dev.cordless.loft.ui.theme.oklch
import dev.cordless.loft.ui.theme.paletteOf

/** What a row is changed with. Everything is drawn as what it does, so nothing has to be read twice. */
@Composable
internal fun ControlView(control: Control, recipe: ThemeRecipe, onSet: (ThemeRecipe?) -> Unit) = when (control) {
    is Control.Wheel -> Wheel(control.value, recipe.dark)
    is Control.Steps -> Steps(control.value, control.most)
    is Control.Pick -> Pick(control, recipe, onSet)
    is Control.Switch -> SwitchView(control.isOn)
    is Control.Picture -> Box(
        Modifier.height(OPTION).aspectRatio(if (control.isTop) 1.6f else 1.15f).clip(RoundedCornerShape(Radius.sm)),
        Alignment.Center,
    ) {
        val line = Loft.colors.gridOutline
        if (control.name != null) OwnGround(control.name, recipe.pictureFit, recipe.blur) else {
            Canvas(Modifier.matchParentSize()) {
                val wide = Size.rim.toPx()
                drawRoundRect(line, Offset(wide / 2, wide / 2), DrawSize(size.width - wide, size.height - wide), CornerRadius(Radius.sm.toPx() - wide / 2), Stroke(wide))
            }
            LoftIcon(R.drawable.ic_plus, size = Size.iconSm, tint = Loft.colors.textSecondary)
        }
    }
    is Control.Name -> LoftIcon(R.drawable.ic_rename, size = Size.iconMd, tint = Loft.colors.textSecondary)
    is Control.Code -> LoftIcon(R.drawable.ic_external, size = Size.iconMd, tint = Loft.colors.textSecondary)
    is Control.Do -> LoftIcon(
        when (control.deed) {
            Deed.Reset -> R.drawable.ic_reset
            Deed.Picture -> R.drawable.ic_image
            Deed.Save -> R.drawable.ic_check
            Deed.SaveAsNew -> R.drawable.ic_plus
        },
        size = Size.iconMd, tint = Loft.colors.textSecondary,
    )
    Control.FromPicture -> LoftIcon(R.drawable.ic_palette, size = Size.iconMd, tint = Loft.colors.textSecondary)
}

/** Many options on a line of their own, large enough to see what they are. The chosen one stays in sight. */
@Composable
internal fun Strip(control: Control.Pick, recipe: ThemeRecipe, onSet: (ThemeRecipe?) -> Unit, modifier: Modifier = Modifier) {
    val list = rememberLazyListState((control.selected - 2).coerceAtLeast(0))
    val reduced = Loft.reduceMotion
    LaunchedEffect(control.selected) {
        val room = list.layoutInfo.viewportEndOffset
        val at = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == control.selected }
        if (at != null && at.offset >= 0 && at.offset + at.size <= room) return@LaunchedEffect
        val to = (control.selected - 2).coerceAtLeast(0)
        if (reduced) list.scrollToItem(to) else list.animateScrollToItem(to)
    }
    LazyRow(modifier.softEnds(), list, horizontalArrangement = Arrangement.spacedBy(Space.x2)) {
        itemsIndexed(control.options) { i, option ->
            val name = stringResource(control.names[i])
            if (option is LivingKind) LivingOption(option, recipe, i == control.selected, name) { onSet(control.set(i)) } else Option(
                option, recipe, i == control.selected,
                Modifier.semantics { contentDescription = name; selected = i == control.selected }.onTap { onSet(control.set(i)) }.size(SWATCH),
            )
        }
    }
}

private val SWATCH = 58.dp

/** A living background in a window of its own, moving while it is the chosen one. */
@Composable
private fun LivingOption(kind: LivingKind, recipe: ThemeRecipe, chosen: Boolean, name: String, onTap: () -> Unit) {
    val colors = Loft.colors
    val shown by animateFloatAsState(if (chosen) 1f else 0f, Motion.fast(), label = "chosen")
    val corner = Radius.sm
    Box(
        Modifier.semantics { contentDescription = name; selected = chosen }.onTap(onTap = onTap).size(WINDOW, SWATCH).drawBehind {
            val line = Size.rim.toPx()
            if (shown > 0f) drawRoundRect(colors.focusRing, Offset(line / 2, line / 2), DrawSize(size.width - line, size.height - line), CornerRadius(corner.toPx()), Stroke(line), shown)
        }.padding(Size.rim * 1.8f).clip(RoundedCornerShape(innerRadius(corner, Size.rim * 1.8f))),
        Alignment.Center,
    ) {
        CompositionLocalProvider(LocalDrift provides (LocalDrift.current && chosen)) {
            // At full strength, because a window this small has to say what it is.
            val sample = recipe.copy(living = kind, livingPlace = LivingPlace.Both, presence = ThemeRecipe.STEPS, pattern = GroundPattern.None, topPicture = null, bottomPicture = null)
            InTheme(sample) { Ground(isTop = true) }
        }
        if (kind == LivingKind.None) LoftIcon(R.drawable.ic_close, size = Size.iconSm, tint = colors.textSecondary)
    }
}

private val WINDOW = 92.dp

/** What runs on past the ends of a row fades away there. */
private fun Modifier.softEnds() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val soft = Space.x4.toPx() / size.width
    drawRect(
        Brush.horizontalGradient(0f to Color.Black, 1f - soft * 2 to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn,
    )
}

private val OPTION = 38.dp
private val WIDE = 196.dp

/** The whole colour wheel rolled out, with a knob in the chosen colour. */
@Composable
private fun Wheel(value: Int, dark: Boolean) {
    val ring = Loft.colors.pieceTop
    val rim = Loft.colors.textPrimary
    val wheel = remember(dark) { (0 until 360 step 6).map { oklch(if (dark) 0.68f else 0.6f, 0.17f, it + 3f) } }
    val shape = remember { Path() }
    Canvas(Modifier.width(WIDE).height(KNOB)) {
        val high = size.height * 0.42f
        val room = size.width - size.height
        // One narrow field for every step the knob can take, cut to round ends.
        shape.rewind()
        shape.addRoundRect(RoundRect(Rect(0f, (size.height - high) / 2, size.width, (size.height + high) / 2), CornerRadius(high / 2)))
        clipPath(shape) {
            val step = room / wheel.size
            wheel.forEachIndexed { i, color ->
                val from = if (i == 0) 0f else size.height / 2 + step * i
                val to = if (i == wheel.lastIndex) size.width else size.height / 2 + step * (i + 1) + 1f
                drawRect(color, Offset(from, (size.height - high) / 2), DrawSize(to - from, high))
            }
        }
        val at = Offset(size.height / 2 + room * value / 360f, size.height / 2)
        drawCircle(rim, size.height / 2, at)
        drawCircle(ring, size.height / 2 - Size.rim.toPx(), at)
        drawCircle(oklch(if (dark) 0.68f else 0.6f, 0.17f, value.toFloat()), size.height / 2 - Size.rim.toPx() * 2.4f, at)
    }
}

private val KNOB = 26.dp

@Composable
private fun Steps(value: Int, most: Int) {
    val colors = Loft.colors
    val shown by animateFloatAsState(value.toFloat(), Motion.fast(), label = "steps")
    Canvas(Modifier.width(WIDE).height(Space.x6)) {
        val gap = Space.x1.toPx()
        val wide = (size.width - gap * (most - 1)) / most
        val fill = Brush.horizontalGradient(listOf(colors.solidNear, colors.solidFar), 0f, size.width)
        val round = CornerRadius(minOf(wide, size.height) * 0.28f)
        repeat(most) { i ->
            val at = Offset(i * (wide + gap), 0f)
            drawRoundRect(colors.line, at, DrawSize(wide, size.height), round)
            drawRoundRect(fill, at, DrawSize(wide, size.height), round, alpha = (shown - i).coerceIn(0f, 1f))
        }
    }
}

@Composable
private fun SwitchView(isOn: Boolean) {
    val colors = Loft.colors
    val on by animateFloatAsState(if (isOn) 1f else 0f, Motion.fast(), label = "switch")
    Canvas(Modifier.width(Size.iconLg).height(Space.x6 + Space.x1)) {
        val round = CornerRadius(size.height / 2)
        drawRoundRect(colors.textMuted, cornerRadius = round, alpha = 0.5f)
        drawRoundRect(Brush.horizontalGradient(listOf(colors.solidNear, colors.solidFar)), cornerRadius = round, alpha = on)
        val knob = size.height / 2 - Space.x1.toPx() * 0.8f
        drawCircle(lerp(Color.White, colors.onSolid, on), knob, Offset(size.height / 2 + (size.width - size.height) * on, size.height / 2))
    }
}

@Composable
private fun Pick(control: Control.Pick, recipe: ThemeRecipe, onSet: (ThemeRecipe?) -> Unit) {
    val isPairs = control.options.first() is AccentPair
    Row(horizontalArrangement = Arrangement.spacedBy(if (isPairs) Space.x1 else Size.dot)) {
        control.options.forEachIndexed { i, option ->
            val name = stringResource(control.names[i])
            val chosen = i == control.selected
            Option(
                option, recipe, chosen,
                Modifier.semantics { contentDescription = name; selected = chosen }.onTap { onSet(control.set(i)) }.size(if (isPairs) 27.dp else OPTION),
            )
        }
    }
}

/** One option, drawn. The chosen one has a ring in the accent around it. */
@Composable
private fun Option(option: Any, recipe: ThemeRecipe, chosen: Boolean, modifier: Modifier) {
    val colors = Loft.colors
    val shown by animateFloatAsState(if (chosen) 1f else 0f, Motion.fast(), label = "chosen")
    Canvas(modifier) {
        val line = Size.rim.toPx()
        val gap = line * 1.8f
        val round = if (option is AccentPair) size.minDimension / 2 else size.minDimension * 0.28f
        if (shown > 0f) {
            drawRoundRect(colors.focusRing, Offset(line / 2, line / 2), DrawSize(size.width - line, size.height - line), CornerRadius(round - line / 2), Stroke(line), shown)
        }
        val box = Rect(gap, gap, size.width - gap, size.height - gap)
        drawOption(option, recipe, colors, box, (round - gap).coerceAtLeast(0f))
    }
}

private fun DrawScope.drawOption(option: Any, recipe: ThemeRecipe, colors: LoftColors, box: Rect, round: Float) {
    val corner = CornerRadius(round)
    val ink = colors.textPrimary
    val solid = Brush.linearGradient(listOf(colors.solidNear, colors.solidFar), box.topLeft, box.bottomRight)
    fun plate(color: Color) = drawRoundRect(color, box.topLeft, box.size, corner)
    fun square(share: Float) = Rect(box.center - Offset(box.width * share / 2, box.height * share / 2), DrawSize(box.width * share, box.height * share))
    when (option) {
        is AccentPair -> {
            val strength = 0.17f * option.vivid / ThemeRecipe.STEPS
            val light = if (recipe.dark) 0.62f else 0.56f
            val ends = if (option.vivid == 0) listOf(oklch(0.95f, 0f, 0f), oklch(0.45f, 0f, 0f)) else listOf(oklch(light, strength, option.near.toFloat()), oklch(light, strength, option.far.toFloat()))
            drawRoundRect(
                Brush.linearGradient(ends, box.topLeft, box.bottomRight),
                box.topLeft, box.size, corner,
            )
        }
        is Boolean -> {
            plate(if (option) Color(0xFF1B1D26) else Color.White)
            drawRoundRect(colors.textMuted, box.topLeft, box.size, corner, Stroke(Size.hairline.toPx()), 0.6f)
            // A sun is a full disc, and the moon the same disc with a bite taken out of it.
            val disc = box.width * 0.24f
            drawCircle(if (option) Color.White else Color(0xFF1B1D26), disc, box.center)
            if (option) drawCircle(Color(0xFF1B1D26), disc, box.center + Offset(disc * 0.62f, -disc * 0.42f))
        }
        is IconKind -> when (option) {
            IconKind.Mono -> {
                plate(colors.textPrimary)
                drawRoundRect(colors.pieceTop, square(0.44f).topLeft, square(0.44f).size, CornerRadius(round * 0.4f))
            }
            IconKind.Accent -> {
                drawRoundRect(solid, box.topLeft, box.size, corner)
                drawRoundRect(colors.onSolid, square(0.44f).topLeft, square(0.44f).size, CornerRadius(round * 0.4f))
            }
            IconKind.Colour -> repeat(4) { i ->
                val half = box.width * 0.46f
                val at = box.topLeft + Offset((i % 2) * (box.width - half), (i / 2) * (box.height - half))
                drawRoundRect(SystemHues[(i * 2 + 1) % SystemHues.size], at, DrawSize(half, half), CornerRadius(half * 0.3f))
            }
        }
        is GroundPattern -> {
            plate(colors.skyNear)
            val print = with(Print) { printOf(option, lerp(colors.skyNear, ink, 0.55f)) }
            if (print != null) drawRoundRect(print, box.topLeft, box.size, corner)
            drawRoundRect(colors.textMuted, box.topLeft, box.size, corner, Stroke(Size.hairline.toPx()), 0.6f)
        }
        is PatternSize -> {
            plate(colors.skyNear)
            val print = with(Print) { printOf(recipe.pattern, lerp(colors.skyNear, ink, 0.55f), option) }
            if (print != null) drawRoundRect(print, box.topLeft, box.size, corner)
            drawRoundRect(colors.textMuted, box.topLeft, box.size, corner, Stroke(Size.hairline.toPx()), 0.6f)
        }
        is GroundFill -> {
            val sky = paletteOf(recipe.copy(fill = option))
            drawRoundRect(Brush.linearGradient(listOf(sky.skyFar, sky.skyNear), box.topLeft, box.bottomRight), box.topLeft, box.size, corner)
            drawRoundRect(colors.textMuted, box.topLeft, box.size, corner, Stroke(Size.hairline.toPx()), 0.6f)
        }
        is SceneKind -> {
            plate(colors.skyNear)
            val inside = Path().apply { addRoundRect(RoundRect(box, corner)) }
            clipPath(inside) {
                translate(box.left, box.top) {
                    val cut = sceneCut(option, box.size, 0.66f, 0.52f, band = true, Size.rim.toPx())
                    if (cut == null) drawCircle(Brush.radialGradient(listOf(colors.solidFar, colors.solidFar.copy(alpha = 0f)), Offset(box.width * 0.66f, box.height * 0.5f), box.width * 0.5f), box.width * 0.5f, Offset(box.width * 0.66f, box.height * 0.5f), alpha = 0.7f)
                    cut?.let {
                        drawPath(it.face, solid)
                        for ((line, width) in it.lines) drawPath(line, solid, style = Stroke(width))
                    }
                }
            }
            drawRoundRect(colors.textMuted, box.topLeft, box.size, corner, Stroke(Size.hairline.toPx()), 0.6f)
        }
        is LivingPlace -> {
            // Two small screens, and the ones it lives on are filled.
            val wide = box.width * 0.84f
            val high = box.height * 0.4f
            val left = box.center.x - wide / 2
            val round = CornerRadius(high * 0.24f)
            for (isTop in listOf(true, false)) {
                val at = Offset(left, if (isTop) box.top + box.height * 0.04f else box.bottom - box.height * 0.04f - high)
                val isOn = option == LivingPlace.Both || (option == LivingPlace.Top) == isTop
                if (isOn) drawRoundRect(solid, at, DrawSize(wide, high), round) else drawRoundRect(ink, at, DrawSize(wide, high), round, alpha = 0.22f)
            }
        }
        is PictureFit -> {
            // A wide picture on a square screen.
            val screen = square(0.86f)
            drawRoundRect(ink, screen.topLeft, screen.size, CornerRadius(round * 0.7f), alpha = 0.22f)
            val high = if (option == PictureFit.Fill) screen.height else screen.height * 0.5f
            drawRoundRect(solid, Offset(screen.left, screen.center.y - high / 2), DrawSize(screen.width, high), CornerRadius(if (option == PictureFit.Fill) round * 0.7f else 0f))
        }
        is ShelfKind -> {
            val big = box.width * 0.42f
            val small = box.width * 0.24f
            for (side in listOf(-1, 1)) {
                val drop = if (option == ShelfKind.Arc) box.height * 0.13f else 0f
                val at = Offset(box.center.x + side * (big / 2 + small * 0.66f), box.center.y + drop)
                if (option == ShelfKind.Turn) {
                    // An open door: its far edge is shorter than the one by the middle.
                    val far = Path().apply {
                        moveTo(at.x - side * small * 0.42f, at.y - small * 0.62f)
                        lineTo(at.x + side * small * 0.5f, at.y - small * 0.85f)
                        lineTo(at.x + side * small * 0.5f, at.y + small * 0.85f)
                        lineTo(at.x - side * small * 0.42f, at.y + small * 0.62f)
                        close()
                    }
                    drawPath(far, ink, alpha = 0.45f)
                } else {
                    rotate(if (option == ShelfKind.Arc) side * 16f else 0f, at) {
                        drawRoundRect(ink, at - Offset(small / 2, small / 2), DrawSize(small, small), CornerRadius(small * 0.26f), alpha = 0.45f)
                    }
                }
            }
            drawRoundRect(solid, box.center - Offset(big / 2, big / 2), DrawSize(big, big), CornerRadius(big * 0.26f))
        }
        is MarqueePlace, is MarqueeSize -> {
            // A picture with hills, and the marquee as a bar on it.
            drawRoundRect(solid, box.topLeft, box.size, corner)
            val scale = (option as? MarqueeSize)?.scale ?: 0.8f
            val bar = DrawSize(box.width * 0.6f * scale, box.height * 0.2f * scale)
            val edge = box.width * 0.14f
            val at = when (option) {
                MarqueePlace.Left -> Offset(box.left + edge, box.bottom - edge - bar.height)
                MarqueePlace.Right -> Offset(box.right - edge - bar.width, box.bottom - edge - bar.height)
                else -> box.center - Offset(bar.width / 2, bar.height / 2)
            }
            drawRoundRect(Color.White, at, bar, CornerRadius(bar.height * 0.36f))
        }
        is DockKind -> {
            val shape = square(0.8f)
            val round = CornerRadius(shape.width * 0.3f)
            if (option == DockKind.Models) {
                val deep = shape.height * 0.2f
                drawRoundRect(lerp(colors.solidFar, Color.Black, 0.35f), shape.topLeft + Offset(0f, deep), DrawSize(shape.width, shape.height - deep), round)
                drawRoundRect(solid, shape.topLeft, DrawSize(shape.width, shape.height - deep), round)
                drawRoundRect(Color.White, shape.topLeft + Offset(shape.width * 0.2f, shape.height * 0.12f), DrawSize(shape.width * 0.6f, shape.height * 0.09f), round, alpha = 0.6f)
            } else {
                drawRoundRect(ink, shape.topLeft, shape.size, round)
            }
        }
        is BarKind -> {
            val bar = DrawSize(box.width * 0.96f, box.height * 0.44f)
            val at = box.center - Offset(bar.width / 2, bar.height / 2)
            if (option == BarKind.Panel) {
                drawRoundRect(colors.pieceTop, at, bar, CornerRadius(bar.height / 2))
                drawRoundRect(ink, at, bar, CornerRadius(bar.height / 2), Stroke(Size.hairline.toPx() * 1.5f))
            }
            for (i in 0..2) drawCircle(ink, bar.height * 0.15f, Offset(at.x + bar.width * (0.25f + 0.25f * i), box.center.y))
        }
        is SurfaceKind -> {
            val line = Size.hairline.toPx() * 1.5f
            when (option) {
                SurfaceKind.Solid -> {
                    drawRoundRect(ink, box.topLeft + Offset(0f, box.height * 0.08f), box.size, corner, alpha = 0.3f)
                    drawRoundRect(Brush.verticalGradient(listOf(lerp(ink, Color.White, 0.36f), ink), box.top, box.bottom), box.topLeft, box.size, corner)
                }
                SurfaceKind.Flat -> plate(ink)
                SurfaceKind.Transparent -> {
                    drawRoundRect(ink, box.topLeft, box.size, corner, alpha = 0.14f)
                    drawRoundRect(ink, box.topLeft, box.size, corner, style = Stroke(line))
                }
                SurfaceKind.Glass -> {
                    drawRoundRect(solid, box.topLeft, box.size * 0.7f, CornerRadius(round * 0.8f))
                    val pane = box.size * 0.72f
                    val at = box.bottomRight - Offset(pane.width, pane.height)
                    drawRoundRect(colors.pieceTop, at, pane, CornerRadius(round * 0.8f), alpha = 0.72f)
                    drawRoundRect(ink, at, pane, CornerRadius(round * 0.8f), Stroke(line))
                }
            }
        }
        is CornerKind -> {
            val shape = square(0.8f)
            drawRoundRect(ink, shape.topLeft, shape.size, CornerRadius((shape.width * 0.24f * option.scale)))
        }
        is CardKind -> {
            // One card of each set, or both halves for the one that follows the theme.
            val shape = square(0.86f)
            val corner = CornerRadius(shape.width * 0.26f)
            val dark = colors.cardInk
            val line = shape.width * 0.13f
            fun face(ground: Color, rim: Color) {
                drawRoundRect(ground, shape.topLeft, shape.size, corner)
                drawRoundRect(rim, shape.topLeft + Offset(line / 2, line / 2), DrawSize(shape.width - line, shape.height - line), CornerRadius(corner.x - line / 2), Stroke(line))
            }
            if (option != CardKind.Black) face(Color.White, dark) else face(dark, Color.White)
            if (option == CardKind.Match) clipRect(left = shape.center.x) { face(dark, Color.White) }
        }
        is FrameKind -> {
            val shape = square(0.86f)
            val line = shape.width * 0.1f * option.scale
            drawRoundRect(ink, shape.topLeft, shape.size, CornerRadius(shape.width * 0.26f), alpha = 0.28f)
            drawRoundRect(ink, shape.topLeft + Offset(line / 2, line / 2), DrawSize(shape.width - line, shape.height - line), CornerRadius(shape.width * 0.26f - line / 2), Stroke(line))
        }
        is CursorKind -> {
            val shape = square(0.74f)
            drawRoundRect(ink, square(0.46f).topLeft, square(0.46f).size, CornerRadius(round * 0.4f), alpha = 0.28f)
            cursorShape(
                option, shape, shape.width * 0.28f, Size.rim.toPx() * 1.5f,
                Brush.linearGradient(listOf(colors.outlineNear, colors.outlineFar), shape.topLeft, shape.bottomRight), colors.focusRing,
            )
        }
    }
}
