package dev.cordless.loft.core.settings

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.Serializer
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream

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
) {
    private val format = object : Serializer<T> {
        override val defaultValue = default

        override suspend fun readFrom(input: InputStream): T = try {
            LoftJson.decodeFromString(serializer, input.readBytes().decodeToString())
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

    init {
        scope.launch {
            current.value = store.data.first()
            ready.complete(Unit)
        }
    }

    suspend fun awaitLoaded() = ready.await()

    fun update(change: (T) -> T) {
        current.update(change)
        scope.launch {
            ready.await()
            store.updateData { current.value }
        }
    }
}
