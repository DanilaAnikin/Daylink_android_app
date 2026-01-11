package com.daylink.app.data.local.constants

/**
 * Validation constants for Notes matching backend specification
 */
object NoteConstants {
    const val TITLE_MAX_LENGTH = 200
    const val CONTENT_MAX_LENGTH = 50000
    const val TAG_MAX_LENGTH = 30
    const val MAX_TAGS = 10
    const val PREVIEW_LENGTH = 150
    const val SEARCH_DEBOUNCE_MS = 300L
    const val AUTO_SAVE_DEBOUNCE_MS = 1000L
}
