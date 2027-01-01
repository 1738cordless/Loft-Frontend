package dev.cordless.loft.core.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

val LoftJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
}

/**
 * A small saved document (settings, the home layout). Changes show at once and are written in the
 * background. A damaged file falls back to the default instead of crashing.
 */
class JsonStore<T>(
    file: File,
    private val serializer: KSerializer<T>,
    private val default: T,
    private val scope: CoroutineScope,
    /** Brings what an older version of Loft saved up to this one. */
    private val settle: (T) -> T = { it },
) {
    private val format = object : Serializer<T> {
        override val defaultValue = default

        override suspend fun readFrom(input: InputStream): T = try {
            settle(LoftJson.decodeFromString(serializer, input.readBytes().decodeToString()))
        } catch (e: SerializationException) {
            throw CorruptionException("Unreadable ${file.name}", e)
        }

        override suspend fun writeTo(t: T, output: OutputStream) =
            output.write(LoftJson.encodeToString(serializer, t).encodeToByteArray())
    }

    private val store = DataStoreFactory.create(
        serializer = format,
        corruptionHandler = ReplaceFileCorruptionHandler { default },
        scope = scope,
        produceFile = { file },
    )

    private val current = MutableStateFlow(default)
    private val ready = CompletableDeferred<Unit>()
    val state: StateFlow<T> = current.asStateFlow()

    /** The same value as Compose state, so anything drawn from it redraws when it changes. */
    var value by mutableStateOf(default)
        private set

    private val lock = Any()
    private var isLoaded = false
    private val early = mutableListOf<(T) -> T>()

    init {
        scope.launch {
            val saved = store.data.first()
            synchronized(lock) {
                // Changes made before the file was read are applied on top of it, not lost to it.
                show(early.fold(saved) { value, change -> change(value) })
                early.clear()
                isLoaded = true
            }
            ready.complete(Unit)
        }
    }

    private fun show(next: T) {
        current.value = next
        value = next
    }

    suspend fun awaitLoaded() = ready.await()

    fun update(change: (T) -> T) {
        synchronized(lock) {
            if (!isLoaded) early += change
            show(change(current.value))
        }
        scope.launch {
            ready.await()
            store.updateData { current.value }
        }
    }
}
