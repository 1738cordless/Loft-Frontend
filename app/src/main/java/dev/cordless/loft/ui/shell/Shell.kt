package dev.cordless.loft.ui.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.display.ScreenRoles
import dev.cordless.loft.core.settings.DockKind
import dev.cordless.loft.core.settings.GlyphStyle
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.ui.components.Bundled
import dev.cordless.loft.ui.components.BundledArt
import dev.cordless.loft.ui.components.Cover
import dev.cordless.loft.ui.components.CursorHost
import dev.cordless.loft.ui.components.Ground
import dev.cordless.loft.ui.components.HintRow
import dev.cordless.loft.ui.components.KeyCap
import dev.cordless.loft.ui.components.LocalCover
import dev.cordless.loft.ui.components.LocalDrift
import dev.cordless.loft.ui.components.LocalDynamicOutline
import dev.cordless.loft.ui.components.LocalGlyphStyle
import dev.cordless.loft.ui.components.LocalPadInUse
import dev.cordless.loft.ui.components.LocalPageEnds
import dev.cordless.loft.ui.components.LocalPressCount
import dev.cordless.loft.ui.components.LocalSettled
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.PageTurn
import dev.cordless.loft.ui.components.ProvideTouch
import dev.cordless.loft.ui.components.ScreenEdge
import dev.cordless.loft.ui.components.Sheet
import dev.cordless.loft.ui.components.SoftShadow
import dev.cordless.loft.ui.components.Uncovered
import dev.cordless.loft.ui.components.edgeBar
import dev.cordless.loft.ui.components.GlassContent
import dev.cordless.loft.ui.components.GlassPage
import dev.cordless.loft.ui.components.GlassWindow
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.tray
import dev.cordless.loft.ui.screens.home.label
import dev.cordless.loft.ui.screens.systems.icon
import dev.cordless.loft.ui.theme.LocalEmptyCells
import dev.cordless.loft.ui.theme.LocalGuidance
import dev.cordless.loft.ui.theme.LocalOutlineWeight
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.LoftTheme
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** What the stage must keep clear of: the status row and, on two screens, the hint row. */
val LocalStageInsets = compositionLocalOf { PaddingValues() }

/** How much further down the display goes on below the stage, when the hands share it. Nothing with a screen each. */
val LocalStageReach = compositionLocalOf { 0.dp }
internal val LocalUpperPanel = compositionLocalOf { true }

private val RoomForThree = 520.dp

/** The shelves Loft always has. */
private val OWN_SHELVES = listOf("androidgames", "androidapps")

internal enum class Pane { Stage, Hands, Both }

/** Picks which half this display draws so the two screens never mirror each other. */
internal fun paneFor(roles: ScreenRoles, displayId: Int): Pane = when {
    !roles.isDual -> Pane.Both
    displayId == roles.stageId -> Pane.Stage
    displayId == roles.handsId -> Pane.Hands
    else -> Pane.Both
}

/** What a display draws, and whether the two have traded places. A page on its way out keeps both as they were. */
internal data class PaneHere(val pane: Pane, val isSwapped: Boolean) {
    /** True on the upper display, whichever half it shows now. Light and letters belong to the device, not to the half. */
    val isUpper get() = pane == Pane.Both || (pane == Pane.Stage) != isSwapped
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
    val games by app.library.index.collectAsState()
    val isHere = app.attention.isActive
    LaunchedEffect(games, paleCards, isHere) {
        // Only the cards there are games for. After a game they are read again, before anything asks for them.
        if (isHere) BundledArt.warm(context, games?.games.orEmpty().mapTo(LinkedHashSet()) { it.systemId } + OWN_SHELVES, paleCards)
    }
    val pane = paneFor(app.roles, displayId)
    val here = PaneHere(pane, isSwapped = settings.screensSwapped && pane != Pane.Both)
    ThemeReveal(recipe, settings.reduceMotion, hingeBelow = here.isUpper) { theme ->
        LoftTheme(settings.reduceMotion, theme) {
            CompositionLocalProvider(LocalDrift provides app.attention.isActive) { Panes(app, settings.glyphs, here, displayId) }
            CompositionLocalProvider(LocalSingleScreen provides !app.roles.isDual) { RestCover(app, pane) }
        }
    }
    if (!app.intro.isOver) {
        LoftTheme(settings.reduceMotion, recipe) {
            IntroCover(app.intro, hingeBelow = here.isUpper, isReady = app.feedback.sounds::isLoaded) { cue, pitch -> app.feedback.beat(cue, pitch) }
        }
    }
}

