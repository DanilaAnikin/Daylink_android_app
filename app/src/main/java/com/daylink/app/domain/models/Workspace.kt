// domain/models/Workspace.kt
package com.daylink.app.domain.models

import com.daylink.app.data.local.entities.WorkspaceEntity
import java.util.UUID

/**
 * Domain model for organizational workspaces
 *
 * Represents an organizational workspace containing projects, issues, and members.
 * Distinct from Group (group chat conversations).
 */
data class Workspace(
    val id: String,
    val name: String,
    val storageQuotaGb: Double,
    val ownerId: String,
    val createdAt: Long,
    val isArchived: Boolean,
    val isPersonal: Boolean = false
) {
    init {
        // Validation rules
        require(name.trim().isNotEmpty()) { "Workspace name cannot be empty" }
        require(name.length in 1..255) { "Workspace name must be between 1 and 255 characters" }
        require(storageQuotaGb > 0) { "Storage quota must be greater than 0" }
        require(createdAt <= System.currentTimeMillis()) { "Created at timestamp cannot be in the future" }
    }

    /**
     * Convert domain model to entity for database storage
     */
    fun toEntity(): WorkspaceEntity {
        return WorkspaceEntity(
            id = id,
            name = name,
            storageQuotaGb = storageQuotaGb,
            ownerId = ownerId,
            createdAt = createdAt,
            isArchived = isArchived,
            isPersonal = isPersonal
        )
    }

    companion object {
        /**
         * Convert entity from database to domain model
         */
        fun fromEntity(entity: WorkspaceEntity): Workspace {
            return Workspace(
                id = entity.id,
                name = entity.name,
                storageQuotaGb = entity.storageQuotaGb,
                ownerId = entity.ownerId,
                createdAt = entity.createdAt,
                isArchived = entity.isArchived,
                isPersonal = entity.isPersonal
            )
        }

        /**
         * Create a new workspace with generated ID
         */
        fun create(
            name: String,
            storageQuotaGb: Double = 100.0,
            ownerId: String,
            isArchived: Boolean = false,
            isPersonal: Boolean = false
        ): Workspace {
            return Workspace(
                id = UUID.randomUUID().toString(),
                name = name,
                storageQuotaGb = storageQuotaGb,
                ownerId = ownerId,
                createdAt = System.currentTimeMillis(),
                isArchived = isArchived,
                isPersonal = isPersonal
            )
        }
    }
}
