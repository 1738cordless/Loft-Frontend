package dev.cordless.loft.data.scrape

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Providers change shapes without warning, so replies are read loosely: what isn't as expected is just not there. */
@OptIn(ExperimentalSerializationApi::class)
private val ReplyJson = Json { allowTrailingComma = true }

internal fun replyOf(content: ByteArray): JsonObject? = try {
    ReplyJson.parseToJsonElement(content.decodeToString()) as? JsonObject
} catch (_: SerializationException) {
    null
}

internal operator fun JsonElement?.get(name: String): JsonElement? = (this as? JsonObject)?.get(name)
internal val JsonElement?.items: List<JsonElement> get() = (this as? JsonArray).orEmpty()

/** Numbers come as text from some providers and as numbers from others. */
internal val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
internal val JsonElement?.number: Int? get() = text?.toDoubleOrNull()?.takeIf { it in 0.0..Int.MAX_VALUE.toDouble() }?.toInt()
internal val JsonElement?.isYes: Boolean get() = text?.lowercase() in setOf("true", "1")