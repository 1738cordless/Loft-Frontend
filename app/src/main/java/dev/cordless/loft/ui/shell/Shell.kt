package dev.cordless.loft.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.device.DeviceStatus
import dev.cordless.loft.ui.components.BeamMenu
import dev.cordless.loft.ui.components.FocusOutlineHost
import dev.cordless.loft.ui.components.HintRow
import dev.cordless.loft.ui.components.LocalGlyphStyle
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LocalPressCount
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.ProvideTouch
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.puffyPanel
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftTheme
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues

/** What the stage must keep clear of: the status row and, on two screens, the hint row. */
val LocalStageInsets = compositionLocalOf { PaddingValues() }

private val RoomForThree = 520.dp

private enum class Pane { Stage, Hands, Both }

@Composable
fun LoftRoot(app: AppContainer, displayId: Int) {
    val settings by app.settings.state.collectAsState()
    LoftTheme(settings.reduceMotion, settings.theme) {
        if (!app.isReady) {
            Box(Modifier.fillMaxSize().background(Loft.colors.bgBase))
            return@LoftTheme
        }
        val session = app.session
        val roles = app.roles
        val pane = when {
            !roles.isDual -> Pane.Both
            displayId == roles.stageId -> Pane.Stage
            else -> Pane.Hands
        }
        SideEffect { session.dockIsAbove = roles.isDual }
        CompositionLocalProvider(
            LocalGlyphStyle provides settings.glyphs,
            LocalPadInUse provides app.focus.padInUse,
            LocalPressCount provides session.presses,
            LocalSingleScreen provides !roles.isDual,
        ) {
            ProvideTouch(app.focus::onTouch) {
                AnimatedContent(
                    pane,
                    Modifier.fillMaxSize().background(Loft.colors.bgBase),
                    transitionSpec = {
                        fadeIn(tween(Motion.BASE, delayMillis = Motion.FAST)) togetherWith fadeOut(tween(Motion.FAST))
                    },
                    label = "swap screens",
                ) {
                    when (it) {
                        Pane.Stage -> StagePane(app)
                        Pane.Hands -> HandsPane(app)
                        Pane.Both -> SinglePane(app)
                    }
                }
            }
        }
    }
}

@Composable
private fun StagePane(app: AppContainer) {
    val session = app.session
    val explaining = animateFloatAsState(if (session.menuOpen) 1f else 0f, Motion.base(), label = "explain")
    Box(Modifier.fillMaxSize()) {
        Backdrop(session.screen.tint, hingeBelow = true)
        CompositionLocalProvider(LocalStageInsets provides PaddingValues(top = Size.statusRow, bottom = Size.hintRow)) {
            PlaceContent(session, Modifier.graphicsLayer { alpha = 1f - explaining.value }) { place ->
                session.screenAt(place).Stage(Modifier.fillMaxSize())
            }
        }
        MenuExplanation(session, explaining)
        StatusRow(app.status, Modifier.align(Alignment.TopCenter), Size.marginStage)
        HintRow(
            session.screen.hints,
            Modifier
                .align(Alignment.BottomEnd)
                .graphicsLayer { alpha = 1f - explaining.value }
                .padding(horizontal = Size.marginStage)
                .height(Size.hintRow)
                .wrapContentHeight(),
        )
    }
}

@Composable
private fun HandsPane(app: AppContainer) {
    val session = app.session
    Box(Modifier.fillMaxSize()) {
        Backdrop(session.screen.tint, hingeBelow = false)
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().padding(vertical = Space.x2), Alignment.Center) { Dock(app) }
            HandsContent(session, Modifier.weight(1f))
        }
        MenuLayer(session)
    }
}

