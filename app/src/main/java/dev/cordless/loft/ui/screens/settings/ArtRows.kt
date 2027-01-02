package dev.cordless.loft.ui.screens.settings

import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.data.scrape.KeyStatus
import dev.cordless.loft.ui.components.MenuSpec
import dev.cordless.loft.ui.components.RowItem
import dev.cordless.loft.ui.components.text
import dev.cordless.loft.ui.screens.settings.SettingsModel.Rows

enum class KeyProvider(val row: String, val checkRow: String, val removeRow: String) {
    SteamGridDb(Rows.KEY, Rows.CHECK_KEY, Rows.REMOVE_KEY),
    IiDb(Rows.IIDB_KEY, Rows.IIDB_CHECK, Rows.IIDB_REMOVE),
}

internal fun SettingsModel.artRows(): List<RowItem> = KeyProvider.entries.flatMap { keyRows(it) }

private fun SettingsModel.keyRows(provider: KeyProvider): List<RowItem> = buildList {
    val state = host.keyState(provider)
    val iiDb = provider == KeyProvider.IiDb
    // The original SteamGridDB guidance assumes that removing its key stops all art requests.
    val (explain, removeAbout) = when {
        iiDb -> R.string.iidb_explain to R.string.iidb_remove_about
        host.keyState(KeyProvider.IiDb).saved -> R.string.settings_steam_explain to R.string.settings_steam_remove_about
        else -> R.string.art_explain to R.string.art_remove_about
    }
    val (label, about) = when (state.status) {
        KeyStatus.Loading -> R.string.art_loading to if (iiDb) explain else R.string.art_about
        KeyStatus.Empty -> R.string.art_empty to explain
        KeyStatus.Saving -> R.string.art_saving to explain
        KeyStatus.Saved -> R.string.art_saved to R.string.art_check_about
        KeyStatus.Checking -> R.string.art_checking to R.string.art_check_about
        KeyStatus.Verified -> R.string.art_verified to if (iiDb) R.string.iidb_verified_about else R.string.art_verified_about
        KeyStatus.Refused -> R.string.art_refused to if (iiDb) R.string.iidb_refused_about else R.string.art_refused_about
        KeyStatus.Offline -> R.string.art_offline to R.string.art_offline_about
        KeyStatus.Unavailable -> R.string.art_retry to if (iiDb) R.string.iidb_retry_about else R.string.art_retry_about
        KeyStatus.Invalid -> R.string.art_invalid to R.string.art_invalid_about
        KeyStatus.SaveFailed -> R.string.art_failed to R.string.art_failed_about
        KeyStatus.Removing -> R.string.art_removing to removeAbout
        KeyStatus.RemoveFailed -> R.string.art_not_removed to R.string.art_not_removed_about
        KeyStatus.Removed -> R.string.art_removed to explain
        KeyStatus.StorageUnavailable -> R.string.art_locked to
            if (state.saved) R.string.art_unreadable_about else R.string.art_locked_about
    }
    add(RowItem.Action(
        provider.row, text(if (iiDb) R.string.iidb_name else R.string.art_key), text(about), R.drawable.ic_shield,
        value = text(label),
    ) { editKey(provider) })
    if (state.saved) {
        add(RowItem.Action(
            provider.checkRow, text(if (iiDb) R.string.iidb_check else R.string.art_check),
            text(R.string.art_check_about), R.drawable.ic_check,
            enabled = state.editable,
        ) {
            listOf(Section.Art).focusOn(provider.row)
            host.checkKey(provider)
            PadResult.Selected
        })
    }
    // The attribution and license remain reachable without saving a key or contacting either API.
    if (iiDb) {
        add(RowItem.Action(
            Rows.IIDB_GET, text(R.string.iidb_get), text(R.string.iidb_get_about), R.drawable.ic_external,
        ) { host.openArtLink(ArtLink.IiDbKey) })
        add(RowItem.Action(
            Rows.IIDB_SOURCE, text(R.string.iidb_source), text(R.string.iidb_source_about), R.drawable.ic_external,
        ) { host.openArtLink(ArtLink.IiDb) })
        add(RowItem.Action(
            Rows.IIDB_LICENSE, text(R.string.iidb_license), text(R.string.iidb_license_about), R.drawable.ic_external,
            value = text(R.string.iidb_license_name),
        ) { host.openArtLink(ArtLink.IiDbLicense) })
    } else {
        add(RowItem.Action(
            Rows.GET_KEY, text(R.string.art_get), text(R.string.art_get_about), R.drawable.ic_external,
        ) { host.openArtLink(ArtLink.SteamGridDbKey) })
    }
    if (state.saved) {
        add(RowItem.Action(
            provider.removeRow, text(if (iiDb) R.string.iidb_remove else R.string.art_remove), text(removeAbout), R.drawable.ic_trash,
            isDanger = true, enabled = !state.busy,
        ) {
            host.openMenu(MenuSpec(text(if (iiDb) R.string.iidb_ask else R.string.art_ask)) {
                listOf(
                    RowItem.Action("keep_key", text(R.string.art_keep), text(R.string.art_keep_about), R.drawable.ic_check) {
                        host.closeMenu()
                        PadResult.Closed
                    },
                    RowItem.Action(
                        provider.removeRow, text(R.string.art_remove), text(removeAbout), R.drawable.ic_trash,
                        isDanger = true,
                    ) {
                        host.closeMenu()
                        listOf(Section.Art).focusOn(provider.row)
                        host.removeKey(provider)
                        PadResult.Selected
                    },
                )
            })
            PadResult.Opened
        })
    }
}
