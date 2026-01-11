/**
 * Target types for favorite items in workspace navigation.
 *
 * Defines which entity types can be favorited by users for quick access.
 * Favorites appear in horizontal scrollable section at top of sidebar (max 50 per workspace).
 *
 * ## Target Types
 * - **PAGE**: Favorited page (documentation, notes, wiki)
 * - **PROJECT**: Favorited project (tasks, issues, milestones)
 * - **SPACE**: Favorited space (organizational section)
 *
 * ## Unique Constraint
 * Only one favorite per (workspace_id, target_type, target_id) tuple.
 * Prevents duplicate favorites of the same entity.
 *
 * ## Usage Example
 * ```kotlin
 * val favorite = FavoriteEntity(
 *     workspaceId = "workspace-1",
 *     targetType = FavoriteTargetType.PAGE,
 *     targetId = "page-123",
 *     sortOrder = 0,
 *     addedAt = System.currentTimeMillis()
 * )
 * ```
 *
 * ## Polymorphic Relationship
 * ```
 * FavoriteEntity
 *     ├─ targetType = PAGE    → PageEntity
 *     ├─ targetType = PROJECT → ProjectEntity
 *     └─ targetType = SPACE   → SpaceEntity
 * ```
 *
 * @see FavoriteEntity
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class FavoriteTargetType {
    /** Favorited page (documentation, notes, wiki) */
    @SerialName("page")
    PAGE,

    /** Favorited project (tasks, issues, milestones) */
    @SerialName("project")
    PROJECT,

    /** Favorited space (organizational section) */
    @SerialName("space")
    SPACE
}
