package com.daylink.app.util.logging

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * FileLogger.kt - Local file-based logging for debugging
 *
 * Part of Phase 10: Polish & Cross-Cutting Concerns (Feature 018-fix-android-app).
 * Provides local file logging with daily rotation for debugging workspace operations.
 *
 * **Component Type**: Utility - Observability
 * **Dependencies**: Android Context, JSON library
 *
 * **Key Features** (T065):
 * - Daily rotating log files in app's files directory
 * - JSON-formatted log entries for structured parsing
 * - 7-day automatic cleanup (logs older than 7 days deleted)
 * - 10MB max file size per day (prevents disk space issues)
 * - Privacy-focused: never logs user-entered content, only metadata
 *
 * **File Format**:
 * ```
 * ${context.filesDir}/logs/workspace_errors_YYYY-MM-DD.log
 * ```
 *
 * **Log Entry Format**:
 * ```json
 * {
 *   "timestamp": 1697563200000,
 *   "level": "ERROR",
 *   "operation": "WORKSPACE_CREATE",
 *   "details": {
 *     "workspace_name_length": 25,
 *     "member_count": 3,
 *     "error_code": 503
 *   },
 *   "stackTrace": "java.lang.Exception: Network unavailable\n..."
 * }
 * ```
 *
 * **Usage**:
 * ```kotlin
 * val fileLogger = FileLogger(context)
 * fileLogger.log(
 *     level = "ERROR",
 *     operation = "WORKSPACE_CREATE",
 *     details = mapOf(
 *         "workspace_name_length" to name.length,
 *         "member_count" to members.size,
 *         "error_code" to 503
 *     ),
 *     stackTrace = exception.stackTraceToString()
 * )
 * ```
 *
 * **Privacy Policy**:
 * - DO NOT log user-entered content (workspace names, issue titles, etc.)
 * - DO log metadata (lengths, counts, IDs, timestamps)
 * - DO log exception stack traces (for debugging)
 * - DO log operation types and error codes
 *
 * @since 2025-10-17
 * @see CrashlyticsLogger for production logging
 */
class FileLogger(private val context: Context) {

    /**
     * Directory where log files are stored.
     * Location: ${context.filesDir}/logs/
     */
    private val logsDir = File(context.filesDir, "logs")

    /**
     * Maximum file size per day (10MB).
     * If log file exceeds this size, new entries are skipped for that day.
     */
    private val maxFileSize = 10 * 1024 * 1024 // 10MB

    /**
     * Date formatter for log file names.
     * Format: YYYY-MM-DD (e.g., "2025-10-17")
     */
    private val dateFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    init {
        // Create logs directory if it doesn't exist
        if (!logsDir.exists()) {
            logsDir.mkdirs()
        }
    }

    /**
     * Log an entry to daily rotating log files (T065).
     *
     * Creates a JSON-formatted log entry with timestamp, level, operation, details, and optional stack trace.
     * Entries are appended to the current day's log file.
     *
     * **Privacy**: Never log user-entered content, only metadata (lengths, counts, IDs).
     *
     * **File Rotation**: New file created at midnight (based on device timezone).
     *
     * **Size Limiting**: If file exceeds 10MB, entry is skipped (prevents disk space issues).
     *
     * **Cleanup**: Old logs (>7 days) are automatically deleted after each log write.
     *
     * @param level Log level ("DEBUG", "INFO", "WARN", "ERROR")
     * @param operation Operation identifier (e.g., "WORKSPACE_CREATE", "PROJECT_SYNC")
     * @param details Map of metadata key-value pairs (NEVER user content)
     * @param stackTrace Optional exception stack trace for ERROR level
     */
    fun log(
        level: String,
        operation: String,
        details: Map<String, Any>,
        stackTrace: String? = null
    ) {
        val timestamp = System.currentTimeMillis()
        val date = dateFormatter.format(Date())
        val logFile = File(logsDir, "workspace_errors_$date.log")

        // Create JSON log entry
        val logEntry = JSONObject().apply {
            put("timestamp", timestamp)
            put("level", level)
            put("operation", operation)
            put("details", JSONObject(details))
            stackTrace?.let { put("stackTrace", it) }
        }.toString()

        synchronized(this) {
            // Check file size before appending (T065: 10MB max)
            if (logFile.exists() && logFile.length() > maxFileSize) {
                // Skip logging if file too large (prevents disk space issues)
                return
            }

            // Append log entry with newline
            logFile.appendText("$logEntry\n")
        }

        // Clean up old logs after each write (T065: 7-day retention)
        cleanupOldLogs()
    }

    /**
     * Delete log files older than 7 days (T065).
     *
     * Called automatically after each log() call to maintain storage hygiene.
     * Uses file modification time to determine age.
     *
     * **Retention Policy**: 7 days (configurable via constant)
     * **Safety**: Only deletes files in logsDir, not subdirectories
     */
    private fun cleanupOldLogs() {
        val sevenDaysAgo = System.currentTimeMillis() - 7 * 24 * 60 * 60 * 1000

        logsDir.listFiles()?.forEach { file ->
            if (file.isFile && file.lastModified() < sevenDaysAgo) {
                file.delete()
            }
        }
    }

    /**
     * Get all log files for debugging (ordered by date, newest first).
     *
     * Useful for debugging UI that displays recent logs to developers.
     *
     * @return List of log files sorted by modification time (newest first)
     */
    fun getAllLogFiles(): List<File> {
        return logsDir.listFiles()
            ?.filter { it.isFile && it.name.startsWith("workspace_errors_") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    /**
     * Delete all log files (for privacy/testing purposes).
     *
     * **Warning**: This is destructive and cannot be undone.
     * Should only be called when user explicitly requests log deletion.
     */
    fun clearAllLogs() {
        logsDir.listFiles()?.forEach { file ->
            if (file.isFile) {
                file.delete()
            }
        }
    }
}
