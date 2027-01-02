package com.jay.glossy.utils.cipher

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Tolerant parser for the flat `hash -> date` player dates file.
 */
object PlayerDatesParser {
    fun parse(text: String): Map<String, String> =
        runCatching {
            val root = Json.parseToJsonElement(text) as? JsonObject ?: return emptyMap()
            buildMap {
                for ((hash, value) in root) {
                    (value as? JsonPrimitive)?.takeIf { it.isString }?.content?.let { put(hash, it) }
                }
            }
        }.getOrDefault(emptyMap())
}