@Composable
private fun Panes(app: AppContainer, glyphs: GlyphStyle, here: PaneHere, displayId: Int) {
    val session = app.session
    val roles = app.roles
    val cover = remember { Cover() }
    val density = LocalDensity.current
    val prefs by app.settings.state.collectAsState()
    val hintsWidth = remember(prefs.uiHints, prefs.faceHints) { mutableStateOf(0.dp) }
    CompositionLocalProvider(
        LocalCover provides cover,
        LocalSettled provides { true },
        LocalGlyphStyle provides glyphs,
        LocalDynamicOutline provides prefs.dynamicOutline,
        LocalGuidance provides prefs.uiHints,
        LocalEmptyCells provides prefs.showEmptyCells,
        LocalOutlineWeight provides prefs.outlineWeight,
        LocalPadInUse provides app.focus.padInUse,
        LocalPressCount provides session.presses,
        LocalSingleScreen provides !roles.isDual,
    ) {
        ProvideTouch(app.focus::onTouch) {
            Box(Modifier.fillMaxSize().background(Loft.colors.bgBase)) {
                // The ground stays while the two halves trade places over it, so nothing ever flashes.
                GlassWindow(background = {
                    val light = if (!session.menuOpen && app.windows.receivesLight(roles, displayId)) session.screen.appLight else null
                    PageTurn(here.isUpper, over = true) { isUpper -> Uncovered(cover) { Backdrop(light, hingeBelow = isUpper) } }
                }) {
                    val reach = with(LocalDensity.current) { Motion.SwapRise.toPx() }
                    // Each half leaves through the hinge and the other one comes out of it.
                    PageTurn(here, way = { Offset(0f, if (here.isUpper) reach else -reach) }) { pane ->
                        // Never let the outgoing half replace the incoming display list.
                        val active = if (pane == here) GlassContent.current else null
                        CompositionLocalProvider(GlassContent provides active, LocalUpperPanel provides pane.isUpper) {
                            when (pane.pane) {
                                Pane.Stage -> StagePane(app, hasBars = !pane.isSwapped, hintsWidth.value)
                                Pane.Hands -> HandsPane(app, hasBars = pane.isSwapped)
                                Pane.Both -> SinglePane(app)
                            }
                        }
                    }
                    // The clock and the hints belong to the upper screen and stay where they are while the halves change under them.
                    // An open page lies over them, so then the half it is on draws them itself.
                    if (roles.isDual && here.isUpper && session.menu == null) Bars(
                        app, short = false,
                        modifier = Modifier.onSizeChanged { hintsWidth.value = with(density) { it.width.toDp() } },
                        onHands = here.pane == Pane.Hands,
                    )
                    // The tray belongs to a physical window, not to either swapping half.
                    if (session.quickOpen) {
                        if (displayId == app.windows.quickDisplay(roles, prefs.screensSwapped)) {
                            CursorHost(Modifier.fillMaxSize()) {
                                CompositionLocalProvider(LocalBarsHere provides here.isUpper, LocalUpperPanel provides here.isUpper) {
                                    MenuLayer(session)
                                }
                            }
                        } else Box(Modifier.fillMaxSize().onTap { session.closeMenu() })
                        if (here.isUpper) ActionHints(app, onHands = true)
                    }
                }
            }
        }
    }
}

/** The clock and the button hints stay on the upper screen. [hasBars] says whether that is where this half is now. */
@Composable
private fun StagePane(app: AppContainer, hasBars: Boolean, hintsWidth: Dp) {
    val session = app.session
    val explaining = animateFloatAsState(if (session.menuOpen && !session.quickOpen) 1f else 0f,
        Motion.handoff(if (Loft.reduceMotion) Motion.FAST else if (session.menuOpen) Motion.BASE else Motion.EXIT), label = "explain")
    Box(Modifier.fillMaxSize()) {
        val insets = if (hasBars) PaddingValues(top = Size.statusRow, bottom = Size.hintRow) else PaddingValues(vertical = Size.barMargin)
        // An open page fades this one out, and then the ground has to be there behind it.
        val around = LocalSettled.current
        val settled = remember(around) { { around() && explaining.value == 0f } }
        CompositionLocalProvider(LocalStageInsets provides insets, LocalHintsWidth provides hintsWidth, LocalSettled provides settled) {
            PlaceContent(session, Modifier.graphicsLayer { alpha = 1f - explaining.value }) { place ->
                session.screenAt(place).Stage(Modifier.fillMaxSize())
            }
        }
        if (!session.quickOpen) CompositionLocalProvider(LocalHintsWidth provides hintsWidth, LocalSettled provides { false }) { SheetStage(session, explaining::value) }
        if (hasBars && session.menu != null) Bars(app, short = false, onHands = false)
    }
}

