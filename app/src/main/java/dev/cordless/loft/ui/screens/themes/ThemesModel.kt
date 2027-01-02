package dev.cordless.loft.ui.screens.themes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.cordless.loft.core.input.PadAction
import dev.cordless.loft.core.input.PadEvent
import dev.cordless.loft.core.input.PadHandler
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.settings.CuratedThemes
import dev.cordless.loft.core.settings.IconKind
import dev.cordless.loft.core.settings.LoftSettings
import dev.cordless.loft.core.settings.ThemeCode
import dev.cordless.loft.core.settings.ThemeRecipe
import dev.cordless.loft.core.settings.allThemes
import dev.cordless.loft.core.settings.asItCame
import dev.cordless.loft.core.settings.isChanged
import dev.cordless.loft.core.settings.keeping
import dev.cordless.loft.core.settings.originalOf
import dev.cordless.loft.core.settings.recipe
import dev.cordless.loft.core.settings.wearing
import dev.cordless.loft.ui.components.get
import dev.cordless.loft.ui.screens.systems.Cursor
import dev.cordless.loft.ui.screens.systems.LibraryView
import dev.cordless.loft.ui.screens.systems.step
import dev.cordless.loft.ui.theme.PictureColours
import kotlin.math.roundToInt

enum class PictureTarget { Top, Bottom, Both }

private val Control.Picture.target get() = when {
    both -> PictureTarget.Both
    isTop -> PictureTarget.Top
    else -> PictureTarget.Bottom
}

/** What the theme pages need from the app. Kept apart from Android so they can be tested. */
interface ThemesHost {
    /** Snapshot state, so everything redraws when it changes. */
    val saved: LoftSettings
    fun change(edit: (LoftSettings) -> LoftSettings)
    fun freshId(): String

    /** [base], or "My theme" without one, with a number behind it when that is taken. */
    fun freshName(taken: Set<String>, base: String? = null): String
    fun pickPicture(requestId: Long, target: PictureTarget): PadResult
    fun discardPicture(name: String)
    fun askName(theme: ThemeRecipe, onDone: (String) -> Unit): PadResult

    /** Asks for a theme code. [onDone] says false when it is not one. */
    fun askCode(onDone: (String) -> Boolean): PadResult
    fun showCode(theme: ThemeRecipe): PadResult

    /** Sets the accent of a theme to the colours of its own picture. */
    fun takeColours(theme: ThemeRecipe, onDone: (PictureColours?) -> Unit): PadResult
}

/** One place in the gallery: a theme to wear, or one of the ways to a new one. */
sealed interface Slot {
    val id: String

    data class Wear(val theme: ThemeRecipe) : Slot { override val id get() = theme.id }

    /** Starts from the theme in use. */
    data object New : Slot { override val id = "new" }
    data object Customize : Slot { override val id = "customize" }
    data object Code : Slot { override val id = "code" }
}

internal val GalleryActions = listOf(Slot.New, Slot.Code, Slot.Customize)

/** The action shelf always has three places. Project onto the nearest grid column and remember
 * the old column for the trip back, including a short last row or a change of display. */
private fun galleryStep(from: Cursor, count: Int, columns: Int, action: PadAction): Cursor? {
    val actions = GalleryActions.size
    val across = columns.coerceAtLeast(1)
    val grid = from.index - actions
    if (grid < 0) {
        if (action != PadAction.Down) return step(LibraryView.Grid, from, actions, actions, action)
        val column = (from.column ?: (from.index * (across - 1f) / (actions - 1)).roundToInt()).coerceIn(0, across - 1)
        return Cursor((actions + column).coerceAtMost(count - 1), column)
    }
    if (action == PadAction.Up && grid < across) {
        val target = (grid * (actions - 1f) / (across - 1).coerceAtLeast(1)).roundToInt()
        return Cursor(target, grid)
    }
    val next = step(LibraryView.Grid, Cursor(grid, from.column), count - actions, across, action) ?: return null
    return Cursor(actions + next.index, next.column)
}

