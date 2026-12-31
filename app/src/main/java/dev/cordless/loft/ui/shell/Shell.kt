package dev.cordless.loft.ui.shell

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.device.DeviceStatus
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.ui.components.Bundled
import dev.cordless.loft.ui.components.BundledArt
import dev.cordless.loft.ui.components.CursorFollows
import dev.cordless.loft.ui.components.CursorHost
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.HintRow
import dev.cordless.loft.ui.components.KeyCap
import dev.cordless.loft.ui.components.LocalGlyphStyle
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LocalPressCount
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.ProvideTouch
import dev.cordless.loft.ui.components.ScreenEdge
import dev.cordless.loft.ui.components.Sheet
import dev.cordless.loft.ui.components.SoftShadow
import dev.cordless.loft.ui.components.arrive
import dev.cordless.loft.ui.components.edgeBar
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.leave
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.softBottom
import dev.cordless.loft.ui.components.takeTurns
import dev.cordless.loft.ui.components.tray
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftTheme
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** What the stage must keep clear of: the status row and, on two screens, the hint row. */
val LocalStageInsets = compositionLocalOf { PaddingValues() }

private val RoomForThree = 520.dp

internal enum class Pane { Stage, Hands, Both }

/** Picks which half this display draws so the two screens never mirror each other. */
internal fun paneFor(roles: ScreenRoles, displayId: Int): Pane = when {
    !roles.isDual -> Pane.Both
    displayId == roles.stageId -> Pane.Stage
    displayId == roles.handsId -> Pane.Hands
    else -> Pane.Both
}

@Composable
fun LoftRoot(app: AppContainer, displayId: Int) {
    val settings by app.settings.state.collectAsState()
    LoftTheme(settings.reduceMotion, settings.theme) {
        if (!app.isReady) {
            Box(Modifier.fillMaxSize().background(Loft.colors.bgBase))
        }
    }
    if (!app.isReady) return
    val context = LocalContext.current
    LaunchedEffect(app) { BundledArt.warm(context, app.library.systems.map { it.id }) }
    val pane = paneFor(app.roles, displayId)
    ThemeReveal(settings.theme, settings.reduceMotion, hingeBelow = pane != Pane.Hands) { theme ->
        LoftTheme(settings.reduceMotion, theme) { Panes(app, settings.glyphs, pane) }
    }
}

