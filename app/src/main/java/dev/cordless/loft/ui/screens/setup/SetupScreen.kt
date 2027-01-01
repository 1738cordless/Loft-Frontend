package dev.cordless.loft.ui.screens.setup

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.AndroidUiDispatcher
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.LocalPageEnds
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.theme.SystemHues
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What the big panel shows. Problems are a page of their own behind the summary. */
internal enum class SetupPage { Welcome, Storage, Folder, Scan, Done, Empty, Failed, Stopped, Issues }

/** One look at the setup: both screens draw the same one. */
internal data class SetupSight(val page: SetupPage, val state: SetupState, val items: List<RowItem.Action>, val rows: List<Int>)

class SetupScreen(private val app: AppContainer) : LoftScreen {
    private val port: SetupPort = app.library.setup
    private var snapshot by mutableStateOf(port.state.value.still())
    private var revisit by mutableStateOf<SetupPhase?>(null)
    private var inIssues by mutableStateOf(false)
    private var observing: Job? = null

    /** The scan as it is shown. It outlives a very fast scan for a moment, so nothing flashes past. */
    internal var show by mutableStateOf<ScanShow?>(null)
        private set
    private var showing: Job? = null

    /** The platforms in the order the last scan brought them. */
    internal var lastArrived = emptyList<FoundSystem>()
        private set

    /** The wordmark makes its entrance once. */
    internal var isNew = true

    internal val sight by derivedStateOf { look() }
    internal val list = RowListState { sight.items }
    private val walk = BoxWalk()

    private fun look(): SetupSight {
        val phase = if (show != null) SetupPhase.Scanning else revisit ?: snapshot.phase
        val state = if (phase == snapshot.phase) snapshot else snapshot.copy(phase = phase)
        val page = when (phase) {
            SetupPhase.Welcome -> SetupPage.Welcome
            SetupPhase.Storage -> SetupPage.Storage
            SetupPhase.Folder -> SetupPage.Folder
            SetupPhase.Scanning -> SetupPage.Scan
            SetupPhase.Failed -> SetupPage.Failed
            SetupPhase.Cancelled -> SetupPage.Stopped
            SetupPhase.Complete -> if (state.total == 0) SetupPage.Empty else if (inIssues) SetupPage.Issues else SetupPage.Done
        }
        if (page == SetupPage.Issues) {
            val items = state.issues.mapIndexed { place, issue ->
                RowItem.Action("issue:$place", text(issue.name), text(issue.help), R.drawable.ic_warning) { PadResult.Quiet }
            } + RowItem.Action("return", text(R.string.setup_return), icon = R.drawable.ic_caret_left, onOpen = ::closeIssues)
            return SetupSight(page, state, items, items.map { 1 })
        }
        val names = storageNames(state.storage)
        var card = 0
        val items = state.steps().map { step -> if (step == Step.Storage) storage(state.storage[card], names[card++]) else plain(step, state) }
        return SetupSight(page, state, items, state.rows().map { it.size })
    }

    private fun storage(option: StorageOption, name: StorageName) = RowItem.Action(
        "storage:${option.id}", name.label(),
        text(if (option.removable) R.string.setup_card_about else R.string.setup_internal_about),
        if (option.removable) R.drawable.ic_sdcard else R.drawable.ic_drive,
    ) {
        show(SetupPhase.Folder)
        port.chooseStorage(option.id)
        PadResult.Selected
    }

