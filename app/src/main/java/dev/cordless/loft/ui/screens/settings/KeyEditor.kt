package dev.cordless.loft.ui.screens.settings

import android.content.ClipboardManager
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.padActionFor
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.ui.components.Glyph
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.puffyPanel
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Radius
import dev.cordless.loft.ui.theme.Shapes
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space

/** Leave printable keys and Enter to the secure field, not the shell's keyboard shortcuts. */
internal fun keyEditorAction(keyCode: Int, settings: LoftSettings): PadAction? = when (keyCode) {
    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y,
    KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_DPAD_CENTER ->
        padActionFor(keyCode, settings.glyphs, settings.nintendoLetters).takeUnless { it == PadAction.Favourite }
    else -> null
}

/** Only one secure panel. Never prefill a stored key or save the draft in a Bundle. */
@Composable
internal fun KeyEditor(model: SettingsModel) {
    val editor = model.keyEditor ?: return
    val replacing = model.host.keyState(editor.provider).saved
    val iiDb = editor.provider == KeyProvider.IiDb
    val title = when {
        iiDb -> if (replacing) R.string.iidb_replace else R.string.iidb_entry
        else -> if (replacing) R.string.art_replace else R.string.art_entry
    }
    val onCancel = { if (model.keyEditor === editor) model.closeKey() }
    Dialog(onCancel, DialogProperties(securePolicy = SecureFlagPolicy.SecureOn, usePlatformDefaultWidth = false)) {
        val draft = remember(editor) { TextFieldState() }
        val requester = remember { FocusRequester() }
        val context = LocalContext.current
        val hint = stringResource(R.string.art_hint)
        val colors = Loft.colors
        val save = { model.saveKey(editor, draft.text.toString()) }
        // Never inspect the clipboard until the player explicitly chooses Paste.
        val paste: () -> Unit = {
            val clip = context.getSystemService(ClipboardManager::class.java).primaryClip
            if (clip != null && clip.itemCount > 0) {
                clip.getItemAt(0).text?.let { draft.setTextAndPlaceCursorAtEnd(it.toString()) }
            }
        }
        DisposableEffect(draft) {
            val command: (PadAction) -> Unit = { action ->
                when (action) {
                    PadAction.Open -> save()
                    PadAction.Options -> paste()
                    else -> Unit
                }
            }
            model.editorCommand = command
            onDispose {
                if (model.editorCommand === command) model.editorCommand = null
                draft.clearText()
            }
        }
        LaunchedEffect(requester) { requester.requestFocus() }
        Column(
            Modifier.padding(horizontal = Size.sheetMargin).widthIn(max = Size.sheetWidth).fillMaxWidth()
                .puffyPanel(Radius.lg).padding(Space.x4).onPreviewKeyEvent { event ->
                    val key = event.nativeKeyEvent
                    val action = when (keyEditorAction(key.keyCode, model.host.saved)) {
                        PadAction.Options -> paste
                        PadAction.Back -> onCancel
                        PadAction.Open -> save
                        else -> return@onPreviewKeyEvent false
                    }
                    if (key.action == KeyEvent.ACTION_DOWN && key.repeatCount == 0) action()
                    true
                },
            verticalArrangement = Arrangement.spacedBy(Space.x2),
        ) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), Arrangement.spacedBy(Space.x2)) {
                LoftText(stringResource(title), Loft.type.headline)
                LoftText(
                    stringResource(if (iiDb) R.string.iidb_consent else R.string.art_consent),
                    Loft.type.body, color = colors.textSecondary, maxLines = Int.MAX_VALUE,
                )
            }
            BasicSecureTextField(
                state = draft,
                modifier = Modifier.fillMaxWidth().focusRequester(requester).semantics { contentDescription = hint }
                    .background(colors.bgBase, Shapes.sm).border(Size.rim, colors.focusRing, Shapes.sm).padding(Space.x3),
                textStyle = Loft.type.body.copy(color = colors.textPrimary),
                cursorBrush = SolidColor(colors.textPrimary),
                textObfuscationMode = TextObfuscationMode.Hidden,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false, imeAction = ImeAction.Done),
                onKeyboardAction = { save() },
                decorator = { field ->
                    androidx.compose.foundation.layout.Box {
                        if (draft.text.isEmpty()) LoftText(hint, Loft.type.body, color = colors.textSecondary)
                        field()
                    }
                },
            )
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                KeyAction(PadButton.B, R.string.art_cancel, onCancel)
                KeyAction(PadButton.Y, R.string.art_paste, paste)
                KeyAction(PadButton.A, R.string.art_save, save, draft.text.isNotBlank())
            }
        }
    }
}

@Composable
private fun KeyAction(button: PadButton, label: Int, action: () -> Unit, enabled: Boolean = true) {
    val color = if (enabled) Loft.colors.textPrimary else Loft.colors.textMuted
    Row(
        Modifier.heightIn(min = Size.touch).then(if (enabled) Modifier.onTap { action() } else Modifier),
        Arrangement.spacedBy(Space.x1), Alignment.CenterVertically,
    ) {
        Glyph(button, color = color)
        LoftText(stringResource(label), Loft.type.label, color = color)
    }
}
