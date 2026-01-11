package com.daylink.app.util

import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonParseException
import com.google.gson.JsonPrimitive
import com.google.gson.JsonSerializationContext
import com.google.gson.JsonSerializer
import java.lang.reflect.Type
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException

/**
 * Gson TypeAdapter for handling datetime fields from the backend.
 *
 * The backend returns datetime fields in multiple formats:
 * 1. ISO 8601 datetime strings: "2025-10-11T12:29:31.756373+00:00"
 * 2. Unix timestamps (milliseconds): 1728650371756
 *
 * This adapter deserializes both formats to Long (Unix timestamp in milliseconds)
 * and serializes Long back to Unix timestamp for API requests.
 *
 * Usage: Register with GsonBuilder for Long.class fields that represent timestamps
 */
class DateTimeTypeAdapter : JsonDeserializer<Long>, JsonSerializer<Long> {

    /**
     * Deserialize JSON to Long timestamp.
     * Handles both ISO 8601 strings and Unix timestamp numbers.
     */
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): Long {
        if (json == null || json.isJsonNull) {
            throw JsonParseException("DateTime field is null")
        }

        return when {
            // Handle Unix timestamp (number)
            json.isJsonPrimitive && json.asJsonPrimitive.isNumber -> {
                json.asLong
            }

            // Handle ISO 8601 datetime string
            json.isJsonPrimitive && json.asJsonPrimitive.isString -> {
                val dateTimeString = json.asString
                try {
                    // Parse ISO 8601 datetime and convert to Unix timestamp (milliseconds)
                    val zonedDateTime = ZonedDateTime.parse(dateTimeString)
                    zonedDateTime.toInstant().toEpochMilli()
                } catch (e: DateTimeParseException) {
                    // Fallback: Try parsing as Instant (simpler ISO format)
                    try {
                        Instant.parse(dateTimeString).toEpochMilli()
                    } catch (e2: DateTimeParseException) {
                        throw JsonParseException(
                            "Unable to parse datetime: $dateTimeString. " +
                            "Expected ISO 8601 format or Unix timestamp.", e
                        )
                    }
                }
            }

            else -> {
                throw JsonParseException(
                    "Unexpected JSON type for datetime field: ${json::class.simpleName}"
                )
            }
        }
    }

    /**
     * Serialize Long timestamp back to JSON.
     * Returns as number (Unix timestamp) for API requests.
     */
    override fun serialize(
        src: Long?,
        typeOfSrc: Type?,
        context: JsonSerializationContext?
    ): JsonElement {
        return if (src != null) {
            JsonPrimitive(src)
        } else {
            throw JsonParseException("Cannot serialize null timestamp")
        }
    }
}
