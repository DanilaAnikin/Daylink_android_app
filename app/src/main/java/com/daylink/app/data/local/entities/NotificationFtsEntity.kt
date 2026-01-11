// data/local/entities/NotificationFtsEntity.kt
package com.daylink.app.data.local.entities

/**
 * FTS5 virtual table for full-text search of notifications
 *
 * **Feature**: 033 - Android Notifications System
 * **Phase**: 2 - Foundational Infrastructure (T007)
 *
 * Provides fast full-text search capabilities for notification content.
 * FTS5 automatically creates an inverted index for efficient search.
 *
 * **Performance Target**: < 100ms search for 10k+ notifications
 *
 * **Note**: This is NOT a Room entity. The FTS5 table is created manually via
 * SQL in the migration file (MIGRATION_24_25.kt) because Room's FTS5 support
 * has limitations with our complex schema.
 *
 * **Usage**:
 * ```kotlin
 * @Query("""
 *     SELECT n.* FROM notifications n
 *     JOIN notification_fts fts ON n.id = fts.notificationId
 *     WHERE fts.searchableContent MATCH :query
 *     AND n.workspaceId = :workspaceId
 *     ORDER BY n.createdAt DESC
 * """)
 * suspend fun search(query: String, workspaceId: String): List<NotificationEntity>
 * ```
 *
 * **Sync Strategy**: Auto-synced via SQLite triggers (created in migration)
 * - INSERT trigger: Add new notification to FTS table
 * - UPDATE trigger: Update searchableContent in FTS table
 * - DELETE trigger: Remove notification from FTS table
 *
 * **Table Schema** (created in migration):
 * ```sql
 * CREATE VIRTUAL TABLE notification_fts USING fts5(
 *     notificationId UNINDEXED,
 *     searchableContent,
 *     content=notifications,
 *     content_rowid=id
 * )
 * ```
 *
 * @see NotificationEntity Main notification table
 * @see NotificationDao Search methods
 * @see MIGRATION_24_25 Migration that creates this table
 */
object NotificationFtsEntity {
    const val TABLE_NAME = "notification_fts"
    const val COLUMN_NOTIFICATION_ID = "notificationId"
    const val COLUMN_SEARCHABLE_CONTENT = "searchableContent"
}