/** One display: the stage above, the hands below, the dock and hints along the bottom edge. */
@Composable
private fun SinglePane(app: AppContainer) {
    val session = app.session
    Box(Modifier.fillMaxSize()) {
        Backdrop(session.screen.tint, hingeBelow = true)
        Column(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalStageInsets provides PaddingValues(top = Size.statusRow)) {
                PlaceContent(session, Modifier.weight(0.42f)) { place -> session.screenAt(place).Stage(Modifier.fillMaxSize()) }
            }
            HandsContent(session, Modifier.weight(0.58f))
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = Size.marginHands, vertical = Space.x2)) {
                // An upright screen has room beside the dock for two hints, never for a third cut short.
                val most = if (maxWidth < RoomForThree) 2 else 3
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Dock(app)
                    HintRow(session.screen.hints, most = most)
                }
            }
        }
        StatusRow(app.status, Modifier.align(Alignment.TopCenter), Size.marginHands)
        MenuLayer(session)
    }
}

@Composable
private fun HandsContent(session: LoftSession, modifier: Modifier) {
    CompositionLocalProvider(LocalHandsActive provides (!session.dockFocused && !session.menuOpen)) {
        PlaceContent(session, modifier) { place -> session.screenAt(place).Hands(Modifier.fillMaxSize()) }
    }
}

/** Both screens change place with the same slide, so the device moves as one surface. */
@Composable
private fun PlaceContent(session: LoftSession, modifier: Modifier = Modifier, content: @Composable (Place) -> Unit) {
    val distance = with(LocalDensity.current) { Motion.TabSlide.roundToPx() }
    val reduced = Loft.reduceMotion
    AnimatedContent(
        session.place, modifier.fillMaxSize(),
        transitionSpec = {
            if (reduced) {
                ContentTransform(fadeIn(tween(Motion.FAST)), fadeOut(tween(Motion.FAST)))
            } else {
                val way = session.slide * distance
                (slideInHorizontally(tween(Motion.BASE, easing = Motion.Standard)) { way } + fadeIn(tween(Motion.BASE))) togetherWith
                    (slideOutHorizontally(tween(Motion.BASE, easing = Motion.Standard)) { -way } + fadeOut(tween(Motion.FAST)))
            }
        },
        label = "place",
    ) { content(it) }
}

@Composable
private fun MenuLayer(session: LoftSession) {
    val spec = session.menu ?: return
    BeamMenu(
        spec, session.menuClosing,
        onGone = session::onMenuGone,
        onResult = session::finish,
        onDismiss = {
            session.closeMenu()
            session.finish(dev.cordless.loft.core.input.PadResult.Closed)
        },
    )
}

/** While a menu is open on the hands, the stage says what the focused row does. */
@Composable
private fun MenuExplanation(session: LoftSession, shown: State<Float>) {
    val row = session.menu?.list?.focused ?: return
    Column(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = shown.value }
            .padding(horizontal = Size.marginStage),
        Arrangement.spacedBy(Space.x2, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        LoftText(row.label.get(), Loft.type.title)
        LoftText(
            row.about?.get().orEmpty(), Loft.type.body, Modifier.widthIn(max = 420.dp),
            Loft.colors.textSecondary, maxLines = 3, align = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/**
 * What everything rests on: pearl, or near black, with a fine weave of dots. Whatever is focused lends
 * its colour to a soft light at the hinge, so two screens read as one place.
 */
@Composable
private fun Backdrop(tint: Color?, hingeBelow: Boolean) {
    val colors = Loft.colors
    val glow by animateColorAsState((tint ?: colors.accent).copy(alpha = Loft.artTint), Motion.enter(), label = "tint")
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val ground = listOf(colors.skyFar, colors.skyNear)
            val base = Brush.verticalGradient(if (hingeBelow) ground else ground.reversed())
            val area = size
            val pitch = DotPitch.toPx()
            val dots = buildList {
                var y = pitch / 2
                var row = 0
                while (y < area.height) {
                    var x = if (row % 2 == 0) pitch / 2 else pitch
                    while (x < area.width) {
                        add(Offset(x, y))
                        x += pitch
                    }
                    y += pitch / 2
                    row++
                }
            }
            val hinge = Offset(size.width / 2, if (hingeBelow) size.height * 1.15f else size.height * -0.15f)
            onDrawBehind {
                drawRect(base)
                drawRect(Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), hinge, size.width * 0.62f))
                drawPoints(dots, PointMode.Points, colors.dots, DotSize.toPx(), StrokeCap.Round)
            }
        },
    )
}

