package com.daylink.app.data.local.enums

/**
 * SortOrder - Enum for database view sort direction
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Database Views)
 * Used by DatabaseViewEntity sorts configuration
 */
enum class SortOrder {
    ASC,  // Ascending (A-Z, 0-9, oldest first)
    DESC  // Descending (Z-A, 9-0, newest first)
}
