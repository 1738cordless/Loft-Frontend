package dev.cordless.loft.ui.screens.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.shell.LoftScreen

class SettingsScreen(private val app: AppContainer) : LoftScreen {
    private val model = SettingsModel(AppSettingsHost(app))

    override val hints: List<Hint>
        get() = listOfNotNull(
            model.verb?.let { Hint(PadButton.A, text(it)) { app.focus.press(PadAction.Open) } },
            Hint(PadButton.B, text(R.string.hint_back)) { app.focus.press(PadAction.Back) },
        )

    override fun onPad(event: PadEvent) = model.onPad(event)

    override fun onLeave() = model.onLeave()

    @Composable
    override fun Stage(modifier: Modifier) = SettingsStage(model, modifier)

    @Composable
    override fun Hands(modifier: Modifier) = SettingsHands(model, app.session::finish, modifier)
}
