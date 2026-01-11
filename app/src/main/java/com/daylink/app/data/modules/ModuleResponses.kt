package com.daylink.app.data.modules

import kotlinx.serialization.Serializable

/**
 * API response wrapper for GET /api/v1/modules.
 *
 * @property modules List of all detected modules
 */
@Serializable
data class ModulesResponse(
    val modules: List<Module>
)

/**
 * Lightweight API response for GET /api/v1/modules/enabled.
 *
 * @property enabled List of enabled module identifiers
 */
@Serializable
data class EnabledModulesResponse(
    val enabled: List<String>
)
