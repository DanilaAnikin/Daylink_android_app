/**
 * Status values for project lifecycle management.
 *
 * Tracks the current state of a project from inception through completion or archival.
 * Status transitions typically follow: ACTIVE → COMPLETED or ACTIVE → ARCHIVED.
 *
 * ## Status Values
 * - **ACTIVE**: Project is currently being worked on (default for new projects)
 * - **ON_HOLD**: Project work is temporarily paused
 * - **COMPLETED**: All project tasks are done, project goals achieved
 * - **ARCHIVED**: Project is no longer active and hidden from default views
 *
 * ## Usage Example
 * ```kotlin
 * val project = ProjectEntity(
 *     id = "proj-123",
 *     title = "Q1 Platform Migration",
 *     status = ProjectStatus.ACTIVE,
 *     // ... other fields
 * )
 *
 * // Update project status when complete
 * project.copy(status = ProjectStatus.COMPLETED)
 * ```
 *
 * ## Filtering
 * Default project views filter to ACTIVE and ON_HOLD.
 * ARCHIVED projects require explicit filter selection.
 *
 * ## Storage
 * Stored in Room database as String (enum name) via TypeConverter.
 * See [Converters.fromProjectStatus] and [Converters.toProjectStatus].
 *
 * @see ProjectEntity
 */
package com.daylink.app.data.local.enums

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class ProjectStatus {
    /** Project is currently being worked on */
    @SerialName("active")
    ACTIVE,

    /** Project work is temporarily paused */
    @SerialName("on_hold")
    ON_HOLD,

    /** All project tasks are done, project goals achieved */
    @SerialName("completed")
    COMPLETED,

    /** Project is no longer active and hidden from default views */
    @SerialName("archived")
    ARCHIVED
}
