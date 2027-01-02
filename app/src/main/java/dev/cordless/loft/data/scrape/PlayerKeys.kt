package dev.cordless.loft.data.scrape

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import dev.cordless.loft.core.storage.replaceFile
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.coroutines.CoroutineContext

enum class KeyResult {
    Saved,

    /** Empty, too long, or with signs in it that no key has. */
    NotAKey,

    /** It could not be encrypted or written. It is never written without encryption. */
    NotSaved,
}

/** Encrypts small things so that only this device can read them. Null when that does not work. */
interface Sealer {
    fun seal(content: ByteArray): ByteArray?
    fun open(sealed: ByteArray): ByteArray?
}

internal sealed interface KeyRead {
    object Missing : KeyRead
    object Unreadable : KeyRead
    class Present(val key: Secret) : KeyRead
}

/** Keep the original SteamGridDB file and Keystore alias. A file copied between providers must fail to open. */
internal enum class ArtPrincipal(private val path: String, val alias: String) {
    SteamGridDb("art/accounts", "loft-art-accounts"),
    IiDb("art/iidb", "loft-art-iidb");

    fun open(root: File, io: CoroutineContext, sealer: Sealer = DeviceSealer(alias)) =
        PlayerKeys(root.resolve(path), sealer, io, this)
}

/** One player's key for one provider, encrypted under noBackupFilesDir. */
class PlayerKeys internal constructor(
    private val file: File,
    private val sealer: Sealer,
    private val io: CoroutineContext,
    private val principal: ArtPrincipal,
) : ScrapeAccounts {
    constructor(file: File, sealer: Sealer, io: CoroutineContext) : this(file, sealer, io, ArtPrincipal.SteamGridDb)

    private val turn = Mutex()
    private var known: KeyRead? = null

    override suspend fun steamGridDbKey(): Secret? = if (principal == ArtPrincipal.SteamGridDb) key() else null
    override suspend fun iiDbKey(): Secret? = if (principal == ArtPrincipal.IiDb) key() else null

    private suspend fun key() = (load() as? KeyRead.Present)?.key

    internal suspend fun load(): KeyRead = turn.withLock {
        known ?: withContext(io) { read() }.also {
            // A locked keystore or a temporary read error can recover on the next check.
            if (it != KeyRead.Unreadable) known = it
        }
    }

    /** Loft can't use ScreenScraper: it only answers programs it has approved. */
    override suspend fun screenScraper(): ScreenScraperAccount? = null

    suspend fun saveSteamGridDb(typed: String): KeyResult =
        if (principal == ArtPrincipal.SteamGridDb) save(typed) else KeyResult.NotSaved

    /** Spaces around it are cut off, since they come along easily when copying. */
    internal suspend fun save(typed: String): KeyResult {
        val key = typed.trim()
        // It goes into a header, where any other sign would be an error.
        if (!isKey(key)) return KeyResult.NotAKey
        return turn.withLock {
            val isSaved = withContext(io + NonCancellable) { write(key) }
            if (!isSaved) return@withLock KeyResult.NotSaved
            known = KeyRead.Present(Secret(key))
            KeyResult.Saved
        }
    }

    suspend fun removeSteamGridDb(): Boolean = principal == ArtPrincipal.SteamGridDb && remove()

    internal suspend fun remove(): Boolean = turn.withLock {
        val removed = withContext(io + NonCancellable) {
            try {
                Files.deleteIfExists(file.toPath())
                true
            } catch (_: IOException) {
                false
            }
        }
        if (removed) known = KeyRead.Missing
        removed
    }

    private fun isKey(value: String) = value.length in 1..LONGEST && value.all { it in '!'..'~' }

    private fun read(): KeyRead = try {
        when {
            Files.notExists(file.toPath()) -> KeyRead.Missing
            !file.isFile || file.length() !in 1..MOST_BYTES -> KeyRead.Unreadable
            else -> sealer.open(file.readBytes())?.decodeToString()?.takeIf(::isKey)
                ?.let { KeyRead.Present(Secret(it)) } ?: KeyRead.Unreadable
        }
    } catch (_: IOException) {
        KeyRead.Unreadable
    } catch (_: SecurityException) {
        KeyRead.Unreadable
    }

    private fun write(key: String): Boolean {
        val sealed = sealer.seal(key.encodeToByteArray()) ?: return false
        return try {
            replaceFile(file) { it.write(sealed) }
            true
        } catch (_: IOException) {
            false
        }
    }

    private companion object {
        const val LONGEST = 256
        const val MOST_BYTES = 4096L
    }
}

/** Encrypts with a key that Android made and keeps. Not even Loft can read that key out. */
class DeviceSealer internal constructor(private val alias: String) : Sealer {
    constructor() : this(ArtPrincipal.SteamGridDb.alias)

    override fun seal(content: ByteArray): ByteArray? = safely {
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.ENCRYPT_MODE, existing() ?: create())
        cipher.iv + cipher.doFinal(content)
    }

    override fun open(sealed: ByteArray): ByteArray? = safely {
        val key = existing()
        if (key == null || sealed.size <= START) return@safely null
        val cipher = Cipher.getInstance(CIPHER)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, sealed, 0, START))
        cipher.doFinal(sealed, START, sealed.size - START)
    }

    private fun existing(): SecretKey? = KeyStore.getInstance(STORE).apply { load(null) }.getKey(alias, null) as? SecretKey

    private fun create(): SecretKey = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build(),
        )
    }.generateKey()

    /** The keystore of some devices fails in ways its documentation does not name. The player can always type the key again. */
    private fun safely(work: () -> ByteArray?): ByteArray? = try {
        work()
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val CIPHER = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val START = 12
    }
}