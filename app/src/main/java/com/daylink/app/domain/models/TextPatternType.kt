package com.daylink.app.domain.models

/**
 * Type of text pattern matching.
 */
enum class TextPatternType {
    CONTAINS,
    REGEX,
    EXACT,
    STARTS_WITH,
    ENDS_WITH;

    fun toDbString(): String = name.lowercase()

    companion object {
        fun fromDbString(value: String): TextPatternType {
            return values().first { it.name.equals(value, ignoreCase = true) }
        }
    }
}
