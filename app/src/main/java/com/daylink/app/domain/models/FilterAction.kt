package com.daylink.app.domain.models

/**
 * Action to take when a filter matches a notification.
 */
enum class FilterAction {
    ACCEPT,
    DENY;

    fun toDbString(): String = name.lowercase()

    companion object {
        fun fromDbString(value: String): FilterAction {
            return values().first { it.name.equals(value, ignoreCase = true) }
        }
    }
}
