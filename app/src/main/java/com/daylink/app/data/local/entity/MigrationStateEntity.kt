package com.daylink.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * MigrationStateEntity - Tracks WebView-to-OIDC migration progress
 *
 * Purpose: Tracks whether user has seen migration message and completed OIDC re-authentication
 * after upgrading from WebView-based authentication to AppAuth OIDC flow.
 *
 * Lifecycle:
 * - Created: First app launch after upgrade to OIDC version
 * - Updated: When migration message shown, when WebView tokens cleared, when OIDC login completes
 * - Deleted: Never (persists for audit purposes)
 *
 * State Transitions:
 * ```
 * Initial State:
 * - migrationShown = false
 * - migrationCompletedAt = null
 * - webviewTokenCleared = false
 *
 * User sees migration message:
 * - migrationShown = true
 * - (others unchanged)
 *
 * User taps "Continue to Login" → WebView tokens cleared:
 * - webviewTokenCleared = true
 * - (others unchanged)
 *
 * User completes OIDC login successfully:
 * - migrationCompletedAt = <timestamp>
 * - (others unchanged)
 * ```
 *
 * Feature: 029-android-oidc-authentication
 * Reference: specs/029-android-oidc-authentication/data-model.md
 *
 * @property id Migration identifier (always "webview_to_oidc")
 * @property migrationShown Whether migration message has been displayed to user
 * @property migrationCompletedAt Unix timestamp (milliseconds) when migration completed (null if not completed)
 * @property webviewTokenCleared Whether legacy WebView tokens have been deleted
 * @property createdAt Unix timestamp (milliseconds) when record created
 */
@Entity(tableName = "migration_state")
data class MigrationStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String = "webview_to_oidc",

    @ColumnInfo(name = "migration_shown")
    val migrationShown: Boolean = false,

    @ColumnInfo(name = "migration_completed_at")
    val migrationCompletedAt: Long? = null,

    @ColumnInfo(name = "webview_token_cleared")
    val webviewTokenCleared: Boolean = false,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)