private val DotPitch = 14.dp
private val DotSize = 1.5.dp

@Composable
private fun StatusRow(status: DeviceStatus, modifier: Modifier, margin: androidx.compose.ui.unit.Dp) {
    val colors = Loft.colors
    Row(
        modifier.fillMaxWidth().height(Size.statusRow).padding(horizontal = margin).wrapContentSize(Alignment.CenterEnd)
            .puffyPanel(Radius.full).height(Space.x8).padding(horizontal = Space.x3),
        Arrangement.spacedBy(Space.x2),
        Alignment.CenterVertically,
    ) {
        LoftIcon(
            if (status.onWifi) R.drawable.ic_wifi else R.drawable.ic_wifi_off, size = Size.iconXs,
            tint = if (status.onWifi) colors.textPrimary else colors.textMuted,
            description = stringResource(if (status.onWifi) R.string.wifi_on else R.string.wifi_none),
        )
        Battery(status)
        LoftText(status.time, Loft.type.caption)
    }
}

@Composable
fun Battery(status: DeviceStatus, modifier: Modifier = Modifier) {
    val colors = Loft.colors
    val level = status.batteryPercent
    val tone = when {
        status.isCharging -> colors.textPrimary
        level <= 10 -> colors.danger
        level <= 20 -> colors.warning
        else -> colors.textPrimary
    }
    Box(modifier, Alignment.Center) {
        LoftIcon(
            R.drawable.ic_battery, size = Size.iconXs, tint = tone,
            description = stringResource(if (status.isCharging) R.string.battery_charging else R.string.battery_level, level),
        )
        // The Phosphor battery's inner space, on its 256 grid.
        Box(
            Modifier.size(Size.iconXs).drawBehind {
                val unit = size.width / 256f
                val inner = 120f * unit
                drawRoundRect(
                    tone,
                    topLeft = Offset(48f * unit, 92f * unit),
                    size = androidx.compose.ui.geometry.Size(inner * level / 100f, 72f * unit),
                    cornerRadius = CornerRadius(8f * unit),
                )
            },
        )
    }
    if (status.isCharging) LoftIcon(R.drawable.ic_bolt, size = Size.iconXs, tint = tone)
}

/** A small floating pill. Every place keeps its own colour; the one you are in rests on a soft plate. */
@Composable
private fun Dock(app: AppContainer, modifier: Modifier = Modifier) {
    val session = app.session
    val colors = Loft.colors
    FocusOutlineHost(modifier, active = session.dockFocused && !session.menuOpen) {
        Row(
            Modifier.puffyPanel(Radius.full).height(Size.dock).padding(horizontal = Space.x2),
            Arrangement.spacedBy(Space.x1), Alignment.CenterVertically,
        ) {
            Place.dock.forEachIndexed { index, place ->
                val here = session.dockPlace == place
                val hue = SystemHues[DockHues[index % DockHues.size]]
                val fill by animateFloatAsState(if (here) 1f else 0f, Motion.focus(Loft.reduceMotion), label = "button")
                Box(
                    Modifier
                        .size(Size.touch, Size.dock)
                        .onTap { session.onDockTap(place) },
                    Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(DockButton)
                            .focusTarget(session.dockFocused && here, Radius.sm, scale = 1f, hue)
                            .drawBehind {
                                drawRoundRect(hue, cornerRadius = CornerRadius(Radius.sm.toPx()), alpha = PLATE * fill.coerceIn(0f, 1f))
                            },
                        Alignment.Center,
                    ) {
                        LoftIcon(place.icon, size = Size.iconMd, tint = hue, description = stringResource(place.label))
                    }
                    if (place == Place.Settings && app.updater.updateReady) {
                        Box(
                            Modifier.align(Alignment.TopEnd).padding(Space.x2).size(Space.x2)
                                .drawBehind { drawCircle(colors.accentLamp) },
                        )
                    }
                }
            }
        }
    }
}

private val DockButton = 34.dp
private const val PLATE = 0.18f

/** Places in the dock take these from the eight hues: blue, orange, slate. */
private val DockHues = listOf(0, 4, 7)
