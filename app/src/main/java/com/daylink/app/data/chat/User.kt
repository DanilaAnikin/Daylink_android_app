package com.daylink.app.data.chat

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * User entity (T012) - Local cache of user data for display
 *
 * Cached from backend `users` table to avoid repeated API calls.
 * TTL: 24 hours (see cachedAt field)
 *
 * FR-061: isActive flag tracks deleted users (false = deleted)
 *
 * NOTE: Table name changed from "users" to "chat_users" to avoid conflict
 * with existing com.daylink.app.data.User entity
 */
@Entity(tableName = "chat_users")
data class User(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "username")
    val username: String,

    @ColumnInfo(name = "email")
    val email: String,

    @ColumnInfo(name = "first_name")
    val firstName: String,

    @ColumnInfo(name = "last_name")
    val lastName: String,

    @ColumnInfo(name = "avatar_url")
    val avatarUrl: String? = null,

    @ColumnInfo(name = "is_active")
    val isActive: Boolean = true,

    @ColumnInfo(name = "cached_at")
    val cachedAt: Long = System.currentTimeMillis()
) {
    /**
     * Computed property: Display name for UI
     * Priority: username > full name > email
     * Username is preferred as it's more concise and unique (e.g., "danila.anikin" vs "Danila Anikin")
     * Filters out placeholder patterns like "user_3" and "User 3"
     */
    val displayName: String
        get() {
            // Check if username is meaningful (not placeholder like "user_3")
            if (username.isNotEmpty() && !username.matches(Regex("user_\\d+"))) {
                return username
            }

            // Fall back to full name if not a placeholder like "User 3"
            val fullName = "$firstName $lastName".trim()
            if (fullName.isNotEmpty() && !fullName.matches(Regex("User \\d+"))) {
                return fullName
            }

            // Last resort: email (or empty string if email is also empty)
            return email
        }
}
