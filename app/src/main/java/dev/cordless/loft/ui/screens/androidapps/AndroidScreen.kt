package dev.cordless.loft.ui.screens.androidapps

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.AppLauncher
import dev.cordless.loft.core.launch.InstalledApp
import dev.cordless.loft.core.launch.LaunchDecision
import dev.cordless.loft.core.launch.LaunchOutcome
import dev.cordless.loft.core.launch.LaunchScreen
import dev.cordless.loft.core.launch.decideAppLaunch
import dev.cordless.loft.core.launch.resolveLaunchDisplayId
import dev.cordless.loft.ui.components.uninstallRow
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.Scene
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.startPage
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.LaunchChooser
import dev.cordless.loft.ui.screens.home.LaunchScreenPoster
import dev.cordless.loft.ui.screens.home.PictureInBox
import dev.cordless.loft.ui.screens.home.widgets.AppIcon
import dev.cordless.loft.ui.screens.home.widgets.StageArea
import dev.cordless.loft.ui.screens.home.widgets.screenRow
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.shell.Nameplate
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun MenuSpec.acceptsQuickInput(current: MenuSpec?, open: Boolean, launching: Boolean, action: PadAction) =
    current === this && open && (!launching || action == PadAction.Back)

class AndroidScreen(private val app: AppContainer) : LoftScreen {
    private val apps = app.installedApps
    private val launcher = AppLauncher(app)
    private val choices = app.library.appChoices
    private var ready by mutableStateOf(false)
    private var group by mutableStateOf(AppGroup.Apps)
    private var onTabs by mutableStateOf(false)
    private val cursors = mutableStateMapOf<AppGroup, AppCursor>()
    private var columns = 1
    private var launching by mutableStateOf(false)
    private var failure by mutableStateOf<Int?>(null)

    init {
        app.main.launch {
            choices.awaitLoaded()
            ready = true
        }
    }

    private val groups by derivedStateOf {
        if (!ready) null else apps.all?.let { choices.value.group(it, app.library.emulatorPackages) }
    }
    private val items get() = groups?.get(group).orEmpty()
    private val index by derivedStateOf { (cursors[group] ?: AppCursor()).index(items) }
    private val loading get() = groups == null

    /** An empty category has nothing to hold the outline, so its tab does. */
    private val atTabs get() = onTabs || (!loading && items.isEmpty())
    private val selected get() = if (atTabs) null else items.getOrNull(index)
    override val openHoldTarget get() = selected?.let { "android:${it.key}" }
    override val mayGoFast get() = !atTabs
    override val appLight get() = selected?.let { apps.tintOf(it.ref) }
    override val tint get() = appLight ?: group.hue

    /** The apps themselves are the page, with one display too. What has focus is named in the corner there. */
    override val singleStageShare get() = 0f
    override val handsPlate: Nameplate? get() = null
    override val nameplate get() = Nameplate(selected?.let { text(it.ref.label) } ?: text(R.string.place_android), failure?.let { text(it) })
    override val hints: List<Hint>
        get() = buildList {
            if (selected != null || items.isNotEmpty()) {
                add(Hint(PadButton.A, text(R.string.hint_open)) { app.focus.press(PadAction.Open) })
            }
            if (selected != null) {
                add(Hint(PadButton.Y, text(R.string.android_options)) { app.focus.press(PadAction.Options) })
                add(Hint(PadButton.Select, text(R.string.hint_customize)) { app.focus.press(PadAction.Sort) })
            }
            add(Hint(PadButton.B, text(R.string.hint_back)) { app.focus.press(PadAction.Back) })
        }

    override fun onLeave() {
        onTabs = false
        failure = null
    }

    override fun onPad(event: PadEvent): PadResult {
        val action = event.action
        if (action.isDirection) return if (atTabs) moveOnTabs(action) else moveOnGrid(action)
        if (event.isRepeat) return PadResult.Quiet
        return when (action) {
            // L and R belong to the places, so the kinds of apps are turned with the two below them.
            PadAction.PrevPage -> if (stepGroup(-1)) PadResult.TabChanged else PadResult.Edge
            PadAction.NextPage -> if (stepGroup(1)) PadResult.TabChanged else PadResult.Edge
            PadAction.Open -> when {
                atTabs -> moveOnTabs(PadAction.Down)
                event.isHold -> app.session.openDetails()
                else -> selected?.let(::launch) ?: PadResult.Quiet
            }
            PadAction.Options, PadAction.Sort -> if (launching) PadResult.Quiet else app.session.openDetails()
            else -> PadResult.Ignored
        }
    }

    private fun moveOnGrid(action: PadAction): PadResult {
        val next = gridStep(index, items.size, columns, action)
        failure = null
        when {
            next != null -> rememberSlot(next)
            action == PadAction.Up && index >= 0 -> onTabs = true
            else -> return PadResult.Edge
        }
        return PadResult.Moved
    }

