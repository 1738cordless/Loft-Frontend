package dev.cordless.loft.ui.screens.themes

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.core.settings.MoreThemes
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.ui.components.BoxHues
import dev.cordless.loft.ui.components.Hint
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.PadButton
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.SheetFace
import dev.cordless.loft.ui.components.ThemePicture
import dev.cordless.loft.ui.components.UiText
import dev.cordless.loft.ui.components.arrive
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.components.title
import dev.cordless.loft.ui.screens.home.widgets.PhotoPicker
import dev.cordless.loft.ui.screens.home.widgets.PictureProblem
import dev.cordless.loft.ui.screens.home.widgets.PictureRoom
import dev.cordless.loft.ui.screens.search.typePage
import dev.cordless.loft.ui.shell.LoftScreen
import dev.cordless.loft.ui.shell.Nameplate
import dev.cordless.loft.ui.shell.Place
import dev.cordless.loft.ui.theme.PictureColours
import dev.cordless.loft.ui.theme.coloursOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Every theme to choose from, and the maker that changes any of them. */
class ThemesScreen(private val app: AppContainer) : LoftScreen {
    private val photos = PhotoPicker(app, films = true) { ask, uri ->
        val side = ask.substringBefore(':')
        val requestId = ask.substringAfter(':').toLong()
        app.themePictures.bring(uri, side, PictureRoom.Ground) { name ->
            if (side == START) {
                app.main.launch { model.pictureReady(requestId, name, coloursIn(name)) }
            } else model.pictureReady(requestId, name)
        }
    }

    /** Call this right before going to [Place.Themes]: it then opens in the maker, on the theme in use, and Back leads back. */
    fun customize() = if (app.session.place == Place.Settings) customizeCurrent() else model.sendToMaker()

    /** Settings shortcuts return there on Save as well as Back, without visiting the gallery. */
    internal fun customizeCurrent() = model.sendToMaker { app.session.go(Place.Settings) }

    internal fun customizeOutline() = model.sendToMaker(outline = true) { app.session.go(Place.Settings) }

    /** Read from a small copy, which holds all the colours that matter. */
    private suspend fun coloursIn(name: String): PictureColours? = withContext(Dispatchers.IO) {
        val small = app.themePictures.small(name, SMALL) ?: return@withContext null
        coloursOf(IntArray(small.width * small.height).also { small.getPixels(it, 0, small.width, 0, 0, small.width, small.height) })
    }
    private val model: ThemesModel = ThemesModel(Host())

    override val nameplate: Nameplate
        get() = if (model.isMaking) Nameplate(model.inUse.title) else Nameplate(text(R.string.place_themes))

    /** The hands need the room: a whole theme with its name, or at least two rows of the maker. */
    override val singleStageShare get() = 0.32f

    override val hints: List<Hint>
        get() = if (model.isMaking) {
            val action = if (model.isPreviewing) R.string.theme_apply else if (model.onCategories) R.string.hint_select else when (model.rows[model.row].control) {
                is Control.Pick -> R.string.theme_cycle
                is Control.Wheel, is Control.Steps -> R.string.hint_next
                else -> R.string.hint_select
            }
            listOfNotNull(
                hint(PadButton.A, action, PadAction.Open),
                hint(PadButton.Y, if (model.isOnPicture) R.string.theme_remove else R.string.theme_restore, PadAction.Options).takeIf { model.canReset },
                hint(PadButton.L2, R.string.theme_undo, PadAction.PrevPage).takeIf { model.isChanged },
            )
        } else {
            val theme = model.focused
            val isWorn = theme?.id == model.inUse.id
            listOfNotNull(
                hint(PadButton.A, if (isWorn || model.slot == Slot.Customize) R.string.theme_customise else if (theme == null) R.string.start_use else R.string.theme_use, PadAction.Open),
                hint(PadButton.Y, R.string.theme_customise, PadAction.Options).takeIf { theme != null && !isWorn },
                hint(PadButton.B, R.string.hint_back, PadAction.Back),
            )
        }

    private fun hint(button: PadButton, words: Int, action: PadAction) = Hint(button, text(words)) { app.focus.press(action) }

    override fun onPad(event: PadEvent) = model.onPad(event)
    override fun onEnter() = model.arrive()
    override fun onLeave() {
        model.left()
        listOf(TOP, BOTTOM, START).forEach(app.themePictures::clearProblem)
    }