    private fun plain(step: Step, state: SetupState): RowItem.Action {
        fun row(label: Int, about: Int?, icon: Int, act: () -> Unit) =
            RowItem.Action(step.name, text(label), about?.let { text(it) }, icon) { act(); PadResult.Selected }
        return when (step) {
            Step.Start -> row(R.string.setup_start, R.string.setup_welcome_line, R.drawable.ic_play) { show(SetupPhase.Storage) }
            Step.ChangeStorage -> row(R.string.setup_storage, R.string.setup_storage_about, R.drawable.ic_drive) { show(SetupPhase.Storage) }
            Step.Folder -> when {
                state.phase == SetupPhase.Folder -> row(R.string.setup_folder, R.string.setup_folder_about, R.drawable.ic_folder, port::chooseFolder)
                state.total == 0 && state.phase != SetupPhase.Cancelled ->
                    row(R.string.setup_folder_again, R.string.setup_folder_other_about, R.drawable.ic_folder, port::chooseFolder)
                else -> row(R.string.setup_folder_other, R.string.setup_folder_other_about, R.drawable.ic_folder, port::chooseFolder)
            }
            Step.Skip -> row(if (state.isFirstRun) R.string.setup_skip else R.string.setup_leave, R.string.setup_skip_about, R.drawable.ic_caret_right, port::finish)
            Step.Cancel -> row(R.string.setup_stop, null, R.drawable.ic_close, port::cancelScan)
            Step.Retry -> row(R.string.setup_again, R.string.setup_again_about, R.drawable.ic_reset, port::rescan)
            Step.Continue -> row(R.string.setup_continue, R.string.setup_continue_about, R.drawable.ic_home, port::finish)
            Step.Issues -> RowItem.Action(
                step.name, text(app.context.resources.getQuantityString(R.plurals.setup_issues, state.issueCount, state.issueCount)), text(R.string.setup_issues_about), R.drawable.ic_warning,
            ) {
                inIssues = true
                resetFocus()
                PadResult.Opened
            }
            Step.Storage -> error("Storage boxes are made one by one")
        }
    }

    override fun onEnter() {
        observing?.cancel()
        snapshot = port.state.value.still()
        revisit = null
        inIssues = false
        if (snapshot.phase == SetupPhase.Scanning) startShow()
        resetFocus()
        observing = app.main.launch { port.state.collect { onChange(it.still()) } }
    }

    override fun onLeave() {
        observing?.cancel()
        observing = null
        stopShow()
    }

    private fun onChange(next: SetupState) {
        val before = snapshot
        if (next == before) return
        val page = sight.page
        val focused = list.focused?.id
        snapshot = next
        if (next.phase != before.phase) revisit = null
        when (next.phase) {
            SetupPhase.Scanning -> startShow()
            // A small folder can be read before anyone saw the scan begin.
            SetupPhase.Complete -> if (before.phase in BeforeScan || before.scannedAt != next.scannedAt) startShow()
            else -> stopShow()
        }
        if (sight.page != page) {
            inIssues = false
            resetFocus()
        } else if (focused != null && list.items.any { it.id == focused }) {
            list.focusOn(focused)
        } else {
            resetFocus()
        }
    }

    private fun startShow() {
        if (show != null) return
        val running = ScanShow()
        show = running
        showing = app.main.launch(AndroidUiDispatcher.Main) {
            var last = 0L
            while (!running.isOver) {
                withFrameNanos { now ->
                    if (last != 0L) running.step(((now - last) / 1e9f).coerceAtMost(LONGEST_STEP), goalOf(port.state.value))
                    last = now
                }
            }
            lastArrived = running.arrived
            show = null
            inIssues = false
            resetFocus()
        }
    }

    private fun goalOf(state: SetupState) = if (state.phase == SetupPhase.Complete) {
        ScanGoal(ScanView(1f, null, state.total, null, state.found, state.found.size), isFinished = true)
    } else {
        ScanGoal(state.scan ?: ScanView())
    }

    private fun stopShow() {
        showing?.cancel()
        showing = null
        show = null
    }

    private fun resetFocus() {
        walk.forget()
        val selected = "storage:${snapshot.selectedId}"
        val items = list.items
        list.focusOn((items.firstOrNull { it.id == selected } ?: items.first()).id)
    }

    override val tint: Color? get() = hueOf(list.focused?.id)