    private fun moveOnTabs(action: PadAction): PadResult = when (action) {
        PadAction.Left, PadAction.Right -> {
            onTabs = true
            if (stepGroup(if (action == PadAction.Left) -1 else 1)) PadResult.TabChanged else PadResult.Edge
        }
        PadAction.Down -> if (items.isEmpty()) PadResult.Edge else {
            onTabs = false
            PadResult.Moved
        }
        else -> PadResult.Edge
    }

    private fun stepGroup(by: Int): Boolean = AppGroup.entries.getOrNull(group.ordinal + by)?.let(::show) == true

    private fun show(target: AppGroup): Boolean {
        if (group == target) return false
        group = target
        failure = null
        return true
    }

    private fun rememberSlot(slot: Int) {
        val item = items.getOrNull(slot) ?: return
        cursors[group] = AppCursor(item.key, slot)
    }

    private fun tap(action: PadAction) {
        app.session.onPad(PadEvent(action))
    }

    private fun touchItem(item: InstalledApp, options: Boolean) {
        val slot = items.indexOfFirst { it.key == item.key }
        if (slot < 0) return
        onTabs = false
        rememberSlot(slot)
        tap(if (options) PadAction.Options else PadAction.Open)
    }

    private fun edit(item: InstalledApp, change: (AppChoice) -> AppChoice) {
        choices.update { it.edit(item.key, change) }
        // Follow the component when it moves, including when Automatic restores its category.
        group = choices.value[item.key].group ?: item.detectedGroup(app.library.emulatorPackages)
        rememberSlot(items.indexOfFirst { it.key == item.key })
        failure = null
    }

    private fun face(item: InstalledApp, asking: Boolean = false): SheetFace {
        val hue = apps.tintOf(item.ref) ?: group.hue
        return SheetFace(
            text(item.title), if (asking) text(R.string.launch_ask_kicker) else text(group.label), hue,
            art = { size -> AppIcon(apps, item.ref, size) },
            // The same stage the app had while it was only in focus, so opening its page moves nothing.
            fillsStage = !asking,
            poster = { row ->
                when {
                    asking -> LaunchScreenPoster { size -> AppIcon(apps, item.ref, size) }
                    row == "screen" -> {
                        Scene(hue, band = false)
                        StageArea { LaunchScreenPoster { size -> AppIcon(apps, item.ref, size) } }
                    }
                    else -> AndroidStage(AndroidSubject.App(item, null), apps, false, Modifier.fillMaxSize())
                }
            },
        )
    }

    override fun subject(): SheetFace = selected?.let { face(it) }.startPage(text(R.string.start_android_apps))

    override fun subjectRows(): List<RowItem> {
        val item = selected ?: return emptyList()
        return listOf(
            RowItem.Header("tab android", text(R.string.start_android_apps), R.drawable.ic_app, isTab = true),
            RowItem.Action("launch", text(R.string.hint_open), icon = R.drawable.ic_play, isFeature = true) {
                app.session.closeMenu()
                launch(item)
            },
            RowItem.Action("customize", text(R.string.hint_customize), text(R.string.start_customize_about), R.drawable.ic_rename, hue = BoxHues.Look) { app.session.openDetails() },
            pinRow(item),
        )
    }

    private fun pinRow(item: InstalledApp) = RowItem.Action("pin", text(R.string.pin_home), text(R.string.pin_about), R.drawable.ic_pin) {
        app.session.pinApp(item.ref, choices.value[item.key].screen)
    }

    override fun details(): MenuSpec? {
        val item = selected ?: return null
        return MenuSpec(face = { face(item) }) {
            val choice = choices.value[item.key]
            val detected = item.detectedGroup(app.library.emulatorPackages)
            buildList {
                add(RowItem.Action("launch", text(R.string.hint_open), icon = R.drawable.ic_play, isFeature = true, art = { PictureInBox { AppIcon(apps, item.ref, it) } }) {
                    app.session.closeMenu()
                    launch(item)
                })
                add(pinRow(item))
                add(RowItem.Choice(
                    "group", text(R.string.android_category), text(R.string.android_category_about), R.drawable.ic_folder,
                    options = listOf(text(R.string.android_auto, app.context.getString(detected.label))) +
                        AppGroup.entries.map { text(it.label) },
                    selected = choice.group?.let { it.ordinal + 1 } ?: 0,
                ) { option -> edit(item) { it.copy(group = AppGroup.entries.getOrNull(option - 1)) } })
                if (app.roles.isDual) {
                    add(screenRow(choice.screen) { target -> edit(item) { it.copy(screen = target) } })
                }
                add(RowItem.Action(
                    "reset", text(R.string.android_reset), text(R.string.android_reset_about), R.drawable.ic_reset,
                    enabled = choice != AppChoice(),
                ) {
                    edit(item) { AppChoice() }
                    app.session.closeMenu()
                    PadResult.Selected
                })
                add(uninstallRow(app, item.ref))
            }
        }
    }

