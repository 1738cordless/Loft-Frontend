package dev.cordless.loft.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.launch

/**
 * What a sheet is about. [art] is the picture beside the title and [poster] the large one for the
 * stage; it is told which row has focus, so it can show what that row changes.
 */
class SheetFace(
    val title: UiText,
    val kicker: UiText? = null,
    val hue: Color? = null,
    val art: (@Composable (size: Dp) -> Unit)? = null,
    val poster: (@Composable (rowId: String?) -> Unit)? = null,
)

/**
 * A page that opens in the middle of the hands screen. [face] and [rows] are read fresh each time, so
 * they always show how things are. [step] is what L1 and R1 do, when the page has neighbours.
 */
class MenuSpec(
    private val face: () -> SheetFace,
    val step: ((by: Int) -> PadResult)? = null,
    val onClosed: () -> Unit = {},
    val custom: (@Composable (Modifier) -> Unit)? = null,
    val onInput: ((PadEvent) -> PadResult)? = null,
    rows: () -> List<RowItem>,
) {
    constructor(title: UiText, onClosed: () -> Unit = {}, rows: () -> List<RowItem>) :
        this({ SheetFace(title) }, null, onClosed, rows = rows)

    /** What the page said when it was closed, so it does not change its mind on the way out. */
    private var last by mutableStateOf<Pair<SheetFace, List<RowItem>>?>(null)

    val list = RowListState { last?.second ?: rows() }
    fun faceNow(): SheetFace = last?.first ?: face()

    fun thaw() { last = null }

    fun freeze() {
        list.settle()
        if (last == null) last = face() to list.items
    }
}

/** Loft's one pop-up: a cushion that rises in the middle while everything behind it steps back. */
@Composable
fun Sheet(spec: MenuSpec, closing: Boolean, onGone: () -> Unit, onResult: (PadResult) -> Unit, onDismiss: () -> Unit) {
    val reduced = Loft.reduceMotion
    val dim = remember { Animatable(0f) }
    val rise = remember { Animatable(0f) }
    LaunchedEffect(closing) {
        if (closing) {
            launch { rise.animateTo(0f, Motion.exit()) }
            dim.animateTo(0f, Motion.exit())
            onGone()
        } else {
            launch { dim.animateTo(1f, Motion.base()) }
            rise.animateTo(1f, Motion.settle(reduced))
        }
    }
    val colors = Loft.colors
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .drawBehind { drawRect(colors.scrim, alpha = SCRIM * dim.value) }
            .onTap { onDismiss() }
            .padding(Size.sheetMargin),
        Alignment.Center,
    ) {
        val tallest = maxHeight
        AnimatedContent(
            spec,
            Modifier.graphicsLayer {
                val p = rise.value
                // Solid almost at once: a page you can look through is two pages on top of each other.
                alpha = (p * SOLID_AFTER).coerceIn(0f, 1f)
                if (!reduced) {
                    val s = STARTS_AT + (1 - STARTS_AT) * p
                    scaleX = s
                    scaleY = s
                    translationY = (1 - p) * Motion.SheetRise.toPx() * if (closing) 1 else 2
                }
            },
            transitionSpec = { takeTurns(if (reduced) 1f else STARTS_AT) },
            contentAlignment = Alignment.Center,
            label = "sheet",
        ) { page ->
            CursorFollows {
                Column(
                    Modifier.widthIn(max = Size.sheetWidth).fillMaxWidth().heightIn(max = tallest)
                        .puffyPanel(Radius.lg).clip(RoundedCornerShape(Radius.lg)).onTap { },
                ) {
                    val face = page.faceNow()
                    SheetTitle(face, hasNeighbours = page.step != null) { by -> page.step?.invoke(by)?.let(onResult) }
                    if (page.custom != null) page.custom.invoke(Modifier.weight(1f)) else RowList(
                        page.list, onResult, Modifier.weight(1f, fill = false), active = !closing,
                        padding = PaddingValues(Space.x3), onPanel = true, hue = face.hue,
                    )
                    // With two screens the stage explains the focused row; with one, the page does it itself.
                    if (LocalSingleScreen.current && page.custom == null) {
                        LoftText(
                            page.list.focused?.about?.get().orEmpty(), Loft.type.label,
                            Modifier.padding(start = Space.x6, end = Space.x6, bottom = Space.x3),
                            colors.textSecondary, maxLines = 2,
                        )
                    }
                }
            }
        }
    }
}

private const val SCRIM = 0.55f
private const val SOLID_AFTER = 5f
private const val STARTS_AT = 0.88f
private const val TINTED = 0.12f
private const val LONG_TITLE = 18
private val ArtSize = 56.dp

@Composable
private fun SheetTitle(face: SheetFace, hasNeighbours: Boolean, onStep: (Int) -> Unit) {
    val colors = Loft.colors
    val hue = face.hue ?: colors.accent
    Row(
        Modifier.fillMaxWidth().drawBehind { drawRect(hue, alpha = TINTED) }.padding(horizontal = Space.x4, vertical = Space.x3),
        Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
    ) {
        if (hasNeighbours) Glyph(PadButton.L1, Modifier.onTap { onStep(-1) }, colors.textSecondary)
        TakeTurns(
            face, Modifier.weight(1f), if (hasNeighbours) Alignment.Center else Alignment.CenterStart,
            contentKey = { it.title },
        ) { shown ->
            Row(
                Modifier.fillMaxWidth(),
                Arrangement.spacedBy(Space.x4, if (hasNeighbours) Alignment.CenterHorizontally else Alignment.Start),
                Alignment.CenterVertically,
            ) {
                shown.art?.invoke(ArtSize)
                Column(Modifier.weight(1f, fill = !hasNeighbours)) {
                    shown.kicker?.let { LoftText(it.get(), Loft.type.label, color = colors.textSecondary) }
                    val title = shown.title.get()
                    LoftText(title, if (title.length > LONG_TITLE) Loft.type.headline else Loft.type.title, maxLines = 2)
                }
            }
        }
        if (hasNeighbours) Glyph(PadButton.R1, Modifier.onTap { onStep(1) }, colors.textSecondary)
    }
}
