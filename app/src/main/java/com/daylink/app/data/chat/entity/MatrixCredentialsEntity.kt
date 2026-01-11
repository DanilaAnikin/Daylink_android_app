// data/chat/entity/MatrixCredentialsEntity.kt
package com.daylink.app.data.chat.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Room entity for Matrix authentication credentials
 *
 * Stores Matrix session credentials for current user. Single row entity (id = 1).
 * Table: matrix_credentials
 *
 * ## Feature 096: Android Chat Frontend
 * Matrix-based chat system with workspace scope and offline-first architecture.
 *
 * ## Single Row Entity
 * - Only one set of credentials stored (id = 1)
 * - Represents current user's Matrix session
 *
 * ## Credentials
 * - accessToken: Matrix access token from OIDC login
 * - userId: Matrix user ID (e.g., "@user:daylink.local")
 * - deviceId: Unique device identifier for this client
 * - homeserverUrl: Matrix homeserver URL
 * - syncToken: Matrix sync token for incremental sync
 *
 * ## Security
 * - NOTE: Actual token storage uses EncryptedSharedPreferences
 * - This entity is for sync state persistence only
 * - Tokens should be encrypted at rest
 *
 * ## Matrix Integration
 * - syncToken tracks position in Matrix event stream
 * - Enables incremental sync after app restart
 *
 * ## Constraints
 * - id: Always 1 (single row)
 * - accessToken: Required
 * - userId: Required
 * - deviceId: Required
 * - homeserverUrl: Required
 *
 * ## Indexes
 * - idx_matrix_credentials_user_id: Lookup by user ID
 */
@Entity(
    tableName = "matrix_credentials",
    indices = [
        Index("user_id")
    ]
)
data class MatrixCredentialsEntity(
    @PrimaryKey
    val id: Int = 1,  // Always 1 (single row entity)

    @ColumnInfo(name = "access_token")
    val accessToken: String,  // Matrix access token (encrypted)

    @ColumnInfo(name = "user_id")
    val userId: String,  // Matrix user ID

    @ColumnInfo(name = "device_id")
    val deviceId: String,  // Matrix device ID

    @ColumnInfo(name = "homeserver_url")
    val homeserverUrl: String,  // Matrix homeserver URL

    @ColumnInfo(name = "sync_token")
    val syncToken: String? = null,  // Matrix sync token for incremental sync

    @ColumnInfo(name = "created_at")
    val createdAt: Long,  // Unix timestamp (milliseconds) when credentials created

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long  // Unix timestamp (milliseconds) when credentials last updated
) {
    init {
        require(id == 1) { "MatrixCredentialsEntity must have id = 1 (single row)" }
        require(accessToken.isNotBlank()) { "Access token cannot be empty" }
        require(userId.isNotBlank()) { "User ID cannot be empty" }
        require(deviceId.isNotBlank()) { "Device ID cannot be empty" }
        require(homeserverUrl.isNotBlank()) { "Homeserver URL cannot be empty" }
    }
}