@Composable
private fun Panes(app: AppContainer, glyphs: GlyphStyle, pane: Pane) {
    val session = app.session
    val roles = app.roles
    CompositionLocalProvider(
        LocalGlyphStyle provides glyphs,
        LocalPadInUse provides app.focus.padInUse,
        LocalPressCount provides session.presses,
        LocalSingleScreen provides !roles.isDual,
    ) {
        ProvideTouch(app.focus::onTouch) {
            AnimatedContent(
                pane,
                Modifier.fillMaxSize().background(Loft.colors.bgBase),
                transitionSpec = { takeTurns() },
                label = "swap screens",
            ) {
                CursorFollows {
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
    val density = LocalDensity.current
    var hintsWidth by remember { mutableStateOf(0.dp) }
    Box(Modifier.fillMaxSize()) {
        Backdrop(session.screen.tint, hingeBelow = true)
        CompositionLocalProvider(LocalStageInsets provides PaddingValues(top = Size.statusRow, bottom = Size.hintRow), LocalHintsWidth provides hintsWidth) {
            PlaceContent(session, Modifier.graphicsLayer { alpha = (1f - explaining.value * 2).coerceAtLeast(0f) }) { place ->
                session.screenAt(place).Stage(Modifier.fillMaxSize())
            }
        }
        CompositionLocalProvider(LocalHintsWidth provides hintsWidth) { SheetStage(session, explaining::value) }
        StatusBar(app.status, Modifier.align(Alignment.TopEnd))
        HintRow(session.hints, Modifier.align(Alignment.BottomEnd).onSizeChanged { hintsWidth = with(density) { it.width.toDp() } })
    }
}

@Composable
private fun HandsPane(app: AppContainer) {
    val session = app.session
    // An open page covers the tray and has a title of its own, so the bars over it leave.
    val bars = animateFloatAsState(if (session.menuOpen) 0f else 1f, Motion.fast(), label = "bars")
    CursorHost(Modifier.fillMaxSize()) {
        Backdrop(session.screen.tint, hingeBelow = false)
        Column(Modifier.fillMaxSize()) {
            // The way around Loft lies right under the hinge, so nothing ever covers the last row of tiles.
            if (session.place != Place.Setup) {
                Row(Modifier.fillMaxWidth().height(Size.dockRoom).graphicsLayer { alpha = bars.value }, Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Dock(app, Modifier.edgeBar(ScreenEdge.TopStart))
                    TitleBar(session.screen.nameplate, Modifier.edgeBar(ScreenEdge.TopEnd))
                }
            }
            HandsTray(Modifier.weight(1f).padding(top = if (session.place == Place.Setup) Size.barMargin else 0.dp)) {
                HandsContent(session, Modifier.fillMaxSize())
            }
        }
        MenuLayer(session)
    }
}

/** The tray everything on the hands lies in. It runs on below the edge of the screen. */
@Composable
private fun HandsTray(modifier: Modifier, content: @Composable () -> Unit) =
    Box(modifier.fillMaxWidth().padding(horizontal = Size.barMargin).tray(Radius.lg, open = true).clip(TrayTop)) { content() }

/** Draws [more] below its own place, behind what comes after it there. */
private fun Modifier.reachBelow(more: Dp) = layout { measurable, constraints ->
    val extra = more.roundToPx()
    val placed = measurable.measure(constraints.copy(minHeight = constraints.minHeight + extra, maxHeight = constraints.maxHeight + extra))
    layout(placed.width, placed.height - extra) { placed.place(0, 0) }
}

private val TrayTop = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg)

/** One display: the stage above, the tray below, and the dock and hints along the bottom edge. */
@Composable
private fun SinglePane(app: AppContainer) {
    val session = app.session
    val stageShare = session.screen.singleStageShare
    CursorHost(Modifier.fillMaxSize()) {
        Backdrop(session.screen.tint, hingeBelow = true)
        Column(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalStageInsets provides PaddingValues(top = Size.statusRow, bottom = Radius.lg)) {
                Box(Modifier.weight(stageShare).reachBelow(Radius.lg)) {
                    PlaceContent(session, Modifier.fillMaxSize()) { place -> session.screenAt(place).Stage(Modifier.fillMaxSize()) }
                }
            }
            HandsTray(Modifier.weight(1f - stageShare)) {
                Column(Modifier.fillMaxSize()) {
                    HandsContent(session, Modifier.weight(1f).softBottom())
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        val isTight = maxWidth < RoomForThree
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            if (session.place != Place.Setup) Dock(app, Modifier.edgeBar(ScreenEdge.BottomStart))
                            HintRow(session.hints, isTight = isTight)
                        }
                    }
                }
            }
        }
        TitleBar(session.screen.nameplate, Modifier.align(Alignment.TopStart).edgeBar(ScreenEdge.TopStart))
        StatusBar(app.status, Modifier.align(Alignment.TopEnd), short = true)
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
                takeTurns()
            } else {
                val way = session.slide * distance
                (slideInHorizontally(tween(Motion.BASE, easing = Motion.Standard)) { way } + arrive()) togetherWith
                    (slideOutHorizontally(tween(Motion.BASE, easing = Motion.Standard)) { -way } + leave())
            }
        },
        label = "place",
    ) { CursorFollows { content(it) } }
}

@Composable
private fun MenuLayer(session: LoftSession) {
    val spec = session.menu ?: return
    Sheet(
        spec, session.menuClosing,
        onGone = session::onMenuGone,
        onResult = session::finish,
        onDismiss = {
            session.closeMenu()
            session.finish(dev.cordless.loft.core.input.PadResult.Closed)
        },
    )
}

