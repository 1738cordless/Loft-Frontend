package dev.cordless.loft.core.update

import android.content.Context
import android.os.Build
import dev.cordless.loft.BuildConfig
import dev.cordless.loft.core.settings.JsonStore
import dev.cordless.loft.core.settings.LoftSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlin.coroutines.CoroutineContext

/** What an [Updater] is made of. Tests build their own. */
internal class UpdaterParts(
    val app: InstalledApp,
    val io: CoroutineContext,
    val store: UpdateStore,
    val platform: UpdatePlatform,
    val folder: UpdateFolder,
    val feed: ReleaseFeed,
    val downloader: ApkDownloader,
)

internal fun updaterParts(context: Context, io: CoroutineScope, settings: JsonStore<LoftSettings>): UpdaterParts {
    val app = InstalledApp(
        context.packageName, BuildConfig.UPDATE_CHANNEL, BuildConfig.VERSION_CODE.toLong(),
        BuildConfig.VERSION_NAME, Build.VERSION.SDK_INT,
    )
    val background = io.coroutineContext.minusKey(Job)
    val address = BuildConfig.UPDATE_FEED.toHttpUrl()
    val rules = AddressRules(address)
    // Building the client reads certificates from disk, so it waits for the first request.
    val requests = UpdateRequests(lazy { updateClient(rules) }, background)
    return UpdaterParts(
        app, background,
        SavedUpdateStore(context, settings, io),
        AndroidUpdatePlatform(context),
        UpdateFolder(context.filesDir.resolve("updates")),
        ReleaseFeed(address, app, rules, requests),
        ApkDownloader(requests),
    )
}
