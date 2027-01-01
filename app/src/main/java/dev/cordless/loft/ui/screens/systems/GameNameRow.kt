package dev.cordless.loft.ui.screens.systems

import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.catalog.Game
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.search.typePage

/** Select on a ROM. Back returns to the same page; saving returns to the game, not the old menu title. */
internal fun gameNameRow(app: AppContainer, game: Game, back: () -> Unit): RowItem.Action? {
    val library = app.library
    if (library.isApp(game.id)) return null
    return RowItem.Action(
        "display-name", text(R.string.rom_display_name), text(R.string.game_name_about), R.drawable.ic_rename, hue = BoxHues.Look,
    ) {
        val original = library.originalGame(game.id) ?: return@Action PadResult.Edge
        val initial = library.marks.state.value.displayNames[game.id] ?: original.title
        val platform = library.systems.firstOrNull { it.id == game.systemId }?.name.orEmpty()
        var saved = false
        app.session.openMenu(typePage(
            app, initial, maxOf(initial.length, NAME_LIMIT),
            face = { name ->
                SheetFace(
                    text(R.string.rom_display_name), text(original.title), BoxHues.Look, fillsStage = true,
                    poster = { GameScene(game.id, name.ifBlank { original.title }, platform) },
                )
            },
            hint = R.string.game_name_hint, icon = R.drawable.ic_rename, refusal = R.string.game_name_gone,
            back = { if (!saved) back() }, sample = { BoxArt(game.id, R.drawable.ic_disc) },
        ) { name ->
            saved = library.setDisplayName(game.id, name)
            saved
        })
        PadResult.Opened
    }
}

private const val NAME_LIMIT = 120