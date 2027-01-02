package dev.cordless.loft.core.input

import android.view.KeyEvent
import dev.cordless.loft.core.settings.GlyphStyle

/** What a button means. Screens only ever see these, never key codes. */
enum class PadAction {
    Up, Down, Left, Right,
    Open, Back, Options, Favourite,
    PrevTab, NextTab, PrevPage, NextPage,
    Menu, Sort, Swap;

    val isDirection get() = this <= Right
}

data class PadEvent(val action: PadAction, val isRepeat: Boolean = false, val isHold: Boolean = false)

/** What a press did. The shell turns this into exactly one sound and one haptic. */
enum class PadResult {
    /** Not for me: let the shell decide. */
    Ignored,

    /** Handled, silently. */
    Quiet,
    Moved, Edge, Selected, Opened, Closed, WentBack, TabChanged,
    ToggledOn, ToggledOff, EditOn, EditOff, Swapped, Launched, Failed,
}

fun interface PadHandler {
    fun onPad(event: PadEvent): PadResult
}

/** Only gamepad X/Y reports vary. Confirm, Back and keyboard shortcuts are positional. */
fun padActionFor(keyCode: Int, profile: GlyphStyle = GlyphStyle.Xbox, nintendoLetters: Boolean = false): PadAction? = when (keyCode) {
    KeyEvent.KEYCODE_DPAD_UP -> PadAction.Up
    KeyEvent.KEYCODE_DPAD_DOWN -> PadAction.Down
    KeyEvent.KEYCODE_DPAD_LEFT -> PadAction.Left
    KeyEvent.KEYCODE_DPAD_RIGHT -> PadAction.Right
    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_SPACE -> PadAction.Open
    KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_ESCAPE -> PadAction.Back
    KeyEvent.KEYCODE_BUTTON_Y -> if (nintendoLetters && profile == GlyphStyle.Nintendo) PadAction.Favourite else PadAction.Options
    KeyEvent.KEYCODE_BUTTON_X -> if (nintendoLetters && profile == GlyphStyle.Nintendo) PadAction.Options else PadAction.Favourite
    KeyEvent.KEYCODE_X -> PadAction.Options
    KeyEvent.KEYCODE_Y -> PadAction.Favourite
    KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_Q -> PadAction.PrevTab
    KeyEvent.KEYCODE_BUTTON_R1, KeyEvent.KEYCODE_E -> PadAction.NextTab
    KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_PAGE_UP -> PadAction.PrevPage
    KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_PAGE_DOWN -> PadAction.NextPage
    KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_M -> PadAction.Menu
    KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_S -> PadAction.Sort
    else -> null
}
