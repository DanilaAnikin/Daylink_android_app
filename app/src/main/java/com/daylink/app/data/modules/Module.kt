package com.daylink.app.data.modules

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName

/**
 * Represents a pluggable module from the backend.
 *
 * This model matches the backend ModuleResponse schema and is used
 * for parsing API responses from /api/v1/modules.
 *
 * @property identifier Unique module identifier (e.g., "agents")
 * @property name Human-readable module name
 * @property description Module description
 * @property version Semver version string
 * @property enabled Platform-wide enabled status (backend-controlled)
 * @property icon Icon name (lucide-react naming, e.g., "bot")
 * @property navOrder Navigation sort order (lower = higher priority)
 * @property scope Application scope: "application" (shows in Applications menu) or "workspace" (workspace-level only)
 */
@Serializable
data class Module(
    val identifier: String,
    val name: String,
    val description: String,
    val version: String,
    val enabled: Boolean,
    val icon: String? = null,

    @SerialName("nav_order")
    val navOrder: Int = 100,

    val scope: String = "application"
)
