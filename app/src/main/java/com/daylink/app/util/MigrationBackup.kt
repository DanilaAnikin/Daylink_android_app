package com.daylink.app.util

import android.content.Context
import android.os.Environment
import com.google.firebase.crashlytics.FirebaseCrashlytics
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * MigrationBackup - Utility for backing up database before migrations
 *
 * Provides safety net for database migrations by creating backups to external storage.
 * Backups are saved to Documents/DaylinkBackups/ with timestamp for easy identification.
 *
 * Usage:
 * ```kotlin
 * val backupPath = MigrationBackup.backupDatabaseToExternalStorage(context)
 * if (backupPath != null) {
 *     Log.d("Migration", "Database backed up to: $backupPath")
 * }
 * ```
 */
object MigrationBackup {
    private const val TAG = "MigrationBackup"
    private const val BACKUP_DIR_NAME = "DaylinkBackups"
    private const val DATABASE_NAME = "voice_assistant.db"

    /**
     * Backup database to external storage before migration.
     *
     * Creates backup in Documents/DaylinkBackups/ directory with format:
     * voice_assistant_backup_YYYY-MM-DD_HH-mm-ss.db
     *
     * @param context Application context
     * @return Path to backup file if successful, null if failed
     *
     * Error Handling:
     * - If permission denied: Logs warning to Crashlytics, returns null
     * - If backup fails: Logs error to Crashlytics, returns null
     * - Does NOT throw exceptions (gracefully degrades)
     */
    fun backupDatabaseToExternalStorage(context: Context): String? {
        return try {
            // Check if external storage is available
            if (!isExternalStorageWritable()) {
                logBackupWarning("External storage not writable")
                return null
            }

            // Get database file
            val databaseFile = context.getDatabasePath(DATABASE_NAME)
            if (!databaseFile.exists()) {
                logBackupWarning("Database file does not exist: ${databaseFile.absolutePath}")
                return null
            }

            // Create backup directory
            val documentsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val backupDir = File(documentsDir, BACKUP_DIR_NAME)

            if (!backupDir.exists()) {
                val created = backupDir.mkdirs()
                if (!created) {
                    logBackupWarning("Failed to create backup directory: ${backupDir.absolutePath}")
                    return null
                }
            }

            // Create backup file with timestamp
            val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
            val backupFileName = "voice_assistant_backup_$timestamp.db"
            val backupFile = File(backupDir, backupFileName)

            // Copy database to backup location
            databaseFile.copyTo(backupFile, overwrite = true)

            // Log success to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("backup_event", "database_backup_success")
                setCustomKey("backup_path", backupFile.absolutePath)
                setCustomKey("backup_size_bytes", backupFile.length())
                setCustomKey("backup_timestamp", System.currentTimeMillis())
            }

            backupFile.absolutePath

        } catch (e: SecurityException) {
            // Permission denied - log warning but don't crash
            logBackupWarning("Permission denied for external storage: ${e.message}")
            null
        } catch (e: Exception) {
            // Other errors - log to Crashlytics
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("backup_event", "database_backup_failed")
                setCustomKey("error_message", e.message ?: "Unknown error")
                recordException(e)
            }
            null
        }
    }

    /**
     * Check if external storage is available for writing
     */
    private fun isExternalStorageWritable(): Boolean {
        val state = Environment.getExternalStorageState()
        return Environment.MEDIA_MOUNTED == state
    }

    /**
     * Log backup warning to Crashlytics (non-fatal)
     */
    private fun logBackupWarning(message: String) {
        FirebaseCrashlytics.getInstance().apply {
            setCustomKey("backup_event", "database_backup_warning")
            setCustomKey("warning_message", message)
            log("MigrationBackup: $message")
        }
    }

    /**
     * Clean up old backup files (optional, can be called manually)
     *
     * Deletes backup files older than specified days.
     *
     * @param context Application context
     * @param daysToKeep Number of days to keep backups (default: 30)
     * @return Number of files deleted
     */
    fun cleanOldBackups(context: Context, daysToKeep: Int = 30): Int {
        return try {
            val documentsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val backupDir = File(documentsDir, BACKUP_DIR_NAME)

            if (!backupDir.exists()) {
                return 0
            }

            val cutoffTime = System.currentTimeMillis() - (daysToKeep * 24 * 60 * 60 * 1000L)
            var deletedCount = 0

            backupDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith("voice_assistant_backup_") && file.lastModified() < cutoffTime) {
                    if (file.delete()) {
                        deletedCount++
                    }
                }
            }

            if (deletedCount > 0) {
                FirebaseCrashlytics.getInstance().apply {
                    setCustomKey("backup_cleanup_event", "old_backups_deleted")
                    setCustomKey("deleted_count", deletedCount)
                    setCustomKey("days_kept", daysToKeep)
                }
            }

            deletedCount

        } catch (e: Exception) {
            FirebaseCrashlytics.getInstance().recordException(e)
            0
        }
    }
}
