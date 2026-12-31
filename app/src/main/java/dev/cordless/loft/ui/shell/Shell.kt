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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.device.DeviceStatus
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.ui.components.CursorFollows
import dev.cordless.loft.ui.components.CursorHost
import dev.cordless.loft.ui.components.FocusArea
import dev.cordless.loft.ui.components.HintRow
import dev.cordless.loft.ui.components.LocalGlyphStyle
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LocalPressCount
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.ProvideTouch
import dev.cordless.loft.ui.components.ScreenEdge
import dev.cordless.loft.ui.components.Sheet
import dev.cordless.loft.ui.components.TakeTurns
import dev.cordless.loft.ui.components.arrive
import dev.cordless.loft.ui.components.edgeBar
import dev.cordless.loft.ui.components.focusTarget
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.leave
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.softBottom
import dev.cordless.loft.ui.components.takeTurns
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftTheme
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import dev.cordless.loft.ui.theme.SystemHues
import kotlin.math.ceil
import kotlin.math.hypot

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
    Box(Modifier.fillMaxSize()) {
        Backdrop(session.screen.tint, hingeBelow = true)
        CompositionLocalProvider(LocalStageInsets provides PaddingValues(top = Size.statusRow, bottom = Size.hintRow)) {
            PlaceContent(session, Modifier.graphicsLayer { alpha = (1f - explaining.value * 2).coerceAtLeast(0f) }) { place ->
                session.screenAt(place).Stage(Modifier.fillMaxSize())
            }
        }
        SheetStage(session, explaining)
        StatusBar(app.status, Modifier.align(Alignment.TopEnd), Size.marginStage)
        HintRow(session.hints, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun HandsPane(app: AppContainer) {
    val session = app.session
    CursorHost(Modifier.fillMaxSize()) {
        Backdrop(session.screen.tint, hingeBelow = false)
        Column(Modifier.fillMaxSize()) {
            HandsContent(session, Modifier.weight(1f))
            if (session.place != Place.Setup) Dock(app, Modifier.align(Alignment.CenterHorizontally))
        }
        MenuLayer(session)
    }
}

/** One display: the stage above, the hands below, the dock and hints along the bottom edge. */
@Composable
private fun SinglePane(app: AppContainer) {
    val session = app.session
    val stageShare = session.screen.singleStageShare
    CursorHost(Modifier.fillMaxSize()) {
        Backdrop(session.screen.tint, hingeBelow = true)
        Column(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalStageInsets provides PaddingValues(top = Size.statusRow)) {
                PlaceContent(session, Modifier.weight(stageShare)) { place -> session.screenAt(place).Stage(Modifier.fillMaxSize()) }
            }
            HandsContent(session, Modifier.weight(1f - stageShare).softBottom())
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val isTight = maxWidth < RoomForThree
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
                    if (session.place != Place.Setup) Dock(app, edge = ScreenEdge.BottomStart)
                    HintRow(session.hints, isTight = isTight, margin = Size.marginHands)
                }
            }
        }
        StatusBar(app.status, Modifier.align(Alignment.TopEnd), Size.marginHands, short = true)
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

/** While a page is open on the hands, the stage shows what it is about and says what the focused row does. */
@Composable
private fun SheetStage(session: LoftSession, shown: State<Float>) {
    val spec = session.menu ?: return
    val face = spec.faceNow()
    val row = spec.list.focused
    Column(
        Modifier
            .fillMaxSize()
            // It waits for the page behind to be gone, so two texts never cross.
            .graphicsLayer { alpha = (shown.value * 2 - 1).coerceAtLeast(0f) }
            .padding(horizontal = Size.marginStage)
            .padding(top = Size.statusRow, bottom = Size.hintRow),
        Arrangement.spacedBy(Space.x3, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        face.poster?.let { poster -> Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { poster(row?.id) } }
        TakeTurns(row, alignment = Alignment.TopCenter, contentKey = { it?.id }) { said ->
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x1), Alignment.CenterHorizontally) {
                LoftText(said?.label?.get().orEmpty(), Loft.type.title)
                LoftText(
                    said?.about?.get().orEmpty(), Loft.type.body, Modifier.widthIn(max = 460.dp),
                    Loft.colors.textSecondary, maxLines = 3, align = TextAlign.Center,
                )
            }
        }
    }
}

/**
 * What everything rests on: pearl, or near black, with large faint boxes turned a little, like crates
 * stacked under a roof. Whatever is focused lends its colour to a soft light at the hinge, so two screens
 * read as one place.
 */