    /** Setup has more to say on its own page than on the stage, so one screen gives the page most of the room. */
    override val singleStageShare: Float
        get() = when (sight.page) {
            SetupPage.Welcome, SetupPage.Scan, SetupPage.Done -> 0.42f
            else -> 0.25f
        }

    override val hints: List<Hint>
        get() = buildList {
            if (sight.page != SetupPage.Issues) add(Hint(PadButton.A, text(R.string.setup_select)) { app.focus.press(PadAction.Open) })
            if (sight.page != SetupPage.Welcome) add(Hint(PadButton.B, text(R.string.hint_back)) { app.focus.press(PadAction.Back) })
        }

    override fun subjectRows(): List<RowItem> = if (!snapshot.isFirstRun || show != null) emptyList() else listOf(
        RowItem.Action("skip", text(R.string.setup_skip), text(R.string.setup_skip_about), R.drawable.ic_caret_right) {
            app.session.dismissPages()
            port.finish()
            PadResult.Selected
        },
    )

    override fun onPad(event: PadEvent): PadResult = when {
        event.action == PadAction.Back -> if (event.isRepeat) PadResult.Quiet else goBack()
        event.action == PadAction.Open -> if (event.isRepeat) PadResult.Quiet else list.onPad(event)
        event.action.isDirection -> {
            val next = walk.next(sight.rows, list.focus, event.action)
            if (next == null) {
                if (event.isRepeat) PadResult.Quiet else PadResult.Edge
            } else {
                list.focusOn(list.items[next].id)
                PadResult.Moved
            }
        }
        else -> PadResult.Ignored
    }

    private fun goBack(): PadResult {
        if (inIssues) return closeIssues()
        val state = sight.state
        if (state.phase == SetupPhase.Scanning) {
            port.cancelScan()
            return PadResult.WentBack
        }
        if (state.phase == SetupPhase.Welcome) return PadResult.Edge
        // Someone who only looked at the storage from another step goes back to that step.
        if (!state.isFirstRun && revisit != null) show(null) else show(state.before() ?: return leave())
        return PadResult.WentBack
    }

    private fun leave(): PadResult {
        port.finish()
        return PadResult.WentBack
    }

    private fun closeIssues(): PadResult {
        inIssues = false
        walk.forget()
        list.focusOn(Step.Issues.name)
        return PadResult.Closed
    }

    private fun show(phase: SetupPhase?) {
        revisit = phase
        resetFocus()
    }

    /** For a finger: the box under it takes focus and answers. */
    internal fun tap(item: RowItem) {
        val place = list.items.indexOfFirst { it.id == item.id }
        if (place >= 0) app.session.finish(list.activate(place))
    }

    @Composable
    override fun Hands(modifier: Modifier) = SetupHands(this, LocalHandsActive.current, modifier.padding(LocalPageEnds.current))

    @Composable
    override fun Stage(modifier: Modifier) = SetupStage(this, modifier)

    private companion object {
        /** After a hiccup the show goes on from where it was instead of jumping ahead. */
        const val LONGEST_STEP = 0.1f
        val BeforeScan = setOf(SetupPhase.Folder, SetupPhase.Failed, SetupPhase.Cancelled)
    }
}

internal fun StorageName.label(): UiText = when (this) {
    StorageName.Internal -> text(R.string.setup_internal)
    is StorageName.Card -> number?.let { text(R.string.setup_card_numbered, it) } ?: text(R.string.setup_card)
}

/** The colour of each box, the same on both screens. */
internal fun hueOf(id: String?): Color = SystemHues[
    when {
        id == null -> 0
        id == "storage:internal" || id == Step.Start.name || id == Step.ChangeStorage.name || id == Step.Continue.name -> 0
        id.startsWith("storage:") -> 2
        id == Step.Folder.name || id.startsWith("issue") || id == Step.Issues.name -> 4
        id == Step.Retry.name -> 5
        id == Step.Cancel.name -> 0
        else -> 7
    },
]
