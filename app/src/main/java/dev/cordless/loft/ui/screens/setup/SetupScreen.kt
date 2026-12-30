package dev.cordless.loft.ui.screens.setup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowList
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.shell.LocalStageInsets
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class SetupScreen(private val app: AppContainer) : LoftScreen {
    private val port: SetupPort = app.library.setup
    private var snapshot by mutableStateOf(port.state.value)
    private var observing: Job? = null
    private var revisit by mutableStateOf<SetupPhase?>(null)
    private var review by mutableStateOf<Step?>(null)
    private var page by mutableIntStateOf(0)
    private val current get() = revisit?.let { snapshot.copy(phase = it) } ?: snapshot
    private val list = RowListState { rows() }

    override fun onEnter() {
        observing?.cancel()
        snapshot = port.state.value
        revisit = null
        review = null
        resetFocus()
        observing = app.main.launch {
            port.state.collect { next ->
                val previous = snapshot
                val focused = if (previous.phase == SetupPhase.Scanning) null else list.focused?.id
                snapshot = next
                if (previous.phase != next.phase || (revisit != null && previous.issues != next.issues)) {
                    revisit = null
                    review = null
                    resetFocus()
                } else if (previous.storage != next.storage || previous.steps() != next.steps() ||
                    previous.systems != next.systems || previous.issues != next.issues
                ) {
                    review = null
                    if (focused != null && list.items.any { it.id == focused }) list.focusOn(focused)
                    else resetFocus()
                }
            }
        }
    }

    override fun onLeave() {
        observing?.cancel()
        observing = null
    }

    private fun resetFocus() {
        val selected = "storage:${snapshot.selectedId}"
        list.focusOn(list.items.firstOrNull { it.id == selected }?.id ?: list.items.first().id)
    }

    override val hints: List<Hint>
        get() = listOf(Hint(PadButton.B, text(R.string.hint_back)), Hint(PadButton.A, text(R.string.setup_select)))

    override fun onPad(event: PadEvent): PadResult {
        if (event.action == PadAction.Back) {
            if (event.isRepeat) return PadResult.Quiet
            when {
                review != null -> return closeReview()
                current.phase == SetupPhase.Scanning -> port.cancelScan()
                current.phase == SetupPhase.Storage -> list.focusOn(Step.Skip.name)
                current.phase == SetupPhase.Folder -> show(SetupPhase.Storage)
                else -> show(SetupPhase.Folder)
            }
            return PadResult.WentBack
        }
        if (event.action == PadAction.Open && event.isRepeat) return PadResult.Quiet
        // There is no dock to receive focus at an edge during onboarding.
        return when (val result = list.onPad(event)) {
            PadResult.Edge -> PadResult.Quiet
            else -> result
        }
    }

    private fun show(phase: SetupPhase) {
        revisit = phase
        resetFocus()
    }

    private fun rows(): List<RowItem> {
        review?.let { return reviewRows(it) }
        val state = current
        return state.steps().mapIndexed { index, step ->
            val option = if (step == Step.Storage) state.storage[index] else null
            val label = when (step) {
                Step.Storage -> when {
                    option == null || !option.removable -> text(R.string.setup_internal)
                    option.label.isBlank() -> text(R.string.setup_card)
                    else -> text(option.label)
                }
                Step.ChangeStorage -> text(R.string.setup_storage)
                Step.Folder -> text(R.string.setup_folder)
                Step.Skip -> text(R.string.setup_skip)
                Step.Cancel -> text(R.string.setup_stop)
                Step.Continue -> text(R.string.setup_continue)
                Step.Retry -> text(R.string.setup_again)
                Step.Issues -> text(R.string.setup_issues)
                Step.Systems -> text(R.string.setup_systems)
            }
            RowItem.Action(
                id = option?.let { "storage:${it.id}" } ?: step.name,
                label = label,
                icon = when (step) {
                    Step.Folder -> R.drawable.ic_folder
                    Step.Continue -> R.drawable.ic_home
                    Step.Issues -> R.drawable.ic_info
                    Step.Systems -> R.drawable.ic_systems
                    Step.Storage -> if (option?.id == state.selectedId) R.drawable.ic_check else null
                    else -> null
                },
                value = when (step) {
                    Step.Systems -> text(state.found.size.toString())
                    Step.Issues -> text(maxOf(state.issueCount, state.issues.size).toString())
                    else -> null
                },
                goesDeeper = step == Step.Systems || step == Step.Issues || step == Step.ChangeStorage,
            ) {
                when (step) {
                    Step.Storage -> {
                        show(SetupPhase.Folder)
                        port.chooseStorage(requireNotNull(option).id)
                    }
                    Step.ChangeStorage -> show(SetupPhase.Storage)
                    Step.Folder -> port.chooseFolder()
                    Step.Cancel -> port.cancelScan()
                    Step.Retry -> port.rescan()
                    Step.Continue, Step.Skip -> port.finish()
                    Step.Systems, Step.Issues -> {
                        page = 0
                        review = step
                        resetFocus()
                    }
                }
                PadResult.Selected
            }
        }
    }

    private fun closeReview(): PadResult {
        val origin = review ?: return PadResult.Quiet
        review = null
        list.focusOn(origin.name)
        return PadResult.Closed
    }

    private fun count(kind: Step) = if (kind == Step.Systems) snapshot.found.size else snapshot.issues.size

    private fun reviewRows(kind: Step): List<RowItem> = buildList {
        val size = count(kind)
        if (size > 1) {
            val position = text(R.string.setup_page, page + 1, size)
            add(RowItem.Action("next", text(R.string.setup_next), value = position) {
                page = (page + 1) % size
                PadResult.Moved
            })
            add(RowItem.Action("previous", text(R.string.setup_previous)) {
                page = (page + size - 1) % size
                PadResult.Moved
            })
        }
        add(RowItem.Action("return", text(R.string.setup_return), onOpen = ::closeReview))
    }

    @Composable
    override fun Hands(modifier: Modifier) {
        RowList(list, app.session::finish, modifier, active = LocalHandsActive.current,
            padding = PaddingValues(horizontal = Size.marginHands, vertical = Space.x2))
    }

    @Composable
    override fun Stage(modifier: Modifier) {
        val state = current
        val (title, description) = when (review) {
            Step.Systems -> state.found.entries.elementAt(page).let { text(it.key) to text(R.string.setup_games, it.value) }
            Step.Issues -> text(R.string.setup_issues) to text(state.issues[page])
            else -> summary(state)
        }
        val detail = when (list.focused?.id) {
            Step.Skip.name -> text(R.string.setup_pin)
            else -> description
        }
        val tip = if (list.focused?.id == Step.Continue.name) text(R.string.setup_tip) else null
        SetupHeading(title, detail, modifier, tip)
    }
}

