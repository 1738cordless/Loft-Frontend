package dev.cordless.loft.data.scrape

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class KeyStatus {
    Loading, Empty, Saving, Saved, Checking, Verified, Refused, Offline, Unavailable,
    Invalid, SaveFailed, Removing, RemoveFailed, Removed, StorageUnavailable,
}

/** Safe for both displays. Neither the entered text nor the saved credential belongs in UI state. */
data class KeyState(val status: KeyStatus, val saved: Boolean = false) {
    val busy get() = status == KeyStatus.Loading || status == KeyStatus.Saving || status == KeyStatus.Removing
    val editable get() = !busy && status != KeyStatus.Checking && (saved || status != KeyStatus.StorageUnavailable)
}

/** Commands and state transitions run on the shared main scope. Storage and networking dispatch off it. */
class ArtAccount internal constructor(
    private val scope: CoroutineScope,
    open: suspend () -> PlayerKeys,
    private val verify: suspend (PlayerKeys) -> ScrapeProblem?,
) {
    private val current = MutableStateFlow(KeyState(KeyStatus.Loading))
    val state = current.asStateFlow()
    private lateinit var keys: PlayerKeys
    private var checking: Job? = null
    internal var beforeKeyChange: suspend () -> Unit = {}
    internal val canScrape: Boolean
        get() = current.value.let {
            it.saved && !it.busy && it.status != KeyStatus.Refused && it.status != KeyStatus.StorageUnavailable
        }

    /** No key text is ever put into an observable value, saved state or a network image request. */
    internal val artAccess = object : ScrapeAccounts {
        override suspend fun steamGridDbKey() = if (canScrape) keys.steamGridDbKey()?.takeIf { canScrape } else null
        override suspend fun iiDbKey() = if (canScrape) keys.iiDbKey()?.takeIf { canScrape } else null
        override suspend fun screenScraper(): ScreenScraperAccount? = null
    }

    init {
        scope.launch {
            try {
                keys = open()
                current.value = when (keys.load()) {
                    KeyRead.Missing -> KeyState(KeyStatus.Empty)
                    KeyRead.Unreadable -> KeyState(KeyStatus.StorageUnavailable, true)
                    is KeyRead.Present -> KeyState(KeyStatus.Saved, true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                current.value = KeyState(KeyStatus.StorageUnavailable)
            }
        }
    }

    fun save(input: String) {
        val before = current.value
        if (!before.editable) return
        current.value = before.copy(status = KeyStatus.Saving)
        scope.launch {
            val result = try {
                if (before.saved) beforeKeyChange()
                keys.save(input)
            } catch (_: SecurityException) {
                KeyResult.NotSaved
            }
            when (result) {
                KeyResult.NotAKey -> current.value = before.copy(status = KeyStatus.Invalid)
                KeyResult.NotSaved -> current.value = before.copy(status = KeyStatus.SaveFailed)
                KeyResult.Saved -> {
                    current.value = KeyState(KeyStatus.Saved, true)
                    check()
                }
            }
        }
    }

    fun check() {
        val before = current.value
        if (!before.saved || !before.editable) return
        current.value = KeyState(KeyStatus.Checking, true)
        checking = scope.launch {
            val status = try {
                withTimeoutOrNull(CHECK_TIMEOUT) {
                    if (keys.load() !is KeyRead.Present) return@withTimeoutOrNull KeyStatus.StorageUnavailable
                    when (verify(keys)) {
                        null -> KeyStatus.Verified
                        ScrapeProblem.AccountRefused -> KeyStatus.Refused
                        ScrapeProblem.Offline -> KeyStatus.Offline
                        else -> KeyStatus.Unavailable
                    }
                } ?: KeyStatus.Unavailable
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                KeyStatus.Unavailable
            }
            if (current.value.status == KeyStatus.Checking) current.value = KeyState(status, true)
        }
    }

    fun remove() {
        val before = current.value
        if (!before.saved || before.busy) return
        current.value = KeyState(KeyStatus.Removing, true)
        scope.launch {
            checking?.cancelAndJoin()
            val removed = try {
                beforeKeyChange()
                keys.remove()
            } catch (_: SecurityException) {
                false
            }
            current.value = if (removed) KeyState(KeyStatus.Removed) else KeyState(KeyStatus.RemoveFailed, true)
        }
    }

    companion object {
        private const val CHECK_TIMEOUT = 20_000L

        fun on(context: Context, main: CoroutineScope) = on(context, main, ArtPrincipal.SteamGridDb)

        internal fun on(context: Context, main: CoroutineScope, principal: ArtPrincipal): ArtAccount {
            val rules = when (principal) {
                ArtPrincipal.SteamGridDb -> HostRules("steamgriddb.com")
                ArtPrincipal.IiDb -> HostRules("iisu.network")
            }
            val http = ScrapeHttp(rules, Dispatchers.IO, Pace(500), isUnmetered = { activeConnection(context) == Connection.Free })
            return ArtAccount(main, open = {
                withContext(Dispatchers.IO) { principal.open(context.noBackupFilesDir, Dispatchers.IO) }
            }) { keys ->
                withContext(Dispatchers.IO) {
                    when (principal) {
                        ArtPrincipal.SteamGridDb -> SteamGridDb(http, rules, keys).checkKey()
                        ArtPrincipal.IiDb -> IiDb(http, rules, keys).checkKey()
                    }
                }
            }
        }
    }
}
