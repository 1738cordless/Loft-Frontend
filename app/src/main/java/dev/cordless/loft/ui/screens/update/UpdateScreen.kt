package dev.cordless.loft.ui.screens.update

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.update.Updater
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.RowList
import dev.cordless.loft.ui.components.RowListState
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.shell.LocalHandsActive
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import kotlinx.coroutines.launch

class UpdateScreen(private val app: AppContainer) : LoftScreen {
    private val updater = app.updater
    private val rows = UpdateRows(
        updater.app,
        UpdateActions(
            updater::check, updater::update, updater::cancel, updater::install, updater::openInstallPermission,
            updater::showInFiles, updater::retry,
            setAutomatic = { on -> app.settings.update { it.copy(checkForUpdates = on) } },
        ),
    )

    // The saved setting is a flow; rows need state that both screens can watch.
    private var isAutomatic by mutableStateOf(app.settings.state.value.checkForUpdates)
    private val list = RowListState { rows.rowsFor(updater.state, updater.publicCopy, isAutomatic) }

    init {
        // Every new state starts on its most useful row, wherever focus was before.
        updater.onStep = ::focusFirst
        app.main.launch { app.settings.state.collect { isAutomatic = it.checkForUpdates } }
    }

    private fun focusFirst() = list.focusOn(list.items.first().id)

    override val hints: List<Hint>
        get() = listOf(
            Hint(PadButton.B, text(R.string.hint_back)),
            Hint(
                PadButton.A,
                text(if (list.focused is RowItem.Toggle) R.string.hint_change else R.string.update_hint_select),
            ),
        )

    override fun onEnter() = focusFirst()
    override fun onLeave() = updater.onNewsSeen()

    /** B is not used here, so the shell goes back. A download carries on. */
    override fun onPad(event: PadEvent): PadResult = list.onPad(event)

    @Composable
    override fun Stage(modifier: Modifier) {
        WatchForReturn(updater)
        val isFirst = list.focus == 0
        UpdateStage(updater, app.status.time, list.focused?.about, isFirst, modifier)
    }

    @Composable
    override fun Hands(modifier: Modifier) {
        WatchForReturn(updater)
        RowList(
            list, app.session::finish, modifier,
            active = LocalHandsActive.current,
            padding = PaddingValues(horizontal = Size.marginHands, vertical = Space.x2),
        )
    }
}

/**
 * Tells the updater when Android's screen covers this one and when the player is back. Both screens
 * watch, because Android's screen opens on whichever display the player pressed Install on.
 */
@Composable
private fun WatchForReturn(updater: Updater) {
    val activity = LocalActivity.current as? ComponentActivity ?: return
    val view = remember { Any() }
    DisposableEffect(activity) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> updater.onCovered(view)
                Lifecycle.Event.ON_RESUME -> updater.onShown(view)
                else -> Unit
            }
        }
        activity.lifecycle.addObserver(observer)
        onDispose {
            activity.lifecycle.removeObserver(observer)
            updater.forget(view)
        }
    }
}
