package dev.cordless.loft.ui.screens.systems

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.data.play.GamePlay
import dev.cordless.loft.data.scrape.GameFacts
import dev.cordless.loft.data.scrape.MediaKind
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.IconPlate
import dev.cordless.loft.ui.components.LibraryPicture
import dev.cordless.loft.ui.components.LoftIcon
import dev.cordless.loft.ui.components.LoftText
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.onTap
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.settings.ReadingPane
import dev.cordless.loft.ui.screens.settings.ReadingState
import dev.cordless.loft.ui.theme.Loft
import dev.cordless.loft.ui.theme.Size
import dev.cordless.loft.ui.theme.Space
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** A fixed game id even if an import finishes, a shelf reorders, or the hands change screens. */
internal fun romInfoPage(app: AppContainer, game: Game, platform: String, hue: Color): MenuSpec {
    val reading = ReadingState()
    lateinit var page: MenuSpec
    val rename = gameNameRow(app, game) {
        if (app.library.originalGame(game.id) != null) app.session.openMenu(page)
    }
    fun edit(): PadResult = rename?.onOpen?.invoke() ?: PadResult.Edge
    fun press(action: PadAction) {
        if (app.session.menuOpen && app.session.menu === page) app.focus.press(action)
    }
    val face = SheetFace(
        text(R.string.rom_info_title), text(platform), hue,
        poster = { GameScene(game.id, game.title, platform) }, fillsStage = true,
    )
    page = MenuSpec(
        face = { face },
        custom = { modifier, _ ->
            val notes by app.library.artwork.memory.state.collectAsState()
            val history by app.library.plays.history.collectAsState()
            val facts = notes.facts[game.id] ?: GameFacts()
            val locale = Locale.getDefault()
            val info = remember(facts, locale) { RomInfo(facts, locale) }
            ReadingPane(reading, active = true, modifier) {
                RomHeading(game, info, hue) { press(PadAction.Open) }
                RomHistory(history.of(game.id))
                Spacer(Modifier.fillMaxWidth().height(Size.hairline).background(Loft.colors.line))
                LoftText(
                    info.description ?: stringResource(R.string.rom_info_description_missing), Loft.type.body,
                    color = if (info.description == null) Loft.colors.textSecondary else Loft.colors.textPrimary,
                    maxLines = Int.MAX_VALUE,
                )
                val details = info.details.map { (label, value) -> stringResource(label) to value }
                for (line in factLines(details)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x4)) {
                        for ((label, value) in line) RomField(label, value, Modifier.weight(1f))
                    }
                }
                val matched = facts.title?.trim()
                if (!matched.isNullOrEmpty() && !matched.equals(game.title, ignoreCase = true)) {
                    RomField(stringResource(R.string.rom_info_match), matched)
                }
                if (info.missing.isNotEmpty()) {
                    val missing = info.missing.map { stringResource(it) }.joinToString()
                    RomField(stringResource(R.string.rom_info_missing), missing, quiet = true)
                }
            }
        },
        onInput = { event -> romInfoInput(event, reading::onPad, ::edit) },
        hints = {
            listOf(
                Hint(PadButton.A, text(R.string.rom_info_edit)) { press(PadAction.Open) },
                Hint(PadButton.B, text(R.string.hint_close)) { press(PadAction.Back) },
                Hint(PadButton.X, text(R.string.place_settings)) { press(PadAction.Favourite) },
            )
        },
    ) { emptyList() }
    return page
}

@Composable
private fun RomHeading(game: Game, info: RomInfo, hue: Color, edit: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().onTap { edit() }, Arrangement.spacedBy(Space.x3), Alignment.CenterVertically,
    ) {
        LibraryPicture(game.id, listOf(MediaKind.Cover, MediaKind.Icon), Modifier.size(Size.feature, Size.feature + Space.x4)) {
            IconPlate(R.drawable.ic_disc, hue, Size.iconLg)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(Space.x1)) {
            LoftText(game.title, Loft.type.title, maxLines = Int.MAX_VALUE)
            info.release?.let { LoftText(it, Loft.type.body, maxLines = Int.MAX_VALUE) }
            info.genre?.let { LoftText(it, Loft.type.label, color = Loft.colors.textSecondary, maxLines = Int.MAX_VALUE) }
        }
        LoftIcon(R.drawable.ic_rename, tint = Loft.colors.textSecondary, description = stringResource(R.string.rom_info_edit))
    }
}

@Composable
private fun RomHistory(play: GamePlay) {
    val time = romPlaytime(play)
    if (time == null) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x2), Alignment.CenterVertically) {
            LoftIcon(R.drawable.ic_clock, tint = Loft.colors.textSecondary)
            LoftText(stringResource(R.string.rom_info_no_history), Loft.type.body, maxLines = Int.MAX_VALUE)
        }
        return
    }
    val locale = Locale.getDefault()
    val last = remember(play.lastPlayed, locale) {
        play.lastPlayedBy(System.currentTimeMillis()).takeIf { it > 0 }?.let {
            DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(it))
        }
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Space.x3)) {
        RomField(stringResource(R.string.home_playtime), time.get(), Modifier.weight(1f))
        RomField(stringResource(R.string.gp_times), play.times.toString(), Modifier.weight(1f))
        if (last != null) RomField(stringResource(R.string.gp_last), last, Modifier.weight(1f))
    }
}

@Composable
private fun RomField(label: String, value: String, modifier: Modifier = Modifier, quiet: Boolean = false) {
    Column(modifier) {
        LoftText(label, Loft.type.label, color = Loft.colors.textSecondary, maxLines = Int.MAX_VALUE)
        LoftText(value, if (quiet) Loft.type.label else Loft.type.body, maxLines = Int.MAX_VALUE,
            color = if (quiet) Loft.colors.textSecondary else Loft.colors.textPrimary)
    }
}