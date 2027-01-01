package dev.cordless.loft.ui.components

import dev.cordless.loft.AppContainer
import dev.cordless.loft.R
import dev.cordless.loft.core.input.PadResult
import dev.cordless.loft.core.launch.AppRef
import dev.cordless.loft.core.launch.requestAppUninstall
import dev.cordless.loft.data.library.AppGame
import dev.cordless.loft.data.scrape.ArtworkTarget

/** A stable launcher component, independent of pin position, label and Android category. */
internal fun AppRef.pinArtwork() = ArtworkTarget("androidapps", label, AppGame("androidapps", this).id)

internal fun appArtworkRow(app: AppContainer, ref: AppRef) = RowItem.Action(
    "pin artwork", text(R.string.systems_artwork), text(R.string.find_one_help), R.drawable.ic_art, goesDeeper = true,
) {
    val parent = app.session.menu
    app.session.artwork.item(ref.pinArtwork()) { parent?.let(app.session::openMenu) }
    PadResult.Opened
}

internal fun uninstallRow(app: AppContainer, ref: AppRef) = RowItem.Action(
    "uninstall", text(R.string.android_uninstall), icon = R.drawable.ic_trash, isDanger = true,
    enabled = ref.packageName != app.context.packageName,
) {
    app.session.dismissPages()
    requestAppUninstall(app, ref)
}
