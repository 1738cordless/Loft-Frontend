package dev.cordless.loft.core.display

import androidx.compose.runtime.mutableStateMapOf

/** A paired panel can be covered by another app. Track visible windows, not input focus:
 * Android may focus just one of the two. Tokens distinguish overlapping activity lifetimes. */
internal class LoftWindows {
    private val visible = mutableStateMapOf<Any, Int>()

    fun started(owner: Any, display: Int) { visible[owner] = display }
    fun stopped(owner: Any) { visible.remove(owner) }
    fun moved(owner: Any, display: Int) {
        if (owner in visible) started(owner, display)
    }

    fun canChoose(roles: ScreenRoles): Boolean =
        roles.stageId in visible.values && roles.handsId?.let { it in visible.values } == true

    fun receivesLight(roles: ScreenRoles, display: Int): Boolean = display == roles.stageId && canChoose(roles)

    fun quickDisplay(roles: ScreenRoles, swapped: Boolean): Int? {
        val lower = if (swapped) roles.stageId else roles.handsId ?: roles.stageId
        return lower.takeIf { it in visible.values } ?: roles.otherThan(lower)?.takeIf { it in visible.values }
    }
}
