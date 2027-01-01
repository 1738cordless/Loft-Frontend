package dev.cordless.loft.ui.components

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalContext

/** Text that is either a string resource or a name that came from the player's device. */
@Immutable
sealed interface UiText {
    data class Res(@param:StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Raw(val value: String) : UiText

    /** Words that follow a number, which is also the first thing they print. */
    data class Count(@param:PluralsRes val id: Int, val count: Int) : UiText

    fun resolve(context: Context): String = when (this) {
        is Raw -> value
        is Res -> context.getString(id, *args.map { if (it is UiText) it.resolve(context) else it }.toTypedArray())
        is Count -> context.resources.getQuantityString(id, count, count)
    }
}

fun text(@StringRes id: Int, vararg args: Any): UiText = UiText.Res(id, args.toList())
fun text(value: String): UiText = UiText.Raw(value)
fun counted(@PluralsRes id: Int, count: Int): UiText = UiText.Count(id, count)

@Composable
@ReadOnlyComposable
fun UiText.get(): String = resolve(LocalContext.current)
