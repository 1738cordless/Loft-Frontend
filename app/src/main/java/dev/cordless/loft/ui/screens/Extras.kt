package dev.cordless.loft.ui.screens

import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.library.FoldersPage
import dev.cordless.loft.ui.screens.library.PicturesPage
import dev.cordless.loft.ui.screens.playtime.PlayTimePage
import dev.cordless.loft.ui.screens.surprise.SurprisePage
import dev.cordless.loft.ui.screens.surprise.SurpriseShelf
import dev.cordless.loft.ui.screens.systems.HiddenPages

/** Pages about the whole library that belong to no one screen, so every screen can offer them. */
internal class Extras(private val app: AppContainer) {
    val playTime = PlayTimePage(app)
    val surprise = SurprisePage(app)
    val folders = FoldersPage(app)
    val pictures = PicturesPage(app)
    val hidden = HiddenPages(app)

    /** Goes to a platform or collection and opens it. The screen that has the shelves says how. */
    var openShelf: (shelfId: String) -> PadResult = { PadResult.Edge }

    /** Puts a platform or collection on Home, or shows where it already is. */
    var pinShelf: (shelfId: String) -> PadResult = { PadResult.Edge }

    /** Home as one grid or as shelves. Home itself says which it is and how it changes. */
    var homeIsGrid: () -> Boolean? = { null }
    var switchHome: () -> Unit = { }

    fun surpriseRow(here: SurpriseShelf? = null) = RowItem.Action(
        "surprise", text(R.string.surprise), text(R.string.surprise_about), R.drawable.ic_dice, hue = BoxHues.Look,
    ) { over { back -> surprise.open(here, back) } }

    fun playTimeRow() = RowItem.Action(
        "play time", text(R.string.time_title), text(R.string.time_about), R.drawable.ic_gauge, hue = BoxHues.Play,
    ) { over { back -> playTime.open(back) } }

    fun groupsRow() = RowItem.Action(
        "groups", text(R.string.group_kinds), text(R.string.group_kinds_about), R.drawable.ic_shelf, hue = BoxHues.Look,
    ) { over { back -> app.session.groups.open(back); PadResult.Opened } }

    fun foldersRow() = RowItem.Action(
        "folder", text(R.string.folders_title), text(R.string.folders_about), R.drawable.ic_folder, hue = BoxHues.Files,
    ) { over { back -> folders.open(back) } }

    /** Opens a page over the one on show, which comes back when it closes. */
    private fun over(open: (back: () -> Unit) -> PadResult): PadResult {
        val parent = app.session.menu
        return open { parent?.let(app.session::openMenu) }
    }
}