/**
 * The gallery of themes and the maker behind it. The maker changes the theme it is opened on, also one of Loft's: what
 * the player changes about that is kept as their version of it, and any part of it, or all, can go back to how it came.
 * Directions only move a preview. A confirmed change is saved and shown on both screens at once.
 */
@Stable
class ThemesModel(private val host: ThemesHost) : PadHandler {
    // Resolve the full catalogue only when settings change, not per card and cursor read.
    // Older starters still resolve for day/night, codes, resets and saved edits.
    val themes: List<ThemeRecipe> by derivedStateOf {
        val saved = host.saved
        val all = saved.allThemes.associateBy { it.id }
        val starters = listOf(ThemeRecipe.KURO, ThemeRecipe.SHIRO, "sumi") + CuratedThemes.map { it.id }
        val ids = starters + saved.themes.map { it.id } + listOfNotNull(saved.theme, saved.nightTheme)
        ids.distinct().mapNotNull(all::get).map { it.clean() }
    }
    val inUse: ThemeRecipe by derivedStateOf { host.saved.recipe }

    val isNight: Boolean get() = host.saved.isNight

    /** The one that waits for the evening or the morning, when day and night have a theme each. */
    val waiting: String? get() = host.saved.run { nightTheme?.let { if (isNight) theme else it } }

    private var cursor by mutableStateOf(Cursor(0))
    val slots: List<Slot> by derivedStateOf {
        GalleryActions + themes.map(Slot::Wear)
    }
    val focus: Int get() = cursor.index.coerceIn(0, slots.lastIndex)
    val slot: Slot get() = slots[focus]

    /** Null on the places for a new theme. */
    val focused: ThemeRecipe? get() = (slot as? Slot.Wear)?.theme

    /** How many stand side by side; the view says so. */
    var columns by mutableIntStateOf(3)

    var isMaking by mutableStateOf(false)
        private set
    var tab by mutableStateOf(MakerTab.Ground)
        private set
    internal var tabDirection by mutableIntStateOf(0)
        private set
    private var line by mutableIntStateOf(0)
    // The category strip sits one step above the first setting. Keep its preview while browsing.
    val onCategories: Boolean get() = line < 0
    val rows: List<MakerRow> by derivedStateOf { rowsOf(tab, inUse, isChangedNow, host.saved.dynamicOutline, host.saved.themes) }
    val row: Int get() = line.coerceIn(0, rows.lastIndex)

    // Only the focused control and the sample see this value. The committed row owns the
    // check mark and the list of conditional controls. A refreshed row invalidates stale input.
    private data class Candidate(val source: MakerRow, val recipe: ThemeRecipe, val control: Control)
    private var pending by mutableStateOf<Candidate?>(null)
    private val candidate get() = pending?.takeIf { isMaking && !onCategories && it.source === rows[row] }
    val preview get() = candidate?.recipe ?: inUse
    val previewControl get() = candidate?.control
    val isPreviewing get() = candidate != null

    /** True for one of Loft's themes that the player made different. */
    fun isChanged(theme: ThemeRecipe) = host.saved.isChanged(theme.id)
    private val isChangedNow get() = host.saved.isChanged(inUse.id)

    /** What a row goes back to: how Loft made the theme, or the one it started from, or else how it was when the maker opened. */
    private val original: ThemeRecipe get() = originalOf(inUse.id) ?: originalOf(inUse.from) ?: opened ?: inUse
    private var opened by mutableStateOf<ThemeRecipe?>(null)

    fun isChanged(row: MakerRow) = row.isChanged(original, inUse)
    val canReset: Boolean get() = isMaking && !onCategories && isChanged(rows[row])

    /** The theme as it was when the maker opened, or as it was before Undo. */
    private var other by mutableStateOf<ThemeRecipe?>(null)
    val isChanged: Boolean get() = other.let { it != null && it.copy(name = inUse.name) != inUse }

