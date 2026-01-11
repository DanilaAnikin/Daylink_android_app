package com.daylink.app.data.local.enums

/**
 * Workspace role enum for role-based access control (RBAC)
 *
 * Defines the permission levels for workspace members:
 * - OWNER: Full control including workspace deletion and member management
 * - ADMIN: Manage members and edit all content, but cannot delete workspace
 * - EDITOR: Create and edit own content, comment on others' content
 * - VIEWER: Read-only access, cannot create or edit any content
 *
 * Used by WorkspaceMembershipEntity and permission checks in repositories.
 *
 * @see com.daylink.app.data.local.entities.WorkspaceMembershipEntity
 * @see com.daylink.app.data.repository.ProjectRepositoryImpl
 * @see com.daylink.app.data.repository.IssueRepositoryImpl
 */
enum class WorkspaceRole {
    OWNER,
    ADMIN,
    EDITOR,
    VIEWER;

    /**
     * Check if this role has edit permissions (can create/edit/delete content)
     * @return true if role is OWNER, ADMIN, or EDITOR
     */
    fun canEdit(): Boolean = this in listOf(OWNER, ADMIN, EDITOR)

    /**
     * Check if this role has admin permissions (can manage workspace members)
     * @return true if role is OWNER or ADMIN
     */
    fun isAdmin(): Boolean = this in listOf(OWNER, ADMIN)

    companion object {
        /**
         * Convert string role to enum with case-insensitive matching
         * @param role String role name (e.g., "owner", "VIEWER")
         * @return WorkspaceRole enum value
         * @throws IllegalArgumentException if role string is invalid
         */
        fun fromString(role: String): WorkspaceRole {
            return valueOf(role.uppercase())
        }
    }
}
