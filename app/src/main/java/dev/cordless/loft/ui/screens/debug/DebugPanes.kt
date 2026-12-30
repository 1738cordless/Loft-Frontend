package dev.cordless.loft.ui.screens.debug

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.RowList
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

private val ListWidth = 216.dp

/** Two screens: the stage is the detail. One screen: the stage only says what the test is for. */
@Composable
fun DebugStage(app: AppContainer, model: DebugModel, tools: DebugTools, modifier: Modifier) {
    val view = LocalView.current
    LaunchedEffect(view) { model.stageDrawnOn = view.display?.displayId }
    if (LocalSingleScreen.current) {
        Row(
            modifier.padding(LocalStageInsets.current).padding(horizontal = Size.marginHands),
            Arrangement.spacedBy(Space.x6),
            Alignment.CenterVertically,
        ) {
            LoftIcon(model.item.icon, size = Size.iconLg, tint = Loft.colors.textSecondary)
            Column(verticalArrangement = Arrangement.spacedBy(Space.x1)) {
                LoftText(stringResource(model.item.label), Loft.type.headline)
                LoftText(stringResource(model.item.about), Loft.type.label, color = Loft.colors.textSecondary, maxLines = 3)
            }
        }
    } else {
        val session = app.session
        DebugDetail(
            app, model, tools,
            hasFocus = model.entered && !session.dockFocused && !session.menuOpen,
            modifier = modifier.padding(LocalStageInsets.current).padding(horizontal = Size.marginStage - Space.x2),
        )
    }
}

@Composable
fun DebugHands(app: AppContainer, model: DebugModel, tools: DebugTools, modifier: Modifier) {
    val view = LocalView.current
    LaunchedEffect(view) { model.handsDrawnOn = view.display?.displayId }
    val active = LocalHandsActive.current
    val onResult = app.session::finish
    if (LocalSingleScreen.current) {
        Row(modifier.padding(horizontal = Space.x2), Arrangement.spacedBy(Space.x2)) {
            RowList(model.list, onResult, Modifier.width(ListWidth).fillMaxHeight(), active && !model.entered)
            DebugDetail(app, model, tools, active && model.entered, Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        RowList(model.list, onResult, modifier.padding(horizontal = Space.x2), active && !model.entered)
    }
}

@Composable
private fun DebugDetail(app: AppContainer, model: DebugModel, tools: DebugTools, hasFocus: Boolean, modifier: Modifier) {
    AnimatedContent(
        model.item, modifier,
        transitionSpec = { ContentTransform(fadeIn(tween(Motion.FAST)), fadeOut(tween(Motion.FAST)), sizeTransform = null) },
        label = "debug detail",
    ) { item ->
        Box(Modifier.fillMaxSize()) {
            when (item) {
                DebugItem.Screens -> ScreensDetail(app, model, hasFocus)
                DebugItem.Controllers -> ControllersDetail(model, tools.controllers.all, { app.focus.lastPressUptime }, hasFocus)
                DebugItem.Timing -> TimingDetail(tools.timing)
                DebugItem.Frames -> FramesDetail(app, tools)
                DebugItem.Log -> LogDetail(model, hasFocus)
                DebugItem.Report -> ReportDetail(tools.copiedAt)
            }
        }
    }
}