    /** The theme that was in use before a copy of it was made, while nothing about the copy has changed. */
    private var untouched: Pair<String, ThemeRecipe>? = null

    fun arrive() {
        pending = null
        isMaking = false
        if (!isSentToMaker) return focusOn(0)
        openMaker(inUse)
        if (startOnOutline) {
            tab = MakerTab.Shape
            // Glass and transparent themes have extra rows. Never assume a fixed index.
            line = rows.indexOfFirst { it.id == "cursor" }.coerceAtLeast(0)
        }
    }

    /** True while the maker was asked for from somewhere else, where leaving it leads back to. */
    var isSentToMaker by mutableStateOf(false)
        private set

    private var startOnOutline = false
    private var returnAfterSave: (() -> Unit)? = null

    /** A one-visit shortcut to the active theme, optionally straight to its outline controls. */
    fun sendToMaker(outline: Boolean = false, onSave: (() -> Unit)? = null) {
        isSentToMaker = true
        startOnOutline = outline
        returnAfterSave = onSave
    }

    fun left() {
        pending = null
        // Keep the outgoing editor on screen for the transition, not a flash of the gallery.
        if (isMaking && (!isSentToMaker || untouched != null)) finish()
        isSentToMaker = false
        startOnOutline = false
        returnAfterSave = null
    }

    fun focusOn(index: Int) {
        cursor = Cursor(index)
    }

    private fun focusOn(id: String) {
        val index = slots.indexOfFirst { it is Slot.Wear && it.id == id }
        // Re-selecting the same card must not forget the column above a short last row.
        if (index == cursor.index) return
        focusOn(if (index >= 0) index else slots.indexOf(Slot.Customize))
    }

    override fun onPad(event: PadEvent): PadResult = if (isMaking) make(event) else browse(event)

    /** A press wears the focused theme. A second press opens the maker. */
    fun open(): PadResult = when (val here = slot) {
        is Slot.Wear -> if (here.id == inUse.id) customise(here.theme) else {
            host.change { it.wearing(here.id) }
            focusOn(here.id)
            PadResult.Selected
        }
        Slot.New -> customise(inUse, copy = true)
        Slot.Customize -> openMaker(inUse)
        Slot.Code -> host.askCode { typed ->
            ThemeCode.read(typed)?.let {
                startWith(it)
                true
            } ?: false
        }
    }

    /** A new theme that is worth keeping even if nothing more is changed about it. */
    private fun startWith(recipe: ThemeRecipe): PadResult {
        val own = recipe.clean().copy(id = host.freshId(), name = nameFor(recipe.name.ifBlank { null }))
        untouched = null
        host.change { it.keeping(own).wearing(own.id) }
        return openMaker(own)
    }

    private fun nameFor(base: String?) = host.freshName(host.saved.themes.mapTo(mutableSetOf()) { it.name }, base)

    private fun browse(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up, PadAction.Down, PadAction.Left, PadAction.Right -> {
            val next = galleryStep(Cursor(focus, cursor.column), slots.size, columns, event.action)
            if (next == null) PadResult.Edge else {
                cursor = next
                PadResult.Moved
            }
        }
        PadAction.Open -> if (event.isRepeat) PadResult.Quiet else open()
        PadAction.Options -> if (event.isRepeat) PadResult.Quiet else focused?.let { customise(it) } ?: open()
        else -> PadResult.Ignored
    }


    /** Opens the maker on [theme] itself, or on a [copy] of it. */
    fun customise(theme: ThemeRecipe, copy: Boolean = false): PadResult {
        if (!copy) {
            untouched = null
            host.change { it.wearing(theme.id) }
            return openMaker(theme)
        }
        val before = inUse.id
        val own = copyOf(theme)
        untouched = before to own
        host.change { it.keeping(own).wearing(own.id) }
        return openMaker(own)
    }