@Composable
private fun HandsPane(app: AppContainer, hasBars: Boolean) {
    val session = app.session
    // An open page covers the tray and has a title of its own, so the name over it leaves.
    val titles = animateFloatAsState(if (session.menuOpen) 0f else 1f, Motion.fast(), label = "titles")
    BrowsingSurface(app, hasBars, chrome = {
        if (hasBars && session.menu != null) Bars(app, short = false)
    }) {
        // Lists run on under the hints and end above them.
        val ends = PaddingValues(bottom = if (hasBars) Size.hintRow else 0.dp)
        CompositionLocalProvider(LocalHandsActive provides !session.menuOpen, LocalPageEnds provides ends, LocalBarsHere provides hasBars) {
            PlaceContent(session, Modifier.fillMaxSize()) { place ->
                val screen = session.screenAt(place)
                if (screen.keepsTitleRoom) {
                    screen.Hands(Modifier.fillMaxSize())
                    Box(Modifier.fillMaxWidth().height(Size.titleRoom).graphicsLayer { alpha = titles.value }, if (hasBars) Alignment.CenterStart else Alignment.Center) {
                        TitleBar(screen.handsPlate, Modifier.edgeBar(if (hasBars) ScreenEdge.TopStart else ScreenEdge.TopCenter))
                    }
                } else Column(Modifier.fillMaxSize()) {
                    val plate = screen.handsPlate
                    if (plate == null && hasBars) Spacer(Modifier.height(Size.statusRow))
                    if (plate != null) {
                        val isCentered = place.inDock && !hasBars
                        val edge = if (isCentered) ScreenEdge.TopCenter else ScreenEdge.TopStart
                        Box(Modifier.fillMaxWidth().height(Size.titleRoom).graphicsLayer { alpha = titles.value }, if (isCentered) Alignment.Center else Alignment.CenterStart) {
                            TitleBar(plate, Modifier.edgeBar(edge))
                        }
                    }
                    if (place.inDock) {
                        // A place is a whole page: it lies on the ground itself, from one edge of the screen to the other.
                        screen.Hands(Modifier.weight(1f).fillMaxWidth())
                    } else {
                        HandsTray(Modifier.weight(1f).padding(top = if (plate == null && !hasBars) Size.barMargin else 0.dp)) { screen.Hands(Modifier.fillMaxSize()) }
                    }
                }
            }
        }
    }
}

/** The tray a page outside the dock lies in. It runs on below the edge of the screen. */
@Composable
private fun HandsTray(modifier: Modifier, content: @Composable () -> Unit) =
    Box(modifier.fillMaxWidth().padding(horizontal = Size.barMargin).tray(Radius.lg, open = true).clip(TrayTop)) { content() }

/** Draws [more] below its own place, behind what comes after it there. */
internal fun Modifier.reachBelow(more: Dp) = layout { measurable, constraints ->
    val extra = more.roundToPx()
    val placed = measurable.measure(constraints.copy(minHeight = constraints.minHeight + extra, maxHeight = constraints.maxHeight + extra))
    layout(placed.width, placed.height - extra) { placed.place(0, 0) }
}

private val TrayTop get() = RoundedCornerShape(topStart = Radius.lg, topEnd = Radius.lg)

/** One display: the stage above, the page below it, and the hints along the lower edge. */
@Composable
private fun SinglePane(app: AppContainer) {
    val session = app.session
    BrowsingSurface(app, hasBars = true, chrome = {
        // The stage already names the item; only its fact is needed over the dock pages.
        val plate = session.screen.nameplate?.let { if (session.place.inDock && session.screen.singleStageShare > 0f) it.fact?.let { fact -> Nameplate(fact, onTap = it.onTap) } else it }
        TitleBar(plate, Modifier.align(Alignment.TopStart).edgeBar(ScreenEdge.TopStart))
        Bars(app, short = true)
    }) {
        CompositionLocalProvider(LocalBarsHere provides true) { PlaceContent(session, Modifier.fillMaxSize()) { place ->
            val screen = session.screenAt(place)
            val stageShare = screen.singleStageShare
            if (stageShare == 0f) {
                CompositionLocalProvider(LocalHandsActive provides !session.menuOpen, LocalPageEnds provides PaddingValues(bottom = Size.hintRow)) { screen.Hands(Modifier.fillMaxSize()) }
            } else BoxWithConstraints(Modifier.fillMaxSize()) {
                val reach = (maxHeight * (1f - stageShare) - Radius.lg).coerceAtLeast(0.dp)
                Column(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalStageInsets provides PaddingValues(top = Size.statusRow, bottom = Radius.lg), LocalStageReach provides reach) {
                        Box(Modifier.weight(stageShare).reachBelow(Radius.lg)) { screen.Stage(Modifier.fillMaxSize()) }
                    }
                    CompositionLocalProvider(LocalHandsActive provides !session.menuOpen, LocalPageEnds provides PaddingValues(bottom = Size.hintRow)) {
                        val hands = Modifier.weight(1f - stageShare)
                        if (place.inDock) screen.Hands(hands.fillMaxWidth())
                        else HandsTray(hands) { screen.Hands(Modifier.fillMaxSize()) }
                    }
                }
            }
        } }
    }
}

