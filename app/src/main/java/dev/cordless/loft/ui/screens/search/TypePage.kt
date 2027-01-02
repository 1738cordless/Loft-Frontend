package dev.cordless.loft.ui.screens.search

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.shell.LocalSingleScreen
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/**
 * A page for typing one name with the controller. [sample] shows the name on the thing it is for.
 * [save] says false when the name cannot be used, and then [refusal] stands beside it.
 */
internal fun typePage(
    app: AppContainer, initial: String, longest: Int, face: (String) -> SheetFace, @StringRes hint: Int, @DrawableRes icon: Int,
    @StringRes refusal: Int?, back: () -> Unit, sample: @Composable (String) -> Unit, save: (String) -> Boolean,
): MenuSpec {
    val pad = KeyPad(initial = initial, longest = longest)
    val submit = if (icon == R.drawable.ic_search) R.string.search else R.string.key_done
    var refused by mutableStateOf(false)
    fun finish(): PadResult {
        if (!save(pad.text)) {
            refused = true
            return PadResult.Failed
        }
        app.session.closeMenu()
        return PadResult.Selected
    }
    fun press(key: PadKey): PadResult {
        if (key == PadKey.Done) return finish()
        refused = false
        return if (pad.type(key)) PadResult.Selected else PadResult.Edge
    }
    return MenuSpec(
        face = { face(pad.text) },
        onClosed = back,
        custom = { modifier, answer ->
            Column(modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(bottom = Space.x3), Alignment.Center) {
                    val side = min(maxHeight, Size.feature)
                    if (LocalSingleScreen.current && side >= SmallestSample) Box(Modifier.size(side), Alignment.Center) { sample(pad.text) }
                }
                TypedLine(
                    pad.text, stringResource(hint), icon,
                    aside = if (refused && refusal != null && pad.text.isNotBlank()) stringResource(refusal) else null,
                    modifier = Modifier.padding(bottom = Space.x2),
                )
                KeyPadView(pad, active = true, submit = submit, onTap = { row, key ->
                    pad.focus(row, key)
                    answer(press(pad.focused))
                })
            }
        },
        onInput = { event ->
            when {
                event.action.isDirection -> if (pad.move(event.action)) PadResult.Moved else PadResult.Edge
                event.isRepeat -> PadResult.Quiet
                event.action == PadAction.Menu -> finish()
                else -> pad.keyFor(event.action)?.let(::press) ?: PadResult.Ignored
            }
        },
        hints = {
            listOf(
                Hint(PadButton.X, text(R.string.key_delete)) { app.focus.press(PadAction.Favourite) },
                Hint(PadButton.Y, text(submit)) { app.focus.press(PadAction.Options) },
                Hint(PadButton.A, text(R.string.hint_type)) { app.focus.press(PadAction.Open) },
            )
        },
        showsSettingsKey = false,
    ) { emptyList() }
}

private val SmallestSample = 72.dp