    /** Keeps the theme in use under a name of its own, and one of Loft's goes back to how it came. */
    private fun saveAsNew(): PadResult {
        val now = inUse
        val own = copyOf(now)
        untouched = null
        if (!now.isOwn) invalidatePictures(now.id)
        host.change { it.keeping(own).wearing(own.id).asItCame(now.id) }
        focusOn(own.id)
        opened = own.clean()
        other = own.clean()
        host.askName(own) { name -> edit(own.id) { it.copy(name = name.trim()) } }
        return PadResult.Opened
    }

    /** Undoes everything about one of Loft's themes. In the maker, Undo brings it back. */
    fun reset(theme: ThemeRecipe): PadResult {
        pending = null
        if (!host.saved.isChanged(theme.id)) return PadResult.Edge
        invalidatePictures(theme.id)
        if (isMaking && theme.id == inUse.id) {
            other = inUse
            line = 0
        }
        host.change { it.asItCame(theme.id) }
        return PadResult.WentBack
    }

    private fun openMaker(own: ThemeRecipe): PadResult {
        pending = null
        focusOn(own.id)
        other = own.clean()
        opened = own.clean()
        tab = MakerTab.Ground
        tabDirection = 0
        line = 0
        isMaking = true
        return PadResult.Opened
    }

    /** Wears [theme] in the evening from now on. Null ends that, and what is worn now stays. */
    fun wearAtNight(theme: ThemeRecipe?) = host.change {
        if (theme != null) it.copy(nightTheme = theme.id) else it.copy(theme = it.recipe.id, nightTheme = null)
    }

    val hasNight: Boolean get() = host.saved.nightTheme != null
    fun isForNight(theme: ThemeRecipe) = host.saved.nightTheme == theme.id

    fun duplicate(theme: ThemeRecipe) {
        val copy = copyOf(theme)
        host.change { it.copy(themes = it.themes + copy) }
        focusOn(copy.id)
    }

    fun rename(theme: ThemeRecipe): PadResult = host.askName(theme) { name -> edit(theme.id) { it.copy(name = name.trim()) } }

    /** A theme that is worn makes room for Loft's own light or dark one, whichever is closer to it. */
    fun delete(theme: ThemeRecipe) {
        if (!theme.isOwn) return
        invalidatePictures(theme.id)
        host.change {
            val instead = if (theme.dark) ThemeRecipe.KURO else ThemeRecipe.SHIRO
            it.copy(
                theme = if (it.theme == theme.id) instead else it.theme, nightTheme = if (it.nightTheme == theme.id) instead else it.nightTheme,
                themes = it.themes.filterNot { own -> own.id == theme.id },
            )
        }
        focusOn(focus.coerceAtMost(slots.lastIndex))
    }

    private data class PictureRequest(val themeId: String, val target: PictureTarget, val matchColours: Boolean)
    private val pendingPictures = mutableMapOf<Long, PictureRequest>()
    private var nextRequest = 0L

    private fun requestPicture(target: PictureTarget, matchColours: Boolean = false): PadResult {
        val id = inUse.id
        val requestId = ++nextRequest
        val result = host.pickPicture(requestId, target)
        if (result == PadResult.Opened) {
            invalidatePictures(id, target)
            pendingPictures[requestId] = PictureRequest(id, target, matchColours)
        }
        return result
    }

    // A shared pick writes both screens and the palette together. Either screen can supersede it.
    private fun invalidatePictures(id: String, target: PictureTarget = PictureTarget.Both) {
        pendingPictures.values.removeAll { request ->
            request.themeId == id && (target == PictureTarget.Both || request.target == PictureTarget.Both || request.target == target)
        }
    }