/** The clock and the hints over a page with things to choose. */
@Composable
private fun BoxScope.Bars(app: AppContainer, short: Boolean, modifier: Modifier = Modifier, onHands: Boolean = true) {
    StatusStrip(app.status, Modifier.align(Alignment.TopEnd), short)
    if (!app.session.quickOpen && (!onHands || app.session.menu == null)) ActionHints(app, onHands, modifier)
}

@Composable
private fun BoxScope.ActionHints(app: AppContainer, onHands: Boolean, modifier: Modifier = Modifier) {
    val session = app.session
    val prefs by app.settings.state.collectAsState()
    val actions = when {
        prefs.uiHints -> session.hints
        prefs.faceHints -> session.hints.filter { it.button in PadButton.A..PadButton.Y }
        else -> return
    }
    // The bar of places comes up where the hints are, so they step aside for it.
    val shown = animateFloatAsState(if (onHands && session.place.inDock && session.dockShown && !session.menuOpen) 0f else 1f, Motion.fast(), label = "hints")
    BoxWithConstraints(Modifier.align(Alignment.BottomEnd).graphicsLayer { alpha = shown.value }) { HintRow(actions, modifier, isTight = maxWidth < RoomForThree) }
}

/** Both screens change place with the same slide, so the device moves as one surface. */
@Composable
private fun PlaceContent(session: LoftSession, modifier: Modifier = Modifier, content: @Composable (Place) -> Unit) {
    val distance = with(LocalDensity.current) { Motion.TabSlide.toPx() }
    GlassPage { capture ->
        PageTurn(session.place, capture.then(modifier), way = { Offset(session.slide * distance, 0f) }, content = content)
    }
}

@Composable
private fun MenuLayer(session: LoftSession) {
    val spec = session.menu ?: return
    CompositionLocalProvider(LocalSettled provides { false }) { Sheet(
        spec, session.menuClosing,
        onGone = session::onMenuGone,
        onResult = session::finish,
        onSettings = { session.finish(session.settingsFromMenu()) }.takeIf { session.offersSettings },
        onDismiss = {
            session.closeMenu()
            session.finish(dev.cordless.loft.core.input.PadResult.Closed)
        },
    ) }
}

/**
 * What everything rests on: a sheet of fine dots, pearl or near black. Whatever is focused lends its colour
 * to a soft light at the hinge, so two screens read as one place.
 */