private fun summary(state: SetupState): Pair<UiText, UiText> = when (state.phase) {
    SetupPhase.Storage -> text(R.string.setup_welcome) to text(R.string.setup_art)
    SetupPhase.Folder -> text(R.string.setup_pick) to text(R.string.setup_read)
    SetupPhase.Scanning -> text(R.string.setup_scan) to text(R.string.setup_progress, state.files, state.games)
    SetupPhase.Cancelled -> text(R.string.setup_stopped) to text(R.string.setup_stopped_help)
    SetupPhase.Failed -> text(R.string.setup_failure) to
        (state.issues.firstOrNull()?.let { text(it) } ?: text(R.string.setup_failure_help))
    SetupPhase.Complete -> if (state.total == 0) text(R.string.setup_empty) to text(R.string.setup_empty_help)
        else text(R.string.setup_done) to text(R.string.setup_counts, state.total, state.found.size)
}

@Composable
private fun SetupHeading(title: UiText, detail: UiText, modifier: Modifier, tip: UiText?) {
    val single = LocalSingleScreen.current
    val margin = if (single) Size.marginHands else Size.marginStage
    BoxWithConstraints(modifier.padding(LocalStageInsets.current).padding(horizontal = margin), Alignment.CenterStart) {
        val density = LocalDensity.current
        val line = with(density) { Loft.type.label.lineHeight.toDp() }
        val heading = with(density) { Loft.type.headline.lineHeight.toDp() }
        val compact = single || maxHeight < line * 9
        val showMark = !compact && maxWidth >= Size.sheetWidth
        val showTitle = maxHeight >= heading + line * 2 + Space.x1
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.x6)) {
            if (showMark) {
                LoftIcon(R.drawable.loft_wordmark, size = Size.feature + Space.x8)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) Space.x1 else Space.x2)) {
                if (showTitle) {
                    LoftText(title.get(), if (compact) Loft.type.headline else Loft.type.title)
                }
                val message = if (showTitle) detail.get() else text(R.string.setup_compact, title.get(), detail.get()).get()
                LoftText(message, if (compact) Loft.type.label else Loft.type.body,
                    color = Loft.colors.textSecondary, maxLines = if (compact) 2 else 3)
                if (!compact && tip != null) LoftText(tip.get(), Loft.type.label, maxLines = 2)
            }
        }
    }
}
