package com.daylink.app.util.logging

import com.google.firebase.crashlytics.FirebaseCrashlytics

/**
 * CrashlyticsLogger.kt - Firebase Crashlytics logging wrapper
 *
 * Part of Phase 10: Polish & Cross-Cutting Concerns (Feature 018-fix-android-app).
 * Provides structured logging to Firebase Crashlytics for production debugging.
 *
 * **Component Type**: Utility - Observability
 * **Dependencies**: Firebase Crashlytics SDK
 *
 * **Key Features**:
 * - Structured workspace operation logging (T064)
 * - Custom key-value pairs for contextual debugging
 * - Exception reporting with metadata
 * - Database migration tracking
 * - Outbox accumulation monitoring
 *
 * **Usage**:
 * ```kotlin
 * try {
 *     workspaceRepository.createWorkspace(name, members)
 * } catch (e: Exception) {
 *     CrashlyticsLogger.logWorkspaceCreationFailure(
 *         workspaceName = name,
 *         memberCount = members.size,
 *         networkConnected = isNetworkAvailable(),
 *         exception = e
 *     )
 *     throw e
 * }
 * ```
 *
 * @since 2025-10-17
 */
object CrashlyticsLogger {
    private val crashlytics = FirebaseCrashlytics.getInstance()

    /**
     * Log workspace creation failure (T064).
     *
     * Records workspace creation failures with metadata for debugging multi-workspace support.
     *
     * **Custom Keys**:
     * - operation: "WORKSPACE_CREATE"
     * - workspace_name_length: Length of workspace name (privacy: not full name)
     * - member_count: Number of members being added
     * - network_connected: Boolean network availability
     * - timestamp: Current time in milliseconds
     *
     * @param workspaceName Workspace name (logged as length only for privacy)
     * @param memberCount Number of members in creation request
     * @param networkConnected Whether network is available
     * @param exception Exception that occurred during creation
     */
    fun logWorkspaceCreationFailure(
        workspaceName: String,
        memberCount: Int,
        networkConnected: Boolean,
        exception: Exception
    ) {
        crashlytics.apply {
            setCustomKey("operation", "WORKSPACE_CREATE")
            setCustomKey("workspace_name_length", workspaceName.length)
            setCustomKey("member_count", memberCount)
            setCustomKey("network_connected", networkConnected)
            setCustomKey("timestamp", System.currentTimeMillis())
            log("Workspace creation failed: ${exception.message}")
            recordException(exception)
        }
    }

    /**
     * Log workspace sync failure (T064).
     *
     * Records workspace synchronization failures including retry attempts and error codes.
     *
     * **Custom Keys**:
     * - operation: "WORKSPACE_SYNC"
     * - operation_type: Type of sync operation (e.g., "CREATE", "UPDATE", "DELETE")
     * - retry_count: Number of retry attempts made
     * - error_code: HTTP or custom error code
     * - timestamp: Current time in milliseconds
     *
     * @param operationType Type of sync operation being attempted
     * @param retryCount Number of retries attempted (0-3)
     * @param errorCode HTTP or custom error code (e.g., 503, 404)
     * @param exception Exception that occurred during sync
     */
    fun logWorkspaceSyncFailure(
        operationType: String,
        retryCount: Int,
        errorCode: Int,
        exception: Exception
    ) {
        crashlytics.apply {
            setCustomKey("operation", "WORKSPACE_SYNC")
            setCustomKey("operation_type", operationType)
            setCustomKey("retry_count", retryCount)
            setCustomKey("error_code", errorCode)
            setCustomKey("timestamp", System.currentTimeMillis())
            log("Workspace sync failed: operation=$operationType, retries=$retryCount, code=$errorCode")
            recordException(exception)
        }
    }

    /**
     * Log project/issue persistence failure (T064).
     *
     * Records persistence failures for projects and issues with workspace context.
     *
     * **Custom Keys**:
     * - operation: "PROJECT_PERSISTENCE" or "ISSUE_PERSISTENCE"
     * - entity_type: Type of entity being persisted (e.g., "Project", "Issue")
     * - workspace_id: UUID of workspace context
     * - operation_timestamp: Timestamp of operation (for deduplication)
     *
     * @param entityType Type of entity (e.g., "Project", "Issue", "Comment")
     * @param workspaceId Workspace UUID context
     * @param operationTimestamp Timestamp when operation was attempted
     * @param exception Exception that occurred during persistence
     */
    fun logProjectPersistenceFailure(
        entityType: String,
        workspaceId: String,
        operationTimestamp: Long,
        exception: Exception
    ) {
        crashlytics.apply {
            setCustomKey("operation", "PROJECT_PERSISTENCE")
            setCustomKey("entity_type", entityType)
            setCustomKey("workspace_id", workspaceId)
            setCustomKey("operation_timestamp", operationTimestamp)
            setCustomKey("timestamp", System.currentTimeMillis())
            log("Project persistence failed: entity=$entityType, workspace=$workspaceId")
            recordException(exception)
        }
    }

    /**
     * Log database migration result (T064).
     *
     * Records database migration success/failure with version information.
     * Called during AppDatabase migration from version 13 to 14.
     *
     * **Custom Keys**:
     * - operation: "DATABASE_MIGRATION"
     * - from_version: Starting database version
     * - to_version: Target database version
     * - success: Boolean migration success status
     * - timestamp: Current time in milliseconds
     *
     * @param fromVersion Starting database version (e.g., 13)
     * @param toVersion Target database version (e.g., 14)
     * @param success Whether migration succeeded
     * @param exception Exception if migration failed (null if successful)
     */
    fun logDatabaseMigration(
        fromVersion: Int,
        toVersion: Int,
        success: Boolean,
        exception: Exception?
    ) {
        crashlytics.apply {
            setCustomKey("operation", "DATABASE_MIGRATION")
            setCustomKey("from_version", fromVersion)
            setCustomKey("to_version", toVersion)
            setCustomKey("success", success)
            setCustomKey("timestamp", System.currentTimeMillis())

            if (success) {
                log("Database migration successful: $fromVersion -> $toVersion")
            } else {
                log("Database migration failed: $fromVersion -> $toVersion")
                exception?.let { recordException(it) }
            }
        }
    }

    /**
     * Log outbox accumulation warning (T064, T066).
     *
     * Records when outbox queue size exceeds healthy thresholds (SC-017: <100 items).
     * Triggered by OutboxManager during daily cleanup.
     *
     * **Custom Keys**:
     * - operation: "OUTBOX_ACCUMULATION"
     * - queue_size: Current number of items in outbox
     * - threshold_exceeded: Boolean if size > 500 (critical threshold)
     * - timestamp: Current time in milliseconds
     *
     * **Thresholds**:
     * - Normal: <100 items (SC-017)
     * - Warning: 100-500 items
     * - Critical: >500 items (triggers this log)
     *
     * @param queueSize Current outbox queue size
     */
    fun logOutboxAccumulation(queueSize: Int) {
        crashlytics.apply {
            setCustomKey("operation", "OUTBOX_ACCUMULATION")
            setCustomKey("queue_size", queueSize)
            setCustomKey("threshold_exceeded", queueSize > 500)
            setCustomKey("timestamp", System.currentTimeMillis())
            log("Outbox queue size: $queueSize (threshold: 500)")

            // Only record as exception if critically high
            if (queueSize > 500) {
                recordException(Exception("Outbox queue critically high: $queueSize items"))
            }
        }
    }
}
