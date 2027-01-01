package dev.cordless.loft.ui.screens.settings

import android.view.Display
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.HintRow
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.themes.ThemesScreen
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.shell.Nameplate
import dev.cordless.loft.ui.shell.Place
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Space

/** A secure window on an ordinary secondary panel would render as an opaque black rectangle. */
internal fun keyPanel(stage: Int, hands: Int?, secure: Set<Int>): Int? =
    hands?.takeIf { it in secure } ?: stage.takeIf { it in secure }

internal val SettingsModel.outlineFocused: Boolean
    get() = !editingKey && level == Level.Rows && section == Section.Look &&
        focused?.id == SettingsModel.Rows.OUTLINE && !listOf(section).isBusy

internal fun SettingsModel.settingsPad(event: PadEvent, editOutline: () -> Unit): PadResult {
    if (event.action != PadAction.Options || !outlineFocused) return onPad(event)
    if (event.isRepeat || event.isHold) return PadResult.Quiet
    editOutline()
    return PadResult.Opened
}

class SettingsScreen(private val app: AppContainer) : LoftScreen {
    private val model = SettingsModel(AppSettingsHost(app))

    internal fun openArt() {
        model.open(Section.Art)
    }

    // Two rows of boxes and the sections need more room than a stage with one drawing on it.
    override val singleStageShare = 0.36f

    override val nameplate = Nameplate(text(R.string.place_settings))

    override val hints: List<Hint>
        get() = if (model.editingKey) emptyList() else listOfNotNull(
            model.verb?.let { Hint(PadButton.A, text(it)) { app.focus.press(PadAction.Open) } },
            if (model.outlineFocused) Hint(PadButton.Y, text(R.string.maker_shape)) { app.focus.press(PadAction.Options) } else null,
            Hint(PadButton.B, text(R.string.hint_back)) { app.focus.press(PadAction.Back) },
        )

    override fun onPad(event: PadEvent) = model.settingsPad(event) {
        (app.session.screenAt(Place.Themes) as ThemesScreen).customizeOutline()
        app.session.go(Place.Themes)
    }

    override fun onLeave() = model.onLeave()

    @Composable
    override fun Stage(modifier: Modifier) {
        SettingsStage(model, modifier)
        if (model.editingKey && app.roles.isDual && editorPanel() == app.roles.stageId) Editor()
    }

    private fun editorPanel() = keyPanel(
        app.roles.stageId, app.roles.handsId,
        app.screens.all.filter { it.flags and Display.FLAG_SECURE != 0 }.mapTo(mutableSetOf()) { it.id },
    )

    @Composable
    override fun Hands(modifier: Modifier) {
        if (!model.editingKey) {
            SettingsHands(model, app.session::finish, modifier)
            return
        }
        val panel = editorPanel()
        if (panel != null && panel == (app.roles.handsId ?: app.roles.stageId)) {
            SettingsHands(model, app.session::finish, modifier)
            Editor()
        } else {
            Column(
                modifier.padding(Space.x4), Arrangement.spacedBy(Space.x4, Alignment.CenterVertically), Alignment.CenterHorizontally,
            ) {
                LoftText(stringResource(if (panel == null) R.string.art_no_panel else R.string.art_other), Loft.type.body, maxLines = 3)
                HintRow(listOf(Hint(PadButton.B, text(R.string.art_cancel), model::closeKey)))
            }
        }
    }

    @Composable
    private fun Editor() {
        KeyEditor(model) { key ->
            if (model.editingKey) {
                model.closeKey()
                app.artAccount.save(key)
            }
        }
    }
}