    /** A few words about a picture that is being copied or could not be used. */
    private fun noteOn(control: Control): UiText? {
        if (control is Control.Switch && !control.isOn) {
            when (model.tab) {
                MakerTab.Top -> return text(R.string.theme_link_from_top)
                MakerTab.Bottom -> return text(R.string.theme_link_from_bottom)
                else -> Unit
            }
        }
        val side = when {
            control is Control.Picture && control.both -> START
            control is Control.Picture -> if (control.isTop) TOP else BOTTOM
            control is Control.Do && control.deed == Deed.Picture -> START
            else -> return null
        }
        if (app.themePictures.isBusy(side)) return text(R.string.home_picture_copying)
        return when (app.themePictures.problemOf(side)) {
            PictureProblem.TooBig -> text(R.string.theme_picture_too_big)
            PictureProblem.Unreadable -> text(R.string.home_picture_unreadable)
            PictureProblem.NoPicker -> text(R.string.home_picture_no_picker)
            null -> null
        }
    }

    /** Select: what else can be done with the theme in focus. */
    override fun details(): MenuSpec? {
        val theme = (if (model.isMaking) model.inUse else model.focused) ?: return null
        return MenuSpec({ faceOf(theme) }) {
            listOfNotNull(
                action("customise", R.string.theme_customise, R.drawable.ic_palette) { model.customise(theme) }.takeIf { !model.isMaking },
                action("reset", R.string.theme_reset, R.drawable.ic_reset, value = R.string.theme_reset_about) { model.reset(theme) }.takeIf { model.isChanged(theme) },
                when {
                    model.isForNight(theme) -> null
                    else -> action("night", R.string.theme_night_on, R.drawable.ic_clock, value = R.string.theme_night_about) {
                        model.wearAtNight(theme)
                        PadResult.ToggledOn
                    }
                },
                action("day", R.string.theme_night_off, R.drawable.ic_check) {
                    model.wearAtNight(null)
                    PadResult.ToggledOff
                }.takeIf { model.hasNight },
                action("share", R.string.theme_share, R.drawable.ic_external) { showCode(theme) },
                action("rename", R.string.theme_rename, R.drawable.ic_rename) { model.rename(theme) }.takeIf { theme.isOwn },
                action("copy", R.string.theme_copy, R.drawable.ic_plus) {
                    model.duplicate(theme)
                    PadResult.Selected
                }.takeIf { !model.isMaking },
                action("delete", R.string.theme_delete, R.drawable.ic_trash, isDanger = true) { askDelete(theme) }.takeIf { theme.isOwn && !model.isMaking },
            )
        }
    }

    private fun faceOf(theme: ThemeRecipe) =
        SheetFace(theme.title, text(R.string.place_themes), fillsStage = true, poster = { ThemesStage(model, null, Modifier.fillMaxSize()) })