    // Check after both the copy and colour extraction, even when focus has moved to another theme.
    fun pictureReady(requestId: Long, name: String, colours: PictureColours? = null) {
        val request = pendingPictures.remove(requestId)
        if (request == null) {
            if (host.saved.themes.none { name in it.pictures }) host.discardPicture(name)
            return
        }
        fun applyTo(theme: ThemeRecipe) = when (request.target) {
            PictureTarget.Top -> theme.copy(topPicture = name)
            PictureTarget.Bottom -> theme.copy(bottomPicture = name)
            PictureTarget.Both -> {
                // Keep the original ground underneath for removal or a one-screen edit.
                val base = colours?.takeIf { request.matchColours }?.let { it.on(theme).copy(dark = it.isDark, icons = IconKind.Accent) } ?: theme
                base.copy(topPicture = name, bottomPicture = name, pattern = theme.pattern, fill = theme.fill)
            }
        }
        if (isMaking && inUse.id == request.themeId) put(applyTo(inUse)) else edit(request.themeId, ::applyTo)
    }

    private fun copyOf(theme: ThemeRecipe) =
        theme.clean().copy(id = host.freshId(), name = nameFor(theme.name.takeIf { !theme.isOwn && it.isNotEmpty() }), from = if (theme.isOwn) theme.from else theme.id)

    private fun edit(id: String, change: (ThemeRecipe) -> ThemeRecipe) = host.change { saved ->
        saved.allThemes.firstOrNull { it.id == id }?.let { saved.keeping(change(it).copy(id = id)) } ?: saved
    }

    private fun make(event: PadEvent): PadResult = when (event.action) {
        PadAction.Up -> if (onCategories) PadResult.Edge else moveTo(row - 1)
        PadAction.Down -> moveTo(if (onCategories) 0 else row + 1)
        PadAction.Left -> if (onCategories) show(tab.ordinal - 1) else turn(-1, event.isRepeat)
        PadAction.Right -> if (onCategories) show(tab.ordinal + 1) else turn(1, event.isRepeat)
        PadAction.Open -> if (event.isRepeat) PadResult.Quiet else if (onCategories) moveTo(0) else press()
        PadAction.Options -> if (event.isRepeat) PadResult.Quiet else if (onCategories) PadResult.Edge else restoreRow()
        PadAction.PrevPage -> if (event.isRepeat) PadResult.Quiet else undo()
        PadAction.NextPage -> if (event.isRepeat) PadResult.Quiet else save()
        PadAction.PrevTab -> show(tab.ordinal - 1)
        PadAction.NextTab -> show(tab.ordinal + 1)
        // Sent here from somewhere else, the way back leads there and not to the gallery.
        PadAction.Back -> when {
            event.isRepeat -> PadResult.Quiet
            isPreviewing -> { pending = null; PadResult.WentBack }
            isSentToMaker -> PadResult.Ignored
            else -> finish()
        }
        else -> PadResult.Ignored
    }

    private fun moveTo(next: Int): PadResult {
        if (next !in -1..rows.lastIndex) return PadResult.Edge
        pending = null
        line = next
        return PadResult.Moved
    }

    fun show(next: Int, keepCategories: Boolean = onCategories): PadResult {
        val target = MakerTab.entries.getOrNull(next) ?: return PadResult.Edge
        pending = null
        tabDirection = next.compareTo(tab.ordinal)
        tab = target
        line = if (keepCategories) -1 else 0
        return PadResult.TabChanged
    }

    private fun turn(by: Int, isFast: Boolean): PadResult {
        val next = (previewControl ?: rows[row].control).turned(by, isFast) ?: return PadResult.Edge
        return previewChoice(next)
    }

    private fun previewChoice(control: Control): PadResult {
        val next = when (control) {
            is Control.Switch -> control.set(control.isOn)
            is Control.Pick -> control.set(control.selected)
            is Control.Steps -> control.set(control.value)
            is Control.Wheel -> control.set(control.value)
            else -> return PadResult.Edge
        }
        pending = if (next == inUse) null else Candidate(rows[row], next, control)
        return PadResult.Moved
    }

    private fun press(): PadResult {
        candidate?.let {
            commitControl(it.recipe)
            return PadResult.Selected
        }
        return activate(rows[row].control)
    }