/**
 * What everything rests on: a sheet of fine dots, pearl or near black. Whatever is focused lends its colour
 * to a soft light at the hinge, so two screens read as one place.
 */
@Composable
private fun Backdrop(tint: Color?, hingeBelow: Boolean) {
    val colors = Loft.colors
    val glow by animateColorAsState((tint ?: colors.accent).copy(alpha = Loft.artTint), Motion.enter(), label = "tint")
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val ground = listOf(colors.skyFar, colors.skyNear)
            val base = Brush.verticalGradient(if (hingeBelow) ground else ground.reversed())
            // One dot, repeated by the graphics chip instead of drawn a thousand times.
            val pitch = DotPitch.roundToPx()
            val dot = ImageBitmap(pitch, pitch)
            Canvas(dot).drawCircle(Offset(pitch / 2f, pitch / 2f), DotSize.toPx() / 2, Paint().apply { color = colors.dots })
            val dots = ShaderBrush(ImageShader(dot, TileMode.Repeated, TileMode.Repeated))
            val hinge = Offset(size.width / 2, if (hingeBelow) size.height * 1.15f else size.height * -0.15f)
            onDrawBehind {
                drawRect(base)
                drawRect(dots)
                drawRect(Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), hinge, size.width * 0.72f))
            }
        },
    )
}

private val DotPitch = 11.dp
private val DotSize = 2.4.dp

/** Date, time, Wi-Fi and battery, on one floating bar. */
@Composable
private fun StatusBar(status: DeviceStatus, modifier: Modifier, short: Boolean = false) {
    val colors = Loft.colors
    Row(
        modifier.edgeBar(ScreenEdge.TopEnd).height(Size.bar).padding(start = Space.x4, end = Space.x3),
        Arrangement.spacedBy(Space.x3),
        Alignment.CenterVertically,
    ) {
        if (!short) LoftText(status.date, Loft.type.label, color = colors.textSecondary)
        LoftText(status.time, Loft.type.headline)
        LoftIcon(
            if (status.onWifi) R.drawable.ic_wifi else R.drawable.ic_wifi_off, size = Size.iconSm,
            tint = if (status.onWifi) colors.focusRing else colors.textMuted,
            description = stringResource(if (status.onWifi) R.string.wifi_on else R.string.wifi_none),
        )
        Battery(status)
    }
}

/** What has focus, in words: a name and one fact about it. */
@Composable
private fun TitleBar(plate: Nameplate?, modifier: Modifier) {
    if (plate == null) return
    Row(
        modifier.height(Size.bar).then(plate.onTap?.let { back -> Modifier.onTap { back() } } ?: Modifier).padding(horizontal = Space.x4).widthIn(max = LongestTitle),
        Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
    ) {
        LoftText(plate.name.get(), Loft.type.body, Modifier.weight(1f, fill = false))
        plate.fact?.let { LoftText(it.get(), Loft.type.label, color = Loft.colors.textSecondary) }
    }
}

private val LongestTitle = 232.dp

