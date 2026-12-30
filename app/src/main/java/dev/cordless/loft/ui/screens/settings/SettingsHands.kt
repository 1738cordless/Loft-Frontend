package dev.cordless.loft.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowList
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Wide enough for the sections and their rows side by side. */
private val SideBySide = 600.dp
private val SectionsWidth = 216.dp

/** How small a pane starts when it grows out of the row that opened it. */
private const val OPENS_FROM = 0.94f

/** What a pane shows. Null [section] is the list of sections; null [page] is the section's rows. */
private data class Pane(val section: Section?, val page: ReaderPage?) {
    val depth get() = if (section == null) 0 else if (page == null) 1 else 2
}

@Composable
fun SettingsHands(model: SettingsModel, onResult: (PadResult) -> Unit, modifier: Modifier) {
    val page = model.page.takeIf { model.level == Level.Reading }
    BoxWithConstraints(modifier) {
        if (maxWidth >= SideBySide) {
            Row(Modifier.fillMaxSize().padding(horizontal = Space.x2), Arrangement.spacedBy(Space.x2)) {
                SectionList(
                    model, onResult, Modifier.width(SectionsWidth).fillMaxHeight(),
                    active = LocalHandsActive.current && model.level == Level.Sections, beside = true,
                )
                Panes(Pane(model.shown, page), model, Modifier.weight(1f)) { pane ->
                    PaneContent(pane, model, onResult, Modifier.fillMaxSize())
                }
            }
        } else {
            val section = model.section.takeIf { model.level != Level.Sections }
            Panes(Pane(section, page), model, Modifier.fillMaxSize().padding(horizontal = Space.x2)) { pane ->
                if (pane.section == null) {
                    SectionList(
                        model, onResult, Modifier.fillMaxSize(),
                        active = LocalHandsActive.current && model.level == Level.Sections, beside = false,
                    )
                } else {
                    Column(Modifier.fillMaxSize()) {
                        PaneTitle(stringResource(pane.page?.title ?: pane.section.label)) { onResult(model.goBack()) }
                        PaneContent(pane, model, onResult, Modifier.weight(1f).fillMaxWidth())
                    }
                }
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
            val origin = TransformOrigin(0.5f, (rows.focus + 0.5f) / rows.items.size.coerceAtLeast(1))
            when {
                reduced || deeper == 0 -> ContentTransform(fadeIn(tween(Motion.FAST)), fadeOut(tween(Motion.FAST)))
                deeper > 0 ->
                    (fadeIn(tween(Motion.BASE)) + scaleIn(tween(Motion.SLOW, easing = Motion.Decelerate), OPENS_FROM, origin)) togetherWith
                        fadeOut(tween(Motion.FAST))
                else ->
                    fadeIn(tween(Motion.BASE)) togetherWith
                        (fadeOut(tween(Motion.EXIT)) + scaleOut(tween(Motion.BACK, easing = Motion.Accelerate), OPENS_FROM, origin))
            }
        },
        label = "settings pane",
    ) { content(it) }
}

@Composable
private fun PaneContent(pane: Pane, model: SettingsModel, onResult: (PadResult) -> Unit, modifier: Modifier) {
    val section = pane.section ?: return
    val hasFocus = LocalHandsActive.current && section == model.section
    if (pane.page != null) {
        ReadingPane(model.readingOf(pane.page), hasFocus && model.level == Level.Reading, modifier) { ReaderText(pane.page) }
    } else {
        RowList(
            model.listOf(section),
            onResult = { result ->
                model.onRowTouched(section)
                onResult(result)
            },
            modifier = modifier.onGloballyPositioned { model.rowsBounds = it.boundsInRoot() },
            active = hasFocus && model.level == Level.Rows,
        )
    }
}

/** Where you are when only one level fits. Tapping it goes back, like B. */
@Composable
private fun PaneTitle(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(Size.touch).onTap { onBack() }.padding(horizontal = Space.x2 + Space.x3),
        Arrangement.spacedBy(Space.x3),
        Alignment.CenterVertically,
    ) {
        LoftIcon(R.drawable.ic_caret_left, tint = Loft.colors.textSecondary)
        LoftText(title, Loft.type.headline)
    }
}
