package dev.cordless.loft.ui.screens.debug

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.device.DebugLog
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.screens.settings.ReadingPane
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Below this, a second column would squeeze its values onto too many lines. */
private val TwoColumns = 560.dp

@Composable
fun ScreensDetail(app: AppContainer, model: DebugModel, hasFocus: Boolean) {
    val screens = app.screens.all
    BoxWithConstraints {
        val columns = if (maxWidth >= TwoColumns && screens.size > 1) 2 else 1
        ReadingPane(model.readingOf(DebugItem.Screens), hasFocus) {
            screens.chunked(columns).forEach { pair ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x6)) {
                    pair.forEach { screen ->
                        Column(Modifier.weight(1f)) {
                            LoftText("${screen.id}  ${screen.name}", Loft.type.headline)
                            Box(Modifier.height(Space.x1))
                            screenFacts(screen, app.roles, model.stageDrawnOn, model.handsDrawnOn).forEach { FactRow(it) }
                        }
                    }
                    if (pair.size < columns) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

/** What Android lists on the left; what Loft heard, as it happens, on the right. */
@Composable
fun ControllersDetail(model: DebugModel, controllers: List<Controller>, lastPressUptime: () -> Long, hasFocus: Boolean) {
    Row(Modifier.fillMaxSize()) {
        ReadingPane(model.readingOf(DebugItem.Controllers), hasFocus, Modifier.weight(0.55f)) {
            if (controllers.isEmpty()) {
                LoftText(stringResource(R.string.debug_no_controllers), Loft.type.label, color = Loft.colors.textSecondary, maxLines = 4)
            }
            controllers.forEach { controller ->
                Column {
                    LoftText(controller.name, Loft.type.headline)
                    controllerFacts(controller).forEach { FactRow(it) }
                }
            }
        }
        DetailPanel(Modifier.weight(0.45f)) {
            val presses = model.presses
            // The heading takes one line and each press one row; show as many whole rows as fit.
            val room = ((maxHeight - HeadingHeight) / PressHeight).toInt().coerceIn(1, DebugModel.PRESSES)
            Column {
                Box(Modifier.height(HeadingHeight), Alignment.CenterStart) {
                    LoftText(
                        if (presses.isEmpty()) stringResource(R.string.debug_no_presses)
                        else stringResource(R.string.debug_last_press, lastPressUptime()),
                        Loft.type.label, color = Loft.colors.textSecondary,
                    )
                }
                presses.take(room).forEach { PressRow(it) }
            }
        }
    }
}

private val HeadingHeight = Space.x6

/** Twelve of these and the heading fill the panel on a dual-screen stage. */
private val PressHeight = 22.dp

@Composable
private fun PressRow(press: PressRecord) {
    Row(Modifier.fillMaxWidth().height(PressHeight), Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
        Box(Modifier.width(Size.iconSm + Space.x3), Alignment.Center) { ActionMark(press.action) }
        // The action's name in the code, so what is seen here can be matched to it.
        LoftText(press.action.name, Loft.type.label, Modifier.weight(1f))
        if (press.isRepeat) LoftText(stringResource(R.string.debug_held), Loft.type.label, color = Loft.colors.textMuted)
        press.sinceLast?.let { LoftText(stringResource(R.string.debug_ms, "+$it"), Loft.type.label, color = Loft.colors.textSecondary) }
    }
}

@Composable
private fun ActionMark(action: PadAction) {
    when (action) {
        PadAction.Up -> LoftIcon(R.drawable.ic_caret_up)
        PadAction.Down -> LoftIcon(R.drawable.ic_caret_down)
        PadAction.Left -> LoftIcon(R.drawable.ic_caret_left)
        PadAction.Right -> LoftIcon(R.drawable.ic_caret_right)
        PadAction.Open -> Glyph(PadButton.A)
        PadAction.Back -> Glyph(PadButton.B)
        PadAction.Options -> Glyph(PadButton.Y)
        PadAction.Favourite -> Glyph(PadButton.X)
        PadAction.PrevTab -> Glyph(PadButton.L1)
        PadAction.NextTab -> Glyph(PadButton.R1)
        PadAction.PrevPage -> Glyph(PadButton.L2)
        PadAction.NextPage -> Glyph(PadButton.R2)
        PadAction.Menu -> Glyph(PadButton.Start)
        PadAction.Sort -> Glyph(PadButton.Select)
        PadAction.Swap -> LoftIcon(R.drawable.ic_swap)
    }
}

/** One block of text rather than 200 rows, so opening the log never drops a frame. */
@Composable
fun LogDetail(model: DebugModel, hasFocus: Boolean) {
    val colors = Loft.colors
    val lines = DebugLog.lines
    ReadingPane(model.readingOf(DebugItem.Log), hasFocus) {
        BasicText(
            buildAnnotatedString {
                lines.forEachIndexed { i, line ->
                    if (i > 0) append('\n')
                    withStyle(SpanStyle(colors.textMuted)) { append(line.time) }
                    append("  ")
                    withStyle(SpanStyle(colors.textSecondary)) { append(line.area) }
                    append("  ")
                    append(line.message)
                }
            },
            style = Loft.type.label.copy(color = colors.textPrimary),
        )
    }
}

@Composable
fun ReportDetail(copiedAt: String?) = DetailPanel {
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(Space.x2, Alignment.CenterVertically)) {
        LoftText(
            if (copiedAt == null) stringResource(R.string.debug_report_ready) else stringResource(R.string.debug_report_copied, copiedAt),
            Loft.type.title, maxLines = 2,
        )
        LoftText(stringResource(R.string.debug_report_inside), Loft.type.label, color = Loft.colors.textSecondary, maxLines = 4)
        LoftText(stringResource(R.string.debug_report_private), Loft.type.label, color = Loft.colors.textMuted, maxLines = 3)
    }
}