/** A battery with its number inside. The fill says the same as the number, so colour is never the only sign. */
@Composable
internal fun Battery(status: DeviceStatus, modifier: Modifier = Modifier) {
    val colors = Loft.colors
    val level = status.batteryPercent.coerceIn(0, 100)
    val tone = when {
        status.isCharging -> colors.success
        level <= 10 -> colors.danger
        level <= 20 -> colors.warning
        else -> colors.textSecondary
    }
    val said = stringResource(if (status.isCharging) R.string.battery_charging else R.string.battery_level, level)
    Row(
        modifier.semantics(mergeDescendants = true) { contentDescription = said }.height(BatteryHeight).drawBehind {
            val line = Size.edge.toPx()
            val cap = Space.x1.toPx()
            val body = androidx.compose.ui.geometry.Size(size.width - cap, size.height)
            val corner = CornerRadius(size.height * 0.3f)
            drawRoundRect(tone, size = body, cornerRadius = corner, alpha = 0.16f)
            clipRect(right = body.width * level / 100f) { drawRoundRect(tone, size = body, cornerRadius = corner, alpha = 0.3f) }
            drawRoundRect(
                tone, Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(body.width - line, body.height - line),
                CornerRadius(corner.x - line / 2), Stroke(line),
            )
            drawRoundRect(
                tone, Offset(body.width + line / 2, size.height * 0.32f), androidx.compose.ui.geometry.Size(cap - line, size.height * 0.36f),
                CornerRadius(line),
            )
        }.widthIn(min = BatteryHeight * 1.8f).padding(start = Space.x1, end = Space.x2),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        if (status.isCharging) LoftIcon(R.drawable.ic_bolt, size = Space.x3, tint = tone)
        LoftText(level.toString(), Loft.type.caption, color = colors.textPrimary)
    }
}

private val BatteryHeight = 20.dp

/**
 * The way around Loft: a bar with a model for every place. The one you are in stands on a glazed plate, and
 * the shoulder buttons that switch sit on the corners of the bar as the keys they are.
 */
@Composable
private fun Dock(app: AppContainer, modifier: Modifier = Modifier) {
    val session = app.session
    val colors = Loft.colors
    val at = Place.dock.indexOf(session.dockPlace).coerceAtLeast(0)
    val plateAt = animateFloatAsState(at.toFloat(), Motion.settle(Loft.reduceMotion), label = "dock plate")
    FocusArea(modifier, active = session.dockFocused && !session.menuOpen) {
        Row(
            Modifier.height(Size.dock).padding(horizontal = DockPad).drawBehind {
                val plate = androidx.compose.ui.geometry.Size(DockCell.toPx(), DockPlate.toPx())
                val from = Offset(plateAt.value * plate.width, (size.height - plate.height) / 2)
                val round = CornerRadius(plate.height / 2)
                with(SoftShadow) {
                    softShadow(Rect(from.copy(y = from.y + Space.x1.toPx() / 2), plate), round.x, Space.x2.toPx(), colors.outlineFar, 0.5f)
                }
                drawRoundRect(
                    Brush.linearGradient(listOf(DockNear, DockFar), from, Offset(from.x + plate.width, from.y + plate.height)), from, plate, round,
                )
                val line = Size.edge.toPx()
                drawRoundRect(
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.6f), Color.White.copy(alpha = 0f)), from.y, from.y + plate.height * 0.6f),
                    from + Offset(line / 2, line / 2), androidx.compose.ui.geometry.Size(plate.width - line, plate.height - line), round, style = Stroke(line),
                )
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Place.dock.forEach { place ->
                val here = session.dockPlace == place
                val lit = animateFloatAsState(if (here) 1f else 0f, Motion.base(), label = "dock icon")
                Box(
                    Modifier.size(DockCell, DockPlate).focusTarget(session.dockFocused && here, Radius.full, scale = 1f)
                        .semantics { selected = here }.onTap { session.onDockTap(place) },
                    Alignment.Center,
                ) {
                    val rise = Modifier.size(DockIcon).graphicsLayer { val s = 1f + 0.1f * lit.value; scaleX = s; scaleY = s }
                    Bundled(if (colors.isLight) place.model.onLight else place.model.onDark, rise, description = stringResource(place.label))
                }
            }
        }
        KeyCap(PadButton.L1, Modifier.align(Alignment.TopStart).offset(-Space.x2, -Space.x1 - Size.rim))
        KeyCap(PadButton.R1, Modifier.align(Alignment.TopEnd).offset(Space.x2, -Space.x1 - Size.rim))
    }
}

private val DockCell = 64.dp
private val DockPlate = 42.dp
private val DockPad = 5.dp
private val DockIcon = 38.dp
private val DockNear = Color(0xFF1FA9F2)
private val DockFar = Color(0xFF7A50F0)
