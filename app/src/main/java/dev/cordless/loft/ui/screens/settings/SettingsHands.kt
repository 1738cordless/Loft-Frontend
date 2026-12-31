package dev.cordless.loft.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.BoxGrid
import dev.cordless.loft.ui.components.CursorFollows
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.arrive
import dev.cordless.loft.ui.components.leave
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.takeTurns
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** How small a pane starts when it grows out of the row that opened it. */
private const val OPENS_FROM = 0.94f

/** What a pane shows. Null [section] is the list of sections; null [page] is the section's rows. */
private data class Pane(val section: Section?, val page: ReaderPage?) {
    val depth get() = if (section == null) 0 else if (page == null) 1 else 2
}

@Composable
fun SettingsHands(model: SettingsModel, onResult: (PadResult) -> Unit, modifier: Modifier) {
    val page = model.page.takeIf { model.level == Level.Reading }
    val section = model.section.takeIf { model.level != Level.Sections }
    Panes(Pane(section, page), model, modifier.padding(horizontal = Space.x2)) { pane ->
        if (pane.section == null) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                BoxGrid(
                    model.sections, onResult, active = LocalHandsActive.current && model.level == Level.Sections, columns = SettingsModel.COLUMNS,
                )
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                PaneTitle(stringResource(pane.page?.title ?: pane.section.label), pane.section) { onResult(model.goBack()) }
                PaneContent(pane, model, onResult, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/** Going deeper grows out of the row that was pressed; going back shrinks into it again. */
@Composable
private fun Panes(pane: Pane, model: SettingsModel, modifier: Modifier, content: @Composable (Pane) -> Unit) {
    val reduced = Loft.reduceMotion
    AnimatedContent(
        pane, modifier,
        transitionSpec = {
            val deeper = targetState.depth - initialState.depth
            val rows = if (maxOf(targetState.depth, initialState.depth) == 2) model.listOf(model.section) else model.sections
            val plan = rows.planOf(rows.tab, rows.columns)
            val from = plan.cellOf(rows.focus)
            val origin = if (from == null) {
                TransformOrigin.Center
            } else {
                TransformOrigin((from.col + from.cols / 2f) / plan.columns, (from.row + from.rows / 2f) / plan.rows)
            }
            when {
                reduced || deeper == 0 -> takeTurns()
                deeper > 0 ->
                    (arrive() + scaleIn(tween(Motion.SLOW, Motion.LEAVE, Motion.Decelerate), OPENS_FROM, origin)) togetherWith leave()
                else ->
                    arrive() togetherWith
                        (leave() + scaleOut(tween(Motion.BACK, easing = Motion.Accelerate), OPENS_FROM, origin))
            }
        },
        label = "settings pane",
    ) { CursorFollows { content(it) } }
}

@Composable
private fun PaneContent(pane: Pane, model: SettingsModel, onResult: (PadResult) -> Unit, modifier: Modifier) {
    val section = pane.section ?: return
    val hasFocus = LocalHandsActive.current && section == model.section
    if (pane.page != null) {
        ReadingPane(model.readingOf(pane.page), hasFocus && model.level == Level.Reading, modifier) { ReaderText(pane.page) }
    } else {
        Box(modifier, Alignment.TopCenter) {
            BoxGrid(model.listOf(section), onResult, active = hasFocus && model.level == Level.Rows, hue = section.hue, columns = SettingsModel.COLUMNS)
        }
    }
}

/** Where you are. Tapping it goes back, like B. */
@Composable
private fun PaneTitle(title: String, section: Section, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = Space.x2).height(Size.touch).onTap { onBack() }.padding(horizontal = Space.x3),
        Arrangement.spacedBy(Space.x3),
        Alignment.CenterVertically,
    ) {
        LoftIcon(R.drawable.ic_caret_left, tint = Loft.colors.textSecondary)
        IconPlate(section.icon, section.hue, Space.x8)
        LoftText(title, Loft.type.headline)
    }
}
