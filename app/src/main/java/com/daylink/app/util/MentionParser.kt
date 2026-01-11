package com.daylink.app.util

/**
 * T090: MentionParser.kt - Extract @mentions from comment text
 *
 * Features:
 * - Extract @mentions with regex: @[\w]+
 * - Return List<String> of usernames
 * - Validate against workspace members
 */
object MentionParser {

    // Regex pattern to match @username
    private val MENTION_PATTERN = Regex("@([\\w]+)")

    /**
     * Extract all @mentions from text
     * @param text Comment or message text
     * @return List of mentioned usernames (without @ symbol)
     *
     * Example:
     * extractMentions("Hey @john, can you review? @jane FYI")
     * Returns: ["john", "jane"]
     */
    fun extractMentions(text: String): List<String> {
        return MENTION_PATTERN.findAll(text)
            .map { it.groupValues[1] }  // Extract captured group (username without @)
            .distinct()  // Remove duplicates
            .toList()
    }

    /**
     * Validate mentions against workspace members
     * @param mentions List of mentioned usernames
     * @param validMembers List of valid workspace member usernames
     * @return Filtered list of valid mentions only
     */
    fun validateMentions(mentions: List<String>, validMembers: List<String>): List<String> {
        return mentions.filter { it in validMembers }
    }

    /**
     * Highlight @mentions in text (for UI rendering)
     * @param text Original text with @mentions
     * @return Text with @mentions wrapped in <b> tags for bold display
     *
     * Note: For Compose UI, use AnnotatedString instead
     */
    fun highlightMentions(text: String): String {
        return MENTION_PATTERN.replace(text) { matchResult ->
            "<b>${matchResult.value}</b>"
        }
    }

    /**
     * Check if text contains any @mentions
     */
    fun hasMentions(text: String): Boolean {
        return MENTION_PATTERN.containsMatchIn(text)
    }
}
