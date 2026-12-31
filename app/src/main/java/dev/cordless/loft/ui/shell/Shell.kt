package dev.cordless.loft.ui.shell

import dev.cordless.loft.ui.components.LocalDrift
import dev.cordless.loft.ui.components.get
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.device.DeviceStatus
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.settings.DockKind
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.components.Bundled
import dev.cordless.loft.ui.components.BundledArt
import dev.cordless.loft.ui.components.CursorFollows
import dev.cordless.loft.ui.components.CursorHost
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.Ground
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
import dev.cordless.loft.ui.components.leave
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.softBottom
import dev.cordless.loft.ui.components.takeTurns
import dev.cordless.loft.ui.components.tray
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.systems.icon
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
    val recipe = remember(settings.theme, settings.nightTheme, settings.isNight, settings.themes) { settings.recipe }
    LoftTheme(settings.reduceMotion, recipe) {
        if (!app.isReady) {
            // The colour of the window and of the intro, so nothing flashes before the first picture.
            Box(Modifier.fillMaxSize().background(colorResource(R.color.loft_window)))
        }
    }
    if (!app.isReady) return
    val context = LocalContext.current
    val paleCards = Loft.colors.paleCards
    LaunchedEffect(app, paleCards) { BundledArt.warm(context, app.library.systems.map { it.id }, paleCards) }
    val pane = paneFor(app.roles, displayId)
    ThemeReveal(recipe, settings.reduceMotion, hingeBelow = pane != Pane.Hands) { theme ->
        LoftTheme(settings.reduceMotion, theme) {
            CompositionLocalProvider(LocalDrift provides app.attention.isActive) { Panes(app, settings.glyphs, pane) }
            CompositionLocalProvider(LocalSingleScreen provides !app.roles.isDual) { RestCover(app, pane) }
        }
    }
    if (!app.intro.isOver) {
        LoftTheme(settings.reduceMotion, recipe) {
            IntroCover(app.intro, hingeBelow = pane != Pane.Hands, isReady = app.feedback.sounds::isLoaded) { cue, pitch -> app.feedback.beat(cue, pitch) }
        }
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
            HandsTray(session.screen.hasTray, Modifier.weight(1f).padding(top = if (session.place == Place.Setup) Size.barMargin else 0.dp)) {
                HandsContent(session, Modifier.fillMaxSize())
            }
        }
        MenuLayer(session)
    }
}

/** The tray everything on the hands lies in. It runs on below the edge of the screen. */
@Composable
private fun HandsTray(shown: Boolean, modifier: Modifier, content: @Composable () -> Unit) {
    val there = animateFloatAsState(if (shown) 1f else 0f, Motion.base(), label = "tray")
    // Without the tray, what lies on the ground runs from one edge of the screen to the other.
    val margin = animateDpAsState(if (shown) Size.barMargin else 0.dp, Motion.base(), label = "tray margin")
    Box(modifier.fillMaxWidth().padding(horizontal = margin.value).tray(Radius.lg, open = true, strength = there::value).clip(if (shown) TrayTop else RectangleShape)) { content() }
}

/** Draws [more] below its own place, behind what comes after it there. */
private fun Modifier.reachBelow(more: Dp) = layout { measurable, constraints ->
    val extra = more.roundToPx()
    val placed = measurable.measure(constraints.copy(minHeight = constraints.minHeight + extra, maxHeight = constraints.maxHeight + extra))
    layout(placed.width, placed.height - extra) { placed.place(0, 0) }
}

private val TrayTop get() = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg)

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
            HandsTray(session.screen.hasTray, Modifier.weight(1f - stageShare)) {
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
        // The stage right below already says the name in the places of the dock, so only the fact is left to say.
        val plate = session.screen.nameplate?.let { if (session.place.inDock) it.fact?.let { fact -> Nameplate(fact, onTap = it.onTap) } else it }
        TitleBar(plate, Modifier.align(Alignment.TopStart).edgeBar(ScreenEdge.TopStart))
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
    val glow by animateColorAsState((tint?.takeIf { colors.icons == IconKind.Colour } ?: colors.accent).copy(alpha = Loft.artTint), Motion.enter(), label = "tint")
    Box(Modifier.fillMaxSize()) {
        Ground(isTop = hingeBelow)
        Box(
            Modifier.fillMaxSize().drawBehind {
                val hinge = Offset(size.width / 2, if (hingeBelow) size.height * 1.15f else size.height * -0.15f)
                drawRect(Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), hinge, size.width * 0.72f))
            },
        )
    }
}

