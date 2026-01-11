// util/migration/MigrationBackup.kt
package com.daylink.app.util.migration

import android.content.Context
import android.os.Environment
import com.google.firebase.crashlytics.FirebaseCrashlytics
import timber.log.Timber
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Utility for backing up the database before migration
 * 
 * Saves database to Documents/DaylinkBackups/ directory with timestamp.
 * Provides safety net if migration fails.
 */
object MigrationBackup {
    
    private const val BACKUP_DIR_NAME = "DaylinkBackups"
    private const val DATABASE_NAME = "voice_assistant.db"
    
    /**
     * Backup database to external storage before migration
     * 
     * @param context Application context
     * @return Backup file path if successful, null if failed
     */
    fun backupDatabaseToExternalStorage(context: Context): String? {
        try {
            // Get database file
            val dbFile = context.getDatabasePath(DATABASE_NAME)
            if (!dbFile.exists()) {
                Timber.w("Database file does not exist: ${dbFile.absolutePath}")
                return null
            }
            
            // Create backup directory in Documents
            val documentsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val backupDir = File(documentsDir, BACKUP_DIR_NAME)
            
            if (!backupDir.exists()) {
                if (!backupDir.mkdirs()) {
                    Timber.e("Failed to create backup directory: ${backupDir.absolutePath}")
                    FirebaseCrashlytics.getInstance().apply {
                        setCustomKey("backup_event", "create_directory_failed")
                        setCustomKey("backup_path", backupDir.absolutePath)
                    }
                    return null
                }
            }
            
            // Generate backup filename with timestamp
            val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
            val backupFile = File(backupDir, "daylink_backup_$timestamp.db")
            
            // Copy database file to backup location
            FileInputStream(dbFile).use { input ->
                FileOutputStream(backupFile).use { output ->
                    val buffer = ByteArray(1024)
                    var length: Int
                    while (input.read(buffer).also { length = it } > 0) {
                        output.write(buffer, 0, length)
                    }
                }
            }
            
            Timber.i("Database backup successful: ${backupFile.absolutePath}")
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("backup_event", "backup_success")
                setCustomKey("backup_path", backupFile.absolutePath)
                setCustomKey("backup_size_bytes", backupFile.length())
            }
            
            return backupFile.absolutePath
            
        } catch (e: SecurityException) {
            // Permission denied - log warning but allow migration to proceed
            Timber.w(e, "Permission denied for database backup - proceeding without backup")
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("backup_event", "permission_denied")
                setCustomKey("error_message", e.message ?: "Unknown")
                recordException(e)
            }
            return null
            
        } catch (e: Exception) {
            Timber.e(e, "Failed to backup database")
            FirebaseCrashlytics.getInstance().apply {
                setCustomKey("backup_event", "backup_failed")
                setCustomKey("error_message", e.message ?: "Unknown")
                recordException(e)
            }
            return null
        }
    }
    
    /**
     * Delete old backups older than 7 days
     * 
     * @param context Application context
     */
    fun cleanupOldBackups(context: Context) {
        try {
            val documentsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val backupDir = File(documentsDir, BACKUP_DIR_NAME)
            
            if (!backupDir.exists()) {
                return
            }
            
            val sevenDaysAgo = System.currentTimeMillis() - (7 * 24 * 60 * 60 * 1000)
            
            backupDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith("daylink_backup_") && file.lastModified() < sevenDaysAgo) {
                    if (file.delete()) {
                        Timber.d("Deleted old backup: ${file.name}")
                    }
                }
            }
            
        } catch (e: Exception) {
            Timber.w(e, "Failed to cleanup old backups")
        }
    }
}