    /** The code of a theme, large enough to read across a table. */
    private fun showCode(theme: ThemeRecipe): PadResult {
        val code = theme.shareCode()
        app.session.openMenu(MenuSpec({
            SheetFace(text(R.string.theme_code), theme.title, fillsStage = true, poster = { CodePoster(theme, code) })
        }) {
            listOf(
                RowItem.Action("copy", text(R.string.theme_share_copy), text(code), R.drawable.ic_check, hue = BoxHues.Look) {
                    app.context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(code, code))
                    app.session.dismissPages()
                    PadResult.ToggledOn
                },
            )
        })
        return PadResult.Opened
    }

    private fun action(id: String, name: Int, icon: Int, isDanger: Boolean = false, value: Int? = null, run: () -> PadResult) =
        RowItem.Action(id, text(name), value?.let { text(it) }, icon, hue = BoxHues.Look, isDanger = isDanger) {
            app.session.dismissPages()
            run()
        }

    private fun askDelete(theme: ThemeRecipe): PadResult {
        app.session.openMenu(MenuSpec({ faceOf(theme).let { SheetFace(text(R.string.theme_delete_ask), theme.title, fillsStage = true, poster = it.poster) } }) {
            listOf(
                // The safe answer comes first, so a stray A changes nothing.
                action("keep", R.string.theme_keep, R.drawable.ic_check) { PadResult.Closed },
                action("delete", R.string.theme_delete, R.drawable.ic_trash, isDanger = true) {
                    model.delete(theme)
                    PadResult.ToggledOff
                },
            )
        })
        return PadResult.Opened
    }

    @Composable
    override fun Stage(modifier: Modifier) {
        val sample = if (model.isMaking && (model.tab == MakerTab.Layout || model.tab == MakerTab.Top)) rememberSample(app.library) else null
        ThemesStage(model, sample, modifier)
    }

    @Composable
    override fun Hands(modifier: Modifier) {
        photos.Register()
        ThemesHands(model, app.session::finish, app.focus::press, ::noteOn, modifier)
    }

    private inner class Host : ThemesHost {
        override var saved by mutableStateOf(app.settings.state.value)
            private set

        init {
            app.main.launch { app.settings.state.collect { saved = it } }
        }

        override fun change(edit: (LoftSettings) -> LoftSettings) {
            app.settings.update(edit)
            saved = app.settings.state.value
        }

        override fun freshId() = "own-" + System.currentTimeMillis().toString(36)

        override fun freshName(taken: Set<String>, base: String?): String {
            val first = base ?: app.context.getString(R.string.theme_unnamed)
            // A copy of one of Loft's themes gets a number at once, or two would have the same name.
            if (first !in taken && MoreThemes.none { it.name == first }) return first
            return generateSequence(2) { it + 1 }.map { app.context.getString(R.string.theme_numbered, first, it) }.first { it !in taken }
        }

        override fun takeColours(theme: ThemeRecipe, onDone: (PictureColours?) -> Unit): PadResult {
            val picture = theme.topPicture ?: theme.bottomPicture ?: return PadResult.Edge
            app.main.launch { onDone(coloursIn(picture)) }
            return PadResult.Selected
        }

        override fun showCode(theme: ThemeRecipe): PadResult = this@ThemesScreen.showCode(theme)

        /** Typed letter by letter, or taken from the clipboard when it holds one. */
        override fun askCode(onDone: (String) -> Boolean): PadResult {
            fun type(): PadResult {
                app.session.openMenu(
                    typePage(
                        app, "", LONGEST_CODE, { SheetFace(text(R.string.theme_code), hue = BoxHues.Look, fillsStage = true, poster = { _ -> TypedCode(it) }) }, R.string.theme_code, R.drawable.ic_external,
                        refusal = R.string.start_code_wrong, back = {}, sample = {}, save = onDone,
                    ),
                )
                return PadResult.Opened
            }
            app.session.openMenu(MenuSpec({ SheetFace(text(R.string.theme_code), text(R.string.start_code_about), BoxHues.Look) }) {
                listOf(
                    action("type", R.string.start_code_type, R.drawable.ic_rename) { type() },
                    action("paste", R.string.start_code_paste, R.drawable.ic_download) {
                        val held = app.context.getSystemService(ClipboardManager::class.java).primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
                        if (held != null && held.length <= LONGEST_CODE * 2 && onDone(held.toString())) PadResult.Selected else type()
                    },
                )
            })
            return PadResult.Opened
        }

        override fun pickPicture(requestId: Long, target: PictureTarget): PadResult {
            val side = when (target) {
                PictureTarget.Top -> TOP
                PictureTarget.Bottom -> BOTTOM
                PictureTarget.Both -> START
            }
            app.themePictures.clearProblem(side)
            if (photos.open("$side:$requestId")) return PadResult.Opened
            app.themePictures.report(side, PictureProblem.NoPicker)
            return PadResult.Failed
        }

        override fun discardPicture(name: String) {
            // Only the fresh private copy, never a whole-store sweep while other imports are running.
            app.io.launch { app.themePictures.file(name).delete() }
        }

        override fun askName(theme: ThemeRecipe, onDone: (String) -> Unit): PadResult {
            app.session.openMenu(
                typePage(
                    app, theme.name, ThemeRecipe.LONGEST_NAME, { faceOf(theme.copy(name = it)) }, R.string.theme_name, R.drawable.ic_rename,
                    refusal = null, back = {}, sample = { ThemePicture(theme) },
                ) { name -> name.isNotBlank().also { if (it) onDone(name) } },
            )
            return PadResult.Opened
        }
    }

    private companion object {
        const val TOP = "top"
        const val BOTTOM = "bottom"
        const val START = "start"

        /** Room for every group and the lines between them. */
        const val LONGEST_CODE = 40

        /** Pixels along the shorter side. */
        const val SMALL = 48
    }
}