/** Date, time, Wi-Fi and battery, on one floating bar. */
@Composable
private fun StatusBar(status: DeviceStatus, modifier: Modifier, short: Boolean = false) {
    val colors = Loft.colors
    val recipe = Loft.recipe
    val level = status.batteryPercent.coerceIn(0, 100)
    Row(
        modifier.edgeBar(ScreenEdge.TopEnd).height(Size.bar).padding(start = Space.x4 + Space.x1, end = Space.x4),
        Arrangement.spacedBy(Space.x3),
        Alignment.CenterVertically,
    ) {
        if (!short && recipe.showsDate) {
            LoftText(status.date, Loft.type.label, color = colors.textSecondary)
            Divider()
        }
        LoftText(status.time, Loft.type.headline)
        Divider()
        WifiIcon(status.wifiSignal, stringResource(if (status.wifiSignal > 0) R.string.wifi_on else R.string.wifi_none))
        Row(horizontalArrangement = Arrangement.spacedBy(Size.dot), verticalAlignment = Alignment.CenterVertically) {
            BatteryIcon(level, status.isCharging, stringResource(if (status.isCharging) R.string.battery_charging else R.string.battery_level, level))
            if (recipe.showsPercent) LoftText(stringResource(R.string.home_percent, level), Loft.type.label)
        }
    }
}

@Composable
private fun Divider() {
    val line = Loft.colors.line
    Box(Modifier.size(Size.edge, Space.x4).drawBehind { drawRoundRect(line, cornerRadius = CornerRadius(size.width / 2)) })
}

/** What has focus, in words: a name and one fact about it. The fact gives way before the name is cut short. */
@Composable
private fun TitleBar(plate: Nameplate?, modifier: Modifier) {
    if (plate == null) return
    Layout(
        {
            LoftText(plate.name.get(), Loft.type.body)
            plate.fact?.let { LoftText(it.get(), Loft.type.label, color = Loft.colors.textSecondary) }
        },
        modifier.height(Size.bar).then(plate.onTap?.let { back -> Modifier.onTap { back() } } ?: Modifier).padding(horizontal = Space.x4).widthIn(max = LongestTitle),
    ) { texts, room ->
        val loose = room.copy(minWidth = 0, minHeight = 0)
        val gap = Space.x2.roundToPx()
        val fits = texts.sumOf { it.maxIntrinsicWidth(room.maxHeight) } + gap * (texts.size - 1) <= room.maxWidth
        val placed = (if (fits) texts else texts.take(1)).map { it.measure(loose) }
        val wide = placed.sumOf { it.width } + gap * (placed.size - 1)
        layout(wide.coerceIn(room.minWidth, room.maxWidth), room.maxHeight) {
            var x = 0
            placed.forEach {
                it.placeRelative(x, (room.maxHeight - it.height) / 2)
                x += it.width + gap
            }
        }
    }
}

private val LongestTitle = 232.dp

/**
 * The way around Loft: a bar with a model for every place. The one you are in stands on a glazed plate, and
 * the shoulder buttons that switch sit on the corners of the bar as the keys they are.
 */
@Composable
private fun Dock(app: AppContainer, modifier: Modifier = Modifier) {
    val session = app.session
    val colors = Loft.colors
    val at = Place.dock.indexOf(session.dockPlace).coerceAtLeast(0)
    val isFlat = Loft.recipe.dock == DockKind.Marks
    val plateAt = animateFloatAsState(at.toFloat(), Motion.settle(Loft.reduceMotion), label = "dock plate")
    FocusArea(modifier, active = session.dockFocused && !session.menuOpen) {
        Row(
            Modifier.height(Size.dock).padding(horizontal = DockPad).drawBehind {
                val plate = androidx.compose.ui.geometry.Size(DockCell.toPx(), DockPlate.toPx())
                val from = Offset(plateAt.value * plate.width, (size.height - plate.height) / 2)
                val round = CornerRadius(Radius.bar.toPx().coerceAtMost(plate.height / 2))
                with(SoftShadow) {
                    softShadow(Rect(from.copy(y = from.y + Space.x1.toPx() / 2), plate), round.x, Space.x2.toPx(), colors.outlineFar, 0.5f)
                }
                drawRoundRect(
                    Brush.linearGradient(listOf(colors.solidNear, colors.solidFar), from, Offset(from.x + plate.width, from.y + plate.height)), from, plate, round,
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
                    if (isFlat) {
                        LoftIcon(place.icon, rise.padding(Space.x1), DockIcon - Space.x2, lerp(colors.textPrimary, Color.White, lit.value), stringResource(place.label))
                    } else {
                        Bundled(if (colors.isLight) place.model.onLight else place.model.onDark, rise, description = stringResource(place.label))
                    }
                }
            }
        }
        if (!session.screen.turnsPages) {
            KeyCap(PadButton.L1, Modifier.align(Alignment.TopStart).offset(-Space.x2, -Space.x1 - Size.rim))
            KeyCap(PadButton.R1, Modifier.align(Alignment.TopEnd).offset(Space.x2, -Space.x1 - Size.rim))
        }
    }
}

private val DockCell = 64.dp
private val DockPlate = 42.dp
private val DockPad = 5.dp
private val DockIcon = 38.dp
