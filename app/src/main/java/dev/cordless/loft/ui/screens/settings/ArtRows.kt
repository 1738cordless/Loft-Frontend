package dev.cordless.loft.ui.screens.settings

import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.scrape.KeyStatus
import dev.cordless.loft.ui.components.BoxSpan
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.settings.SettingsModel.Rows

internal fun SettingsModel.artRows(): List<RowItem> = buildList {
    val state = host.keyState
    val (label, about) = when (state.status) {
        KeyStatus.Loading -> R.string.art_loading to R.string.art_about
        KeyStatus.Empty -> R.string.art_empty to R.string.art_explain
        KeyStatus.Saving -> R.string.art_saving to R.string.art_explain
        KeyStatus.Saved -> R.string.art_saved to R.string.art_check_about
        KeyStatus.Checking -> R.string.art_checking to R.string.art_check_about
        KeyStatus.Verified -> R.string.art_verified to R.string.art_verified_about
        KeyStatus.Refused -> R.string.art_refused to R.string.art_refused_about
        KeyStatus.Offline -> R.string.art_offline to R.string.art_offline_about
        KeyStatus.Unavailable -> R.string.art_retry to R.string.art_retry_about
        KeyStatus.Invalid -> R.string.art_invalid to R.string.art_invalid_about
        KeyStatus.SaveFailed -> R.string.art_failed to R.string.art_failed_about
        KeyStatus.Removing -> R.string.art_removing to R.string.art_remove_about
        KeyStatus.RemoveFailed -> R.string.art_not_removed to R.string.art_not_removed_about
        KeyStatus.Removed -> R.string.art_removed to R.string.art_explain
        KeyStatus.StorageUnavailable -> R.string.art_locked to
            if (state.saved) R.string.art_unreadable_about else R.string.art_locked_about
    }
    add(RowItem.Action(
        Rows.KEY, text(R.string.art_key), text(about), R.drawable.ic_shield,
        value = text(label), span = BoxSpan.Big,
    ) { if (state.editable) editKey() else PadResult.Quiet })
    if (state.saved) {
        add(RowItem.Action(
            Rows.CHECK_KEY, text(R.string.art_check), text(R.string.art_check_about), R.drawable.ic_check,
            enabled = state.editable, span = BoxSpan.Wide,
        ) {
            listOf(Section.Art).focusOn(Rows.KEY)
            host.checkKey()
            PadResult.Selected
        })
    }
    add(RowItem.Action(
        Rows.GET_KEY, text(R.string.art_get), text(R.string.art_get_about), R.drawable.ic_external,
        span = if (state.saved) BoxSpan.One else BoxSpan.Big,
    ) { host.getKey() })
    if (state.saved) {
        add(RowItem.Action(
            Rows.REMOVE_KEY, text(R.string.art_remove), text(R.string.art_remove_about), R.drawable.ic_trash,
            isDanger = true, enabled = !state.busy,
        ) {
            host.openMenu(MenuSpec(text(R.string.art_ask)) {
                listOf(
                    RowItem.Action("keep_key", text(R.string.art_keep), text(R.string.art_keep_about), R.drawable.ic_check) {
                        host.closeMenu()
                        PadResult.Closed
                    },
                    RowItem.Action(
                        Rows.REMOVE_KEY, text(R.string.art_remove), text(R.string.art_remove_about), R.drawable.ic_trash,
                        isDanger = true,
                    ) {
                        host.closeMenu()
                        listOf(Section.Art).focusOn(Rows.KEY)
                        host.removeKey()
                        PadResult.Selected
                    },
                )
            })
            PadResult.Opened
        })
    }
}
