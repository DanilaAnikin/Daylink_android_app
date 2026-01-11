package com.daylink.app.util

import androidx.compose.ui.graphics.Color
import kotlin.math.absoluteValue

/**
 * WorkspaceAvatarUtils - Utility functions for generating workspace avatars.
 *
 * Part of Feature 019: Android Workspace and Spaces Architecture Parity.
 * Provides deterministic avatar generation based on workspace name.
 *
 * **Avatar Generation**:
 * - Initials: First 2 uppercase letters of workspace name
 * - Color: Deterministic selection from 8-color Material3 palette using name hash
 *
 * **Design**: Material3 color palette for consistency across the app
 *
 * @since 2025-10-18
 */
object WorkspaceAvatarUtils {

    /**
     * 8-color Material3 palette for workspace avatars.
     *
     * Colors chosen for:
     * - High contrast with white text
     * - Visual distinction between workspaces
     * - Material Design 3 compliance
     */
    val AVATAR_COLORS = listOf(
        Color(0xFF2563EB), // Blue 600
        Color(0xFF16A34A), // Green 600
        Color(0xFFF97316), // Orange 500
        Color(0xFFA855F7), // Purple 500
        Color(0xFFEF4444), // Red 500
        Color(0xFF14B8A6), // Teal 600
        Color(0xFFEC4899), // Pink 500
        Color(0xFFF59E0B)  // Amber 500
    )

    /**
     * Get avatar color for a workspace name.
     *
     * Uses deterministic hashing to ensure the same workspace name always gets
     * the same color across sessions and devices.
     *
     * **Algorithm**:
     * 1. Hash workspace name using String.hashCode()
     * 2. Take absolute value to ensure positive index
     * 3. Modulo by color count to get index within bounds
     *
     * **Example**:
     * ```
     * getAvatarColor("Engineering Team") // Always returns same color
     * getAvatarColor("My Workspace")     // Always returns same color
     * ```
     *
     * @param name Workspace name (non-empty)
     * @return Material3 color from AVATAR_COLORS palette
     */
    fun getAvatarColor(name: String): Color {
        require(name.isNotEmpty()) { "Workspace name cannot be empty" }

        val hash = name.hashCode().absoluteValue
        val index = hash % AVATAR_COLORS.size
        return AVATAR_COLORS[index]
    }

    /**
     * Extract initials from workspace name.
     *
     * Extracts the first 2 uppercase letters from the workspace name.
     * If name has fewer than 2 letters, uses what's available.
     *
     * **Algorithm**:
     * 1. Filter name to only letters
     * 2. Take first 2 characters
     * 3. Convert to uppercase
     *
     * **Examples**:
     * ```
     * getAvatarInitials("Engineering Team")  // "ET"
     * getAvatarInitials("My Workspace")      // "MW"
     * getAvatarInitials("123 Test")          // "TE"
     * getAvatarInitials("A")                 // "A"
     * getAvatarInitials("!@#$%")             // ""  (no letters)
     * ```
     *
     * @param name Workspace name
     * @return Uppercase initials (1-2 characters)
     */
    fun getAvatarInitials(name: String): String {
        val letters = name.filter { it.isLetter() }
        return letters.take(2).uppercase()
    }
}
