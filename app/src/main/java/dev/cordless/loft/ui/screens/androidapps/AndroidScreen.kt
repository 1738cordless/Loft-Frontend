package dev.cordless.loft.ui.screens.androidapps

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
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.home.LaunchChooser
import dev.cordless.loft.ui.screens.home.LaunchScreenPoster
import dev.cordless.loft.ui.screens.home.PictureInBox
import dev.cordless.loft.ui.screens.home.widgets.AppIcon
import dev.cordless.loft.ui.screens.home.widgets.screenRow
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.theme.Motion
import dev.cordless.loft.ui.theme.Size
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class AndroidScreen(private val app: AppContainer) : LoftScreen {
    private val apps = app.installedApps
    private val launcher = AppLauncher(app)
    private val choices = JsonStore(
        app.context.filesDir.resolve("android-apps.json"), AppChoices.serializer(), AppChoices(), app.io,
    )
    private var ready by mutableStateOf(false)
    private var group by mutableStateOf(AppGroup.Apps)
    private var inside by mutableStateOf(false)
    private val cursors = mutableStateMapOf<AppGroup, AppCursor>()
    private var columns = 1
    private var launching = false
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
    private val selected get() = if (inside) items.getOrNull(index) else null
    private val empty get() = inside && groups != null && items.isEmpty()
    override val openHoldTarget get() = selected?.let { "android:${it.key}" }
    override val mayGoFast get() = inside
    override val tint get() = selected?.let { apps.tintOf(it.ref) } ?: group.hue
    override val hints: List<Hint>
        get() = buildList {
            if (!inside || selected != null || empty) {
                add(Hint(PadButton.A, text(if (empty) R.string.android_categories else R.string.hint_open)) { app.focus.press(PadAction.Open) })
            }
            if (selected != null) {
                add(Hint(PadButton.X, text(R.string.android_options)) { app.focus.press(PadAction.Options) })
            }
            add(Hint(PadButton.B, text(R.string.hint_back)) { app.focus.press(PadAction.Back) })
        }

    override fun onLeave() {
        inside = false
        failure = null
    }

    override fun onPad(event: PadEvent): PadResult {
        val action = event.action
        if (action.isDirection) {
            val next = if (inside) gridStep(index, items.size, columns, action)
            else gridStep(group.ordinal, AppGroup.entries.size, AppGroup.entries.size, action)
            if (next == null) return PadResult.Edge
            failure = null
            if (inside) rememberSlot(next) else group = AppGroup.entries[next]
            return PadResult.Moved
        }
        if (event.isRepeat) return PadResult.Quiet
        return when (action) {
            PadAction.Open -> when {
                !inside -> {
                    inside = true
                    rememberSlot(index)
                    PadResult.Opened
                }
                empty -> leaveGroup()
                event.isHold -> app.session.openDetails()
                else -> selected?.let(::launch) ?: PadResult.Quiet
            }
            PadAction.Options, PadAction.Sort -> app.session.openDetails()
            PadAction.Back -> if (inside) leaveGroup() else PadResult.Ignored
            else -> PadResult.Ignored
        }
    }

    private fun leaveGroup(): PadResult {
        inside = false
        failure = null
        return PadResult.WentBack
    }

    private fun rememberSlot(slot: Int) {
        val item = items.getOrNull(slot) ?: return
        cursors[group] = AppCursor(item.key, slot)
    }

    private fun tap(action: PadAction) {
        app.session.focusContent()
        app.session.onPad(PadEvent(action))
    }

    private fun touchItem(item: InstalledApp, options: Boolean) {
        val slot = items.indexOfFirst { it.key == item.key }
        if (!inside || slot < 0) return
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
            poster = { row ->
                if (asking || row == "screen") {
                    LaunchScreenPoster { size -> AppIcon(apps, item.ref, size) }
                } else AppIcon(apps, item.ref, Size.feature)
            },
        )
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
                add(RowItem.Action("pin", text(R.string.pin_home), text(R.string.pin_about), R.drawable.ic_pin) {
                    app.session.pinApp(item.ref, choice.screen)
                })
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

    private fun start(item: InstalledApp, screen: LaunchScreen?): PadResult {
        if (launching) return PadResult.Quiet
        when (launcher.launch(item.ref, screen)) {
            LaunchOutcome.Started -> {
                launching = true
                app.main.launch {
                    delay(Motion.SLOW.toLong())
                    launching = false
                }
                return PadResult.Launched
            }
            LaunchOutcome.Missing -> {
                failure = R.string.android_missing
                apps.refresh()
            }
            LaunchOutcome.Refused -> failure = R.string.home_app_refused
        }
        return PadResult.Failed
    }

    @Composable
    override fun Stage(modifier: Modifier) {
        AndroidStage(modifier, apps, group, groups?.get(group), selected, failure, groups == null)
    }

    @Composable
    override fun Hands(modifier: Modifier) {
        if (inside) {
            AppGrid(modifier, apps, group, items, groups == null, index,
                onColumns = { columns = it }, onBack = { tap(PadAction.Back) },
                onScrollFocus = ::rememberSlot, onItem = ::touchItem)
        } else {
            GroupStrip(modifier, group, groups) {
                group = it
                tap(PadAction.Open)
            }
        }
    }
}
