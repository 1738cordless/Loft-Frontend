package dev.cordless.loft.core.update

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Updates only come from GitHub, over https. A build made to test against a local server has a plain
 * http feed; only then is that one host allowed as well.
 */
class AddressRules(private val feed: HttpUrl) {
    private val testHost = feed.host.takeUnless { feed.isHttps }

    /** Where a release may say its files are. */
    fun allowsFile(address: String): Boolean {
        val url = address.toHttpUrlOrNull() ?: return false
        return (url.isSafe && url.host == "github.com") || url.host == testHost
    }

    /** Every request that really leaves the device, redirects included. */
    fun allowsRequest(url: HttpUrl): Boolean = when {
        url.host == testHost -> true
        !url.isSafe -> false
        else -> url.host == feed.host || url.host == "github.com" || url.host.endsWith(".githubusercontent.com")
    }

    private val HttpUrl.isSafe get() = isHttps && username.isEmpty() && password.isEmpty()
}
