package dev.cordless.loft.ui.shell

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.ScreenEdge
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.edgeBar
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/**
 * While a page is open on the hands, the stage belongs to what the page is about: its art fills the
 * screen. The focused box adds one thing, a line of help on a bar in the lower corner.
 */
@Composable
internal fun SheetStage(session: LoftSession, shown: () -> Float) {
    val spec = session.menu ?: return
    val face = spec.faceNow()
    val row = spec.list.focused
    Box(
        // It waits for the page behind to be gone, so two texts never cross.
        Modifier.fillMaxSize().graphicsLayer { alpha = (shown() * 2 - 1).coerceAtLeast(0f) },
    ) {
        CompositionLocalProvider(LocalStageInsets provides PaddingValues(top = Size.statusRow, bottom = CaptionRoom)) {
            Subject(face, row)
        }
        if (row != null) StageCaption(row)
    }
}

@Composable
private fun Subject(face: SheetFace, row: RowItem?) {
    val poster = face.poster
    if (poster == null || !face.fillsStage) Scene(row?.hue ?: face.hue ?: Loft.colors.accent, band = false)
    Box(
        if (face.fillsStage) {
            Modifier.fillMaxSize()
        } else {
            Modifier.fillMaxSize().padding(LocalStageInsets.current).padding(horizontal = Size.marginStage, vertical = Space.x3)
        },
        Alignment.Center,
    ) {
        if (poster != null) {
            poster(row?.id)
        } else {
            val icon = row?.icon
            TakeTurns(icon, Modifier, Alignment.Center, grow = 0.94f) { mark ->
                if (mark != null) IconPlate(mark, row?.hue ?: face.hue ?: Loft.colors.accent, SubjectMark)
            }
        }
    }
}

/** The name of the focused box and a short line of help, on a bar that grows out of the lower corner. */
@Composable
internal fun BoxScope.StageCaption(row: RowItem) {
    if (!dev.cordless.loft.ui.theme.LocalGuidance.current) return
    BoxWithConstraints(Modifier.matchParentSize(), Alignment.BottomStart) {
        // On a narrow screen the help wraps earlier, so it never runs under the button hints.
        val room = maxWidth - LocalHintsWidth.current - Size.marginStage - Space.x6 - Space.x2
        CaptionBar(row, room.coerceIn(CaptionLeast, CaptionWidth))
    }
}

@Composable
private fun CaptionBar(row: RowItem, width: Dp) {
    Box(
        Modifier.edgeBar(ScreenEdge.BottomStart, Radius.lg).heightIn(min = Size.bar)
            .padding(start = Space.x4 + Space.x1, end = Space.x6, top = Space.x2, bottom = Space.x2),
        Alignment.CenterStart,
    ) {
        TakeTurns(row, contentKey = { it.id }) { said ->
            Column(Modifier.widthIn(max = width), Arrangement.Center) {
                LoftText(said.label.get(), Loft.type.body)
                said.about?.let { LoftText(it.get(), Loft.type.label, color = Loft.colors.textSecondary, maxLines = CAPTION_LINES) }
            }
        }
    }
}

/** What the bar takes from the lower end of the stage. */
internal val CaptionRoom = 92.dp
private val CaptionWidth = 336.dp
private val CaptionLeast = 160.dp
private const val CAPTION_LINES = 4

/** What the button hints take from the lower corner of the stage. */
internal val LocalHintsWidth = compositionLocalOf { 0.dp }
private val SubjectMark = 144.dp