    private fun activate(control: Control): PadResult = when (control) {
        is Control.Pick -> previewChoice(control.copy(selected = (control.selected + 1) % control.options.size))
        is Control.Steps, is Control.Wheel -> if (row == rows.lastIndex) PadResult.Selected else moveTo(row + 1)
        is Control.Picture -> requestPicture(control.target)
        is Control.Name -> rename(inUse)
        is Control.Code -> host.showCode(inUse)
        is Control.Do -> when (control.deed) {
            Deed.Reset -> reset(inUse)
            Deed.SaveAsNew -> saveAsNew()
            Deed.Save -> save()
            Deed.Picture -> requestPicture(PictureTarget.Both, matchColours = true)
            Deed.ClearMedia -> {
                invalidatePictures(inUse.id)
                put(inUse.copy(topPicture = null, bottomPicture = null))
                PadResult.WentBack
            }
        }
        is Control.FromPicture -> {
            val id = inUse.id
            host.takeColours(inUse) { found -> if (found != null) edit(id) { it.copy(near = found.near, far = found.far, vivid = found.vivid) } }
        }
        is Control.Switch -> {
            commitControl(control.set(!control.isOn))
            PadResult.Selected
        }
    }

    /** For touch: the row and what was chosen in it. */
    fun set(index: Int, next: ThemeRecipe?): PadResult {
        if (!isMaking || index !in rows.indices || (next != null && next.id != inUse.id)) return PadResult.Edge
        if (line != index) pending = null
        line = index
        if (next == null) return press()
        commitControl(next)
        return PadResult.Selected
    }

    val isOnPicture: Boolean get() = rows[row].control is Control.Picture

    /** Only the row in focus goes back to how it came, and a picture goes away again. */
    private fun restoreRow(): PadResult {
        val row = rows[row]
        if (!isChanged(row)) return PadResult.Edge
        if (row.control is Control.Picture) invalidatePictures(inUse.id, row.control.target)
        put(row.take(original, inUse))
        return PadResult.WentBack
    }

    /** Back to how the theme was, and with the next press forward again. */
    private fun undo(): PadResult {
        val back = other ?: return PadResult.Edge
        if (!isChanged) return PadResult.Edge
        val now = inUse
        invalidatePictures(now.id)
        put(back.copy(name = now.name))
        other = now
        return PadResult.WentBack
    }

    private fun commitControl(next: ThemeRecipe) {
        if (rows[row].id == "link" && next.screensLinked != inUse.screensLinked) invalidatePictures(inUse.id)
        put(next)
    }

    private fun put(next: ThemeRecipe) {
        pending = null
        // Conditional controls can appear above the one being edited (reset, tint, glass, colours).
        val anchor = if (onCategories) null else rows[row].id
        edit(inUse.id) { next }
        if (anchor != null) {
            val index = rows.indexOfFirst { it.id == anchor }
            line = when {
                index >= 0 -> index
                tab == MakerTab.Ground -> 0
                anchor.startsWith("outline") || anchor == "savedColours" -> rows.indexOfFirst { it.id == "outlineMode" }.coerceAtLeast(0)
                else -> row
            }
        }
    }

    /** Save confirms the choice under the cursor and also keeps an unmodified copy. */
    private fun save(): PadResult {
        candidate?.let { commitControl(it.recipe) }
        untouched = null
        returnAfterSave?.let { back -> back(); return PadResult.WentBack }
        return finish()
    }

    /** Leaves the maker. A copy nobody changed anything about is not kept. */
    fun finish(): PadResult {
        pending = null
        isMaking = false
        untouched?.let { (before, copy) ->
            if (inUse == copy.clean()) {
                invalidatePictures(copy.id)
                host.change { it.copy(themes = it.themes.filterNot { own -> own.id == copy.id }).wearing(before) }
            }
        }
        untouched = null
        focusOn(inUse.id)
        return PadResult.WentBack
    }
}
