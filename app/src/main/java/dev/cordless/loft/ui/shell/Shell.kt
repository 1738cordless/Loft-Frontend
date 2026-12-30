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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftTheme
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** What the stage must keep clear of: the status row and, on two screens, the hint row. */
val LocalStageInsets = compositionLocalOf { PaddingValues() }

private enum class Pane { Stage, Hands, Both }

@Composable
fun LoftRoot(app: AppContainer, displayId: Int) {
    val settings by app.settings.state.collectAsState()
    LoftTheme(reduceMotion = settings.reduceMotion) {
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
                .height(Size.hintRow),
        )
    }
}

@Composable
private fun HandsPane(app: AppContainer) {
    val session = app.session
    Box(Modifier.fillMaxSize()) {
        Backdrop(session.screen.tint, hingeBelow = false)
        Column(Modifier.fillMaxSize()) {
            Dock(app, Modifier.padding(horizontal = Size.marginHands, vertical = Space.x1))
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
            Row(
                Modifier.fillMaxWidth().padding(horizontal = Size.marginHands, vertical = Space.x1),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                Dock(app)
                HintRow(session.screen.hints)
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
 * The room behind everything: a quiet tone, wide slanted bands like rafters, and a faint wash of
 * colour from whatever is focused. The bands meet at the hinge, so two screens read as one room.
 */
@Composable
private fun Backdrop(tint: Color?, hingeBelow: Boolean) {
    val colors = Loft.colors
    val wash by animateColorAsState(
        (tint ?: colors.bgRaised).copy(alpha = if (tint == null) 0f else Loft.artTint), Motion.enter(), label = "tint",
    )
    Box(
        Modifier.fillMaxSize().drawBehind {
            val far = colors.bgBase
            val near = colors.bgRaised
            drawRect(Brush.verticalGradient(if (hingeBelow) listOf(far, near) else listOf(near, far)))
            drawRect(
                Brush.verticalGradient(
                    if (hingeBelow) listOf(wash.copy(alpha = wash.alpha * 0.35f), wash)
                    else listOf(wash, wash.copy(alpha = wash.alpha * 0.35f)),
                ),
            )
            rafters(colors.textPrimary.copy(alpha = 0.022f), hingeBelow)
        },
    )
}

private fun DrawScope.rafters(color: Color, hingeBelow: Boolean) {
    val slope = size.height * 0.6f
    val band = size.width * 0.17f
    for (i in 0..2) {
        val atHinge = size.width * (0.08f + i * 0.36f)
        val away = atHinge + if (hingeBelow) slope else -slope
        val hingeY = if (hingeBelow) size.height else 0f
        val farY = size.height - hingeY
        drawPath(
            Path().apply {
                moveTo(atHinge, hingeY)
                lineTo(away, farY)
                lineTo(away + band, farY)
                lineTo(atHinge + band, hingeY)
                close()
            },
            color,
        )
    }
}

@Composable
private fun StatusRow(status: DeviceStatus, modifier: Modifier, margin: androidx.compose.ui.unit.Dp) {
    val colors = Loft.colors
    Row(
        modifier.fillMaxWidth().height(Size.statusRow).padding(horizontal = margin),
        Arrangement.spacedBy(Space.x2, Alignment.End),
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

@Composable
private fun Dock(app: AppContainer, modifier: Modifier = Modifier) {
    val session = app.session
    val colors = Loft.colors
    FocusOutlineHost(modifier, active = session.dockFocused && !session.menuOpen) {
        Row(Modifier.height(Size.dock), Arrangement.spacedBy(Space.x2)) {
            Place.dock.forEach { place ->
                val here = session.dockPlace == place
                val tone by animateColorAsState(if (here) colors.textPrimary else colors.textMuted, Motion.fast(), label = "dock")
                val pill by animateFloatAsState(if (here) 1f else 0f, Motion.focus(Loft.reduceMotion), label = "pill")
                Box(
                    Modifier
                        .size(Size.touch, Size.dock)
                        // Keeps the outline clear of the screen edge.
                        .padding(vertical = Space.x1)
                        .focusTarget(session.dockFocused && here, Radius.sm, scale = 1f)
                        .onTap { session.onDockTap(place) }
                        .drawBehind {
                            val width = Space.x4.toPx() * pill
                            val height = Size.pill.toPx()
                            drawRoundRect(
                                colors.textPrimary,
                                topLeft = Offset((size.width - width) / 2, size.height - height),
                                size = androidx.compose.ui.geometry.Size(width, height),
                                cornerRadius = CornerRadius(height / 2),
                                alpha = pill.coerceIn(0f, 1f),
                            )
                        },
                    Alignment.Center,
                ) {
                    LoftIcon(place.icon, size = Size.iconMd, tint = tone, description = stringResource(place.label))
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
