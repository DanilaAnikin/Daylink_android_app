package com.daylink.app.network.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Space DTO from API
 * Represents a space within a workspace
 */
@Serializable
data class SpaceDto(
    @SerialName("id")
    val id: String,

    @SerialName("workspace_id")
    val workspaceId: String,

    @SerialName("parent_space_id")
    val parentSpaceId: String? = null,

    @SerialName("name")
    val name: String,

    @SerialName("is_archived")
    val isArchived: Boolean = false,

    @SerialName("order_index")
    val orderIndex: Int? = null,

    @SerialName("created_by")
    val createdBy: String? = null,

    @SerialName("created_at")
    val createdAt: String,

    @SerialName("updated_at")
    val updatedAt: String
)

/**
 * Select space response from POST /api/v1/spaces/{space_id}/select
 */
@Serializable
data class SelectSpaceResponse(
    @SerialName("message")
    val message: String,
    @SerialName("selected_space_id")
    val selectedSpaceId: String
)