@Composable
private fun Backdrop(tint: Color?, hingeBelow: Boolean) {
    val colors = Loft.colors
    val glow by animateColorAsState((tint ?: colors.accent).copy(alpha = Loft.artTint), Motion.enter(), label = "tint")
    Box(
        Modifier.fillMaxSize().drawWithCache {
            val ground = listOf(colors.skyFar, colors.skyNear)
            val base = Brush.verticalGradient(if (hingeBelow) ground else ground.reversed())
            val box = CrateSize.toPx()
            val pitch = box + CrateGap.toPx()
            val corner = CornerRadius(Radius.lg.toPx())
            val reach = hypot(size.width, size.height) / 2
            val middle = Offset(size.width / 2, size.height / 2)
            val crates = buildList {
                val count = ceil(reach / pitch).toInt()
                for (row in -count..count) for (column in -count..count) {
                    val shift = if (row % 2 == 0) 0f else pitch / 2
                    add(Offset(middle.x + column * pitch + shift, middle.y + row * pitch))
                }
            }
            val hinge = Offset(size.width / 2, if (hingeBelow) size.height * 1.15f else size.height * -0.15f)
            onDrawBehind {
                drawRect(base)
                rotate(CRATE_TURN) {
                    crates.forEach { drawRoundRect(colors.dots, it, androidx.compose.ui.geometry.Size(box, box), corner, alpha = CRATE_ALPHA) }
                }
                drawRect(Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), hinge, size.width * 0.72f))
            }
        },
    )
}

internal val CrateSize = 128.dp
internal val CrateGap = 20.dp
internal const val CRATE_TURN = -14f
private const val CRATE_ALPHA = 0.24f

/** Date, time, Wi-Fi and battery, on a bar that grows out of the top corner. */
@Composable
private fun StatusBar(status: DeviceStatus, modifier: Modifier, margin: Dp, short: Boolean = false) {
    val colors = Loft.colors
    Row(
        modifier.edgeBar(ScreenEdge.TopEnd).height(Size.statusRow).padding(start = Space.x4, end = margin),
        Arrangement.spacedBy(Space.x3),
        Alignment.CenterVertically,
    ) {
        if (!short) LoftText(status.date, Loft.type.label, color = colors.textSecondary)
        LoftText(status.time, Loft.type.body)
        LoftIcon(
            if (status.onWifi) R.drawable.ic_wifi else R.drawable.ic_wifi_off, size = Size.iconSm,
            tint = if (status.onWifi) colors.focusRing else colors.textMuted,
            description = stringResource(if (status.onWifi) R.string.wifi_on else R.string.wifi_none),
        )
        Battery(status)
    }
}

/** A battery with its number inside. The fill says the same as the number, so colour is never the only sign. */
@Composable
fun Battery(status: DeviceStatus, modifier: Modifier = Modifier) {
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

/** Grows out of the lower edge. The place you are in is a solid block in its own colour. */
@Composable
private fun Dock(app: AppContainer, modifier: Modifier = Modifier, edge: ScreenEdge = ScreenEdge.BottomCenter) {
    val session = app.session
    val at = Place.dock.indexOf(session.dockPlace).coerceAtLeast(0)
    val plateAt = animateFloatAsState(at.toFloat(), Motion.settle(Loft.reduceMotion), label = "dock plate")
    val plateHue = animateColorAsState(SystemHues[DockHues[at % DockHues.size]], Motion.base(), label = "dock hue")
    FocusArea(modifier, active = session.dockFocused && !session.menuOpen) {
        Row(
            Modifier.edgeBar(edge).height(Size.dock).padding(horizontal = Space.x3).drawBehind {
                // One block slides along under the icons.
                val side = DockButton.toPx()
                val step = Size.touch.toPx() + Space.x2.toPx()
                val left = plateAt.value * step + (Size.touch.toPx() - side) / 2
                val box = androidx.compose.ui.geometry.Size(side, side)
                val corner = CornerRadius(Radius.md.toPx())
                val top = (size.height - side) / 2
                drawRoundRect(lerp(plateHue.value, Color.Black, 0.25f), Offset(left, top + Size.lip.toPx() * 2), box, corner)
                drawRoundRect(plateHue.value, Offset(left, top), box, corner)
            },
            Arrangement.spacedBy(Space.x2), Alignment.CenterVertically,
        ) {
            Place.dock.forEachIndexed { index, place ->
                val here = session.dockPlace == place
                val hue = SystemHues[DockHues[index % DockHues.size]]
                val tint by animateColorAsState(if (here) Color.White else Loft.colors.ringFor(hue), Motion.base(), label = "dock icon")
                Box(
                    Modifier.size(Size.touch, Size.dock).onTap { session.onDockTap(place) },
                    Alignment.Center,
                ) {
                    Box(
                        Modifier.size(DockButton).focusTarget(session.dockFocused && here, Radius.md, scale = 1f),
                        Alignment.Center,
                    ) { LoftIcon(place.icon, size = DockIcon, tint = tint, description = stringResource(place.label)) }
                }
            }
        }
    }
}

private val DockButton = 42.dp
private val DockIcon = 26.dp

/** Places in the dock take these from the eight hues. */
private val DockHues = listOf(0, 4, 2)
