package com.daylink.app.data.local.database

import androidx.room.TypeConverter
import com.daylink.app.data.local.enums.*
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.time.Instant

/**
 * Room Type Converters for custom types
 *
 * Handles conversion between Kotlin types and SQLite-compatible types:
 * - Enums → String (stored as name)
 * - List<String> → String (comma-separated)
 */
class Converters {

    // ============================================================================
    // ProjectStatus enum converters
    // ============================================================================

    @TypeConverter
    fun fromProjectStatus(value: ProjectStatus): String = value.name

    @TypeConverter
    fun toProjectStatus(value: String): ProjectStatus = ProjectStatus.valueOf(value)

    // ============================================================================
    // TaskStatus enum converters
    // ============================================================================

    @TypeConverter
    fun fromTaskStatus(value: TaskStatus): String = value.name

    @TypeConverter
    fun toTaskStatus(value: String): TaskStatus = TaskStatus.valueOf(value)

    // ============================================================================
    // IssueStatus enum converters
    // ============================================================================

    @TypeConverter
    fun fromIssueStatus(value: IssueStatus): String = value.name

    @TypeConverter
    fun toIssueStatus(value: String): IssueStatus = IssueStatus.valueOf(value)

    // ============================================================================
    // Priority enum converters
    // ============================================================================

    @TypeConverter
    fun fromPriority(value: Priority): String = value.name

    @TypeConverter
    fun toPriority(value: String): Priority = Priority.valueOf(value)

    // ============================================================================
    // Severity enum converters
    // ============================================================================

    @TypeConverter
    fun fromSeverity(value: Severity): String = value.name

    @TypeConverter
    fun toSeverity(value: String): Severity = Severity.valueOf(value)

    // ============================================================================
    // Impact enum converters
    // ============================================================================

    @TypeConverter
    fun fromImpact(value: Impact): String = value.name

    @TypeConverter
    fun toImpact(value: String): Impact = Impact.valueOf(value)

    // ============================================================================
    // IssueQueue enum converters
    // ============================================================================

    @TypeConverter
    fun fromIssueQueue(value: IssueQueue): String = value.name

    @TypeConverter
    fun toIssueQueue(value: String): IssueQueue = IssueQueue.valueOf(value)

    // ============================================================================
    // EntityType enum converters
    // ============================================================================

    @TypeConverter
    fun fromEntityType(value: EntityType): String = value.name

    @TypeConverter
    fun toEntityType(value: String): EntityType = EntityType.valueOf(value)

    // ============================================================================
    // Operation enum converters
    // ============================================================================

    @TypeConverter
    fun fromOperation(value: Operation): String = value.name

    @TypeConverter
    fun toOperation(value: String): Operation = Operation.valueOf(value)

    // ============================================================================
    // OutboxStatus enum converters
    // ============================================================================

    @TypeConverter
    fun fromOutboxStatus(value: OutboxStatus): String = value.name

    @TypeConverter
    fun toOutboxStatus(value: String): OutboxStatus = OutboxStatus.valueOf(value)

    // ============================================================================
    // NoteColor enum converters
    // ============================================================================

    @TypeConverter
    fun fromNoteColor(value: NoteColor): String = value.name

    @TypeConverter
    fun toNoteColor(value: String): NoteColor =
        NoteColor.entries.find { it.name == value } ?: NoteColor.DEFAULT

    // ============================================================================
    // MessageDeliveryStatus enum converters (Feature 096 - T003)
    // ============================================================================

    @TypeConverter
    fun fromMessageDeliveryStatus(value: MessageDeliveryStatus): String = value.name

    @TypeConverter
    fun toMessageDeliveryStatus(value: String): MessageDeliveryStatus =
        MessageDeliveryStatus.valueOf(value)

    // ============================================================================
    // List<String> converters (for mentions field in CommentEntity)
    // ============================================================================

    @TypeConverter
    fun fromStringList(value: List<String>): String = value.joinToString(",")

    @TypeConverter
    fun toStringList(value: String): List<String> =
        if (value.isEmpty()) emptyList() else value.split(",")

    // ============================================================================
    // Instant converters (for timestamp fields in CapturedNotification)
    // ============================================================================

    @TypeConverter
    fun fromInstant(value: Instant): Long = value.toEpochMilli()

    @TypeConverter
    fun toInstant(value: Long): Instant = Instant.ofEpochMilli(value)

    // ============================================================================
    // Map<String, Any> converters (for forwarding_status field in NotificationEntity)
    // ============================================================================

    private val gson = Gson()

    @TypeConverter
    fun fromStringMap(value: Map<String, Any>): String {
        // Convert map to JSON string using Gson
        return gson.toJson(value)
    }

    @TypeConverter
    fun toStringMap(value: String): Map<String, Any> {
        // Parse JSON string to map
        if (value.isEmpty()) return emptyMap()
        val type = object : TypeToken<Map<String, Any>>() {}.type
        return gson.fromJson(value, type) ?: emptyMap()
    }
}
