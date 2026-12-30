package dev.cordless.loft.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.theme.Loft

class SettingsScreen(private val app: AppContainer) : LoftScreen {
    override val hints: List<Hint> = emptyList()
    override fun onPad(event: PadEvent) = if (event.action.isDirection) PadResult.Edge else PadResult.Ignored

    @Composable
    override fun Stage(modifier: Modifier) = Box(modifier, Alignment.Center) {
        LoftText(stringResource(R.string.app_name), Loft.type.title)
    }

    @Composable
    override fun Hands(modifier: Modifier) = Box(modifier)
}