@Composable
private fun Backdrop(tint: Color?, hingeBelow: Boolean) {
    val colors = Loft.colors
    val light = tint?.takeIf { colors.icons == IconKind.Colour }?.copy(alpha = Loft.artTint) ?: Color.Transparent
    val glow by animateColorAsState(light, Motion.enter(), label = "tint")
    Box(Modifier.fillMaxSize()) {
        Ground(isTop = hingeBelow)
        Box(
            Modifier.fillMaxSize().drawBehind {
                if (glow.alpha <= 0f) return@drawBehind
                val hinge = Offset(size.width / 2, if (hingeBelow) size.height * 1.15f else size.height * -0.15f)
                drawRect(Brush.radialGradient(listOf(glow, glow.copy(alpha = 0f)), hinge, size.width * 0.72f))
            },
        )
    }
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

private val LongestTitle = 320.dp

/** The sheet owns focus until its last frame, not just until Back was pressed. */
@Composable
private fun BrowsingSurface(
    app: AppContainer,
    hasBars: Boolean,
    chrome: @Composable BoxScope.() -> Unit,
    page: @Composable BoxScope.() -> Unit,
) = Box(Modifier.fillMaxSize()) {
    val session = app.session
    val browsing = session.menu == null
    val isThere = session.place.inDock && browsing
    val up = animateFloatAsState(
        if (isThere && session.dockShown) 1f else 0f, if (session.dockShown) Motion.settle(Loft.reduceMotion) else Motion.base(), label = "dock",
    )
    val isGone by remember(up) { derivedStateOf { up.value <= 0f } }
    var measured by remember { mutableStateOf(IntSize.Zero) }
    fun shift(height: Float) = (1f - up.value) * height * 1.2f
    CursorHost(Modifier.fillMaxSize(), active = browsing, obstacle = {
        if (up.value <= 0f || measured == IntSize.Zero) null else {
            val left = (size.width - measured.width) / 2f
            val bottom = size.height + shift(measured.height.toFloat())
            Rect(left, bottom - measured.height, left + measured.width, bottom)
        }
    }, content = page)
    chrome()
    if (!isGone || session.dockShown) {
        Dock(
            session.dockPlace,
            Modifier.align(Alignment.BottomCenter).onSizeChanged { measured = it }.graphicsLayer {
                translationY = shift(size.height)
                alpha = (up.value * 3f).coerceIn(0f, 1f)
            }.edgeBar(ScreenEdge.BottomCenter),
            session::onDockTap,
        )
    }
    if (!browsing && !session.quickOpen) {
        CursorHost(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalBarsHere provides hasBars) { MenuLayer(session) }
        }
        // The sheet reserves this strip. Dim the old page, not the sheet's own shortcuts.
        if (hasBars) ActionHints(app, onHands = true)
    }
}

/**
 * The way around Loft: a bar with a model for every place. The one you are in stands on a glazed plate, and
 * the shoulder buttons that switch sit on the corners of the bar as the keys they are.
 */
@Composable
internal fun Dock(selectedPlace: Place, modifier: Modifier, onPick: ((Place) -> Unit)? = null) {
    val colors = Loft.colors
    val glass = colors.kind.transmitsLight
    val at = Place.dock.indexOf(selectedPlace).coerceAtLeast(0)
    val isFlat = Loft.recipe.dock == DockKind.Marks
    val plateAt = animateFloatAsState(at.toFloat(), Motion.settle(Loft.reduceMotion), label = "dock plate")
    Box(modifier) {
        Row(
            Modifier.height(Size.dock).padding(horizontal = DockPad).drawBehind {
                val plate = androidx.compose.ui.geometry.Size(DockCell.toPx(), DockPlate.toPx())
                val from = Offset(plateAt.value * plate.width, (size.height - plate.height) / 2)
                val round = CornerRadius(Radius.bar.toPx().coerceAtMost(plate.height / 2))
                with(SoftShadow) {
                    softShadow(Rect(from.copy(y = from.y + Space.x1.toPx() / 2), plate), round.x, Space.x2.toPx(), colors.outlineFar, if (glass) 0.18f else 0.5f)
                }
                drawRoundRect(
                    Brush.linearGradient(listOf(colors.solidNear, colors.solidFar), from, Offset(from.x + plate.width, from.y + plate.height)), from, plate, round,
                    alpha = if (glass && !isFlat) 0.74f else 1f,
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
                val here = selectedPlace == place
                val target = if (onPick == null) Modifier else Modifier.semantics { selected = here }.onTap { onPick(place) }
                val lit = animateFloatAsState(if (here) 1f else 0f, Motion.base(), label = "dock icon")
                Box(
                    Modifier.size(DockCell, DockPlate).then(target),
                    Alignment.Center,
                ) {
                    val rise = Modifier.size(DockIcon).graphicsLayer { val s = 1f + 0.1f * lit.value; scaleX = s; scaleY = s }
                    if (isFlat) {
                        LoftIcon(place.icon, rise.padding(Space.x1), DockIcon - Space.x2, lerp(colors.textPrimary, colors.onSolid, lit.value), stringResource(place.label))
                    } else {
                        Bundled(if (colors.isLight) place.model.onLight else place.model.onDark, rise, description = stringResource(place.label))
                    }
                }
            }
        }
        if (LocalGuidance.current) KeyCap(PadButton.L1, Modifier.align(Alignment.TopStart).offset(-Space.x2, -Space.x1 - Size.rim))
        if (LocalGuidance.current) KeyCap(PadButton.R1, Modifier.align(Alignment.TopEnd).offset(Space.x2, -Space.x1 - Size.rim))
    }
}

private val DockCell = 64.dp
private val DockPlate = 42.dp
private val DockPad = 5.dp
private val DockIcon = 38.dp