    private fun launch(item: InstalledApp): PadResult {
        failure = null
        val target = decideAppLaunch(app.roles.isDual, app.settings.value.launchScreen, choices.value[item.key].screen)
        return when (target) {
            is LaunchDecision.Direct -> start(item, target.screen)
            LaunchDecision.SystemDefault -> start(item, null)
            is LaunchDecision.Ask -> {
                app.session.openMenu(LaunchChooser.menu(
                    face(item, asking = true), target.defaultScreen, app.session::closeMenu,
                    onPick = { start(item, it) },
                ))
                PadResult.Opened
            }
        }
    }

    /** Separate from the categorized dock. Only the checked handoff below can open another app. */
    internal fun quickMenu(): MenuSpec {
        failure = null
        val quick = QuickTray(app)
        lateinit var tray: MenuSpec
        fun accepts(action: PadAction) = tray.acceptsQuickInput(app.session.menu, app.session.menuOpen, launching, action)
        tray = MenuSpec(
            face = { quick.face(failure) },
            prefersBottom = true, showsSettingsKey = false,
            custom = { modifier, _ -> quick.Draw(modifier, ::accepts) },
            hints = { quick.hints(::accepts) },
            onInput = { event ->
                if (!accepts(event.action)) PadResult.Quiet else {
                    failure = null
                    quick.onPad(event) { chooseQuick(it, tray) }
                }
            },
        ) { emptyList() }
        return tray
    }

    private fun chooseQuick(item: InstalledApp, tray: MenuSpec): PadResult {
        if (!app.windows.canChoose(app.roles)) return start(item, null, tray)
        val roles = app.roles
        val swapped = app.settings.value.screensSwapped
        lateinit var chooser: MenuSpec
        fun restore() { if (app.session.menu === chooser) app.session.openMenu(tray) }
        chooser = LaunchChooser.menu(
            face(item, asking = true), close = {}, onCancel = ::restore,
            onPick = { screen ->
                if (app.session.menu !== chooser || !app.session.menuOpen) PadResult.Quiet else {
                    restore()
                    if (roles != app.roles || swapped != app.settings.value.screensSwapped) PadResult.Quiet
                    else start(item, screen, tray)
                }
            },
        )
        app.session.openMenu(chooser)
        return PadResult.Opened
    }

    private fun quickTarget(screen: LaunchScreen?): Int? {
        val roles = app.roles
        val swapped = app.settings.value.screensSwapped
        return if (screen == null) app.windows.quickDisplay(roles, swapped).takeUnless { app.windows.canChoose(roles) }
        else resolveLaunchDisplayId(roles, screen, swapped).takeIf { app.windows.canChoose(roles) }
    }

    private fun start(item: InstalledApp, screen: LaunchScreen?, tray: MenuSpec? = null): PadResult {
        if (launching) return PadResult.Quiet
        val panel = if (tray == null) null else {
            quickTarget(screen) ?: return PadResult.Quiet
        }
        launching = true
        failure = null
        app.main.launch {
            val released = app.focus.buttonsReleased()
            val outcome = if (panel == null) launcher.launch(item.ref, screen) else {
                if (!released || app.session.menu !== tray || !app.session.menuOpen ||
                    panel != quickTarget(screen)) {
                    launching = false
                    return@launch
                }
                launcher.launchHere(item.ref, panel)
            }
            when (outcome) {
                LaunchOutcome.Started -> {
                    if (tray != null && app.session.menu === tray) app.session.closeMenu()
                    delay(Motion.SLOW.toLong())
                }
                LaunchOutcome.Missing -> {
                    refuse(R.string.android_missing)
                    apps.refresh()
                }
                LaunchOutcome.Refused -> refuse(R.string.home_app_refused)
            }
            launching = false
        }
        return PadResult.Launched
    }

    private fun refuse(reason: Int) {
        failure = reason
        app.session.finish(PadResult.Failed)
    }

    @Composable
    override fun Stage(modifier: Modifier) {
        val subject = selected?.let { AndroidSubject.App(it, failure) } ?: AndroidSubject.Category(group, loading, items.isEmpty())
        AndroidStage(subject, apps, launching, modifier)
    }

    @Composable
    override fun Hands(modifier: Modifier) = AndroidHands(
        apps, group, groups, if (atTabs) -1 else index, atTabs,
        if (LocalSingleScreen.current) modifier.padding(top = Size.statusRow) else modifier,
        onGroup = { target ->
            onTabs = false
            if (show(target)) app.session.finish(PadResult.TabChanged)
        },
        onFit = { across, _ -> columns = across },
        onTouchRest = ::rememberSlot,
        onItem = ::touchItem,
    )
}
