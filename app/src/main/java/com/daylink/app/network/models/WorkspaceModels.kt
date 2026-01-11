package com.daylink.app.network.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable

/**
 * Network models for Workspace API
 *
 * Based on contracts/workspace-api.md
 * Feature: 018-fix-android-app
 *
 * Models workspace operations for organizational contexts (not group chats).
 */

// ============================================================================
// Workspace Models
// ============================================================================

/**
 * Workspace DTO from API
 * Represents organizational workspace containing projects, issues, and members
 */
@Serializable
data class WorkspaceDto(
    @SerialName("id")
    val id: String,  // UUID

    @SerialName("name")
    val name: String,  // Display name (e.g., "john_doe's Workspace", "Engineering Team")

    @SerialName("storage_quota_gb")
    val storageQuotaGb: Double = 100.0,  // Storage quota in gigabytes (default: 100.0)

    @SerialName("owner_id")
    val ownerId: String,  // UUID of workspace owner

    @SerialName("created_at")
    val createdAt: String,  // ISO 8601 timestamp

    @SerialName("is_archived")
    val isArchived: Boolean,  // Whether workspace is archived

    @SerialName("is_personal")
    val isPersonal: Boolean = false,  // Whether workspace is user's personal workspace

    @SerialName("role")
    val role: String? = null  // User's role in this workspace (included in list responses)
)

/**
 * Workspace list response
 * Returned from GET /api/v1/workspaces
 */
@Serializable
data class WorkspaceListResponse(
    @SerialName("workspaces")
    val workspaces: List<WorkspaceDto>
)

/**
 * Workspace detail response
 * Returned from GET /api/v1/workspaces/{id} with member details
 */
@Serializable
data class WorkspaceDetailResponse(
    @SerialName("id")
    val id: String,

    @SerialName("name")
    val name: String,

    @SerialName("storage_quota_gb")
    val storageQuotaGb: Double = 100.0,

    @SerialName("owner_id")
    val ownerId: String,

    @SerialName("created_at")
    val createdAt: String,

    @SerialName("is_archived")
    val isArchived: Boolean,

    @SerialName("members")
    val members: List<WorkspaceMemberDto>
)

/**
 * Workspace member DTO
 * User membership in workspace with role
 */
@Serializable
data class WorkspaceMemberDto(
    @SerialName("user_id")
    val userId: String,

    @SerialName("role")
    val role: String,  // "owner", "admin", "editor", "viewer"

    @SerialName("joined_at")
    val joinedAt: String  // ISO 8601 timestamp
)

/**
 * Create organizational workspace request
 * Sent to POST /api/v1/workspaces
 * Note: Different from ChatModels.CreateWorkspaceRequest (which is for group chats)
 */
@Serializable
data class CreateOrgWorkspaceRequest(
    @SerialName("name")
    val name: String,  // 1-255 characters

    @SerialName("member_ids")
    val memberIds: List<String>? = null  // Optional: initial member UUIDs
)

/**
 * Update workspace request
 * Sent to PUT /api/v1/workspaces/{id}
 */
@Serializable
data class UpdateWorkspaceRequest(
    @SerialName("name")
    val name: String? = null,  // New name (1-255 characters)

    @SerialName("is_archived")
    val isArchived: Boolean? = null  // Archive/unarchive workspace
)

/**
 * Add organizational workspace member request
 * Sent to POST /api/v1/workspaces/{id}/members
 * Note: Different from ChatModels.AddMemberRequest (which is for group chats)
 */
@Serializable
data class AddOrgMemberRequest(
    @SerialName("user_id")
    val userId: String,  // UUID of user to add

    @SerialName("role")
    val role: String  // "admin", "editor", or "viewer" (not "owner")
)

/**
 * Add workspace member response
 * Returned from POST /api/v1/workspaces/{id}/members
 */
@Serializable
data class AddMemberResponse(
    @SerialName("user_id")
    val userId: String,

    @SerialName("role")
    val role: String,

    @SerialName("joined_at")
    val joinedAt: String
)

/**
 * Workspace error response
 * Returned on API errors
 */
@Serializable
data class WorkspaceErrorResponse(
    @SerialName("error")
    val error: ErrorDetail
) {
    @Serializable
    data class ErrorDetail(
        @SerialName("code")
        val code: String,  // e.g., "workspace_not_found"

        @SerialName("message")
        val message: String,  // Human-readable error message

        @SerialName("details")
        val details: kotlinx.serialization.json.JsonObject? = null  // Optional additional context
    )
}

// ============================================================================
// Enum Classes for Workspace Roles
// ============================================================================

/**
 * Workspace role enum
 * Matches backend permissions system
 */
enum class WorkspaceRole(val value: String) {
    OWNER("owner"),
    ADMIN("admin"),
    EDITOR("editor"),
    VIEWER("viewer");

    companion object {
        fun fromString(value: String): WorkspaceRole? {
            return values().find { it.value.equals(value, ignoreCase = true) }
        }
    }

    /**
     * Check if role has edit permissions
     */
    fun canEdit(): Boolean = this in listOf(OWNER, ADMIN, EDITOR)

    /**
     * Check if role has admin permissions
     */
    fun canAdmin(): Boolean = this in listOf(OWNER, ADMIN)

    /**
     * Check if role is owner
     */
    fun isOwner(): Boolean = this == OWNER
}
