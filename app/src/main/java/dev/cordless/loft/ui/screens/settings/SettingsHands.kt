package dev.cordless.loft.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.BoxGrid
import dev.cordless.loft.ui.components.CursorFollows
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RailTab
import dev.cordless.loft.ui.components.SideRail
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.arrive
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.leave
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.pageFoot
import dev.cordless.loft.ui.components.softFoot
import dev.cordless.loft.ui.components.takeTurns
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.EdgeTab
import dev.cordless.loft.ui.screens.home.EdgeTabs
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.systems.icon
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** How small a pane starts when it grows out of the row that opened it. */
private const val OPENS_FROM = 0.94f

/** What a pane shows: a page of text that was opened in [section], or the sections with their boxes while there is no [page]. */
private data class Pane(val section: Section?, val page: ReaderPage?) {
    val depth get() = if (page == null) 0 else 1
}

@Composable
fun SettingsHands(model: SettingsModel, onResult: (PadResult) -> Unit, modifier: Modifier) {
    val page = model.page.takeIf { model.level == Level.Reading }
    val section = model.section.takeIf { page != null }
    val single = LocalSingleScreen.current
    SideEffect { model.isAcross = single }
    Panes(Pane(section, page), model, modifier) { pane ->
        if (pane.page != null) {
            Column(Modifier.fillMaxSize().padding(horizontal = Space.x2)) {
                PaneTitle(stringResource(pane.page.title), pane.section ?: Section.About) { onResult(model.goBack()) }
                PaneContent(pane, model, onResult, Modifier.weight(1f).fillMaxWidth())
            }
        } else if (single) {
            Column(Modifier.fillMaxSize()) {
                EdgeTabs(
                    model.railTabs().map { EdgeTab(it.key, it.label.get(), it.icon, it.hue ?: Loft.colors.accent) },
                    model.shown.ordinal, LocalHandsActive.current && model.level == Level.Sections,
                ) { onResult(model.show(Section.entries[it])) }
                SectionBoxes(model, onResult, Modifier.weight(1f).fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxSize()) {
                SideRail(
                    model.railTabs(), model.shown.ordinal, LocalHandsActive.current && model.level == Level.Sections, names = true,
                    Modifier.width(RailWidth).padding(start = Space.x4, top = Space.x4), caps = false,
                ) { index -> Section.entries.getOrNull(index)?.let { onResult(model.show(it)) } }
                SectionBoxes(model, onResult, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

private val RailWidth = 138.dp

private fun SettingsModel.railTabs() = Section.entries.map {
    RailTab(it.name, text(it.label), it.icon, it.hue, note = it == Section.About && host.updateReady)
}

/** The boxes of the section on show. They change with it at once, so looking around needs no button. */
@Composable
private fun SectionBoxes(model: SettingsModel, onResult: (PadResult) -> Unit, modifier: Modifier) {
    val hasFocus = LocalHandsActive.current && model.level == Level.Rows
    TakeTurns(model.shown, modifier.softFoot(), Alignment.TopCenter) { section ->
        BoxGrid(
            model.listOf(section), { result -> onResult(if (model.level == Level.Sections) { model.open(section); result } else result) },
            Modifier.fillMaxWidth(), active = hasFocus && section == model.shown, padding = PaddingValues(Space.x4, Space.x4, Space.x4, Space.x4 + pageFoot), hue = section.hue,
            // With one screen this section is two even rows instead of a tall page.
            columns = if (model.isAcross && section == Section.Look) SettingsModel.COLUMNS + 1 else SettingsModel.COLUMNS,
        )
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
            val rows = model.listOf(model.section)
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
    val read = pane.page ?: return
    ReadingPane(model.readingOf(read), hasFocus && model.level == Level.Reading, modifier) { ReaderText(read) }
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
