package com.daylink.app.data.local.models

import com.daylink.app.data.local.enums.SortOrder
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.decodeFromString

/**
 * ViewConfiguration.kt - Data classes for database view filter/sort configuration
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Database Views)
 * Task: T087
 *
 * Provides type-safe parsing of JSON configuration from DatabaseViewEntity:
 * - Filters: Map<String, List<String>> for multi-value field filters
 * - Sorts: List<Sort> for ordered sorting configuration
 *
 * Example JSON:
 * filters: {"status": ["NEW", "TRIAGED"], "severity": ["HIGH", "CRITICAL"]}
 * sorts: [{"field": "severity", "order": "DESC"}, {"field": "created_at", "order": "DESC"}]
 *
 * @since 2025-10-19
 */

/**
 * Sort configuration for database views
 *
 * @property field The field name to sort by (e.g., "severity", "created_at", "priority")
 * @property order Sort direction (ASC or DESC)
 */
@Serializable
data class Sort(
    val field: String,
    val order: SortOrder
)

/**
 * Filter configuration for database views
 *
 * Filters are represented as a map where:
 * - Key: Field name (e.g., "status", "severity", "assignee_id")
 * - Value: List of allowed values (OR semantics within field, AND across fields)
 *
 * Example:
 * {
 *   "status": ["NEW", "TRIAGED"],      // status IN (NEW, TRIAGED)
 *   "severity": ["HIGH", "CRITICAL"]   // AND severity IN (HIGH, CRITICAL)
 * }
 */
typealias Filters = Map<String, List<String>>

/**
 * ViewConfiguration - Parsed configuration from DatabaseViewEntity
 *
 * @property filters Field filters (null = no filters)
 * @property sorts Sort configuration (null = default sort by created_at DESC)
 * @property visibleColumns Columns to display (null = all columns)
 * @property groupBy Grouping configuration for Board view (null = no grouping)
 */
data class ViewConfiguration(
    val filters: Filters? = null,
    val sorts: List<Sort>? = null,
    val visibleColumns: List<String>? = null,
    val groupBy: GroupBy? = null
)

/**
 * GroupBy configuration for Board view
 *
 * @property field The field to group by (e.g., "status" for status-based columns)
 */
@Serializable
data class GroupBy(
    val field: String
)

/**
 * Configuration parser for DatabaseViewEntity JSON fields
 */
object ViewConfigurationParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /**
     * Parses filters JSON string to Filters map
     *
     * @param filtersJson JSON string (e.g., '{"status": ["NEW", "TRIAGED"]}')
     * @return Filters map, or null if JSON is null/invalid
     */
    fun parseFilters(filtersJson: String?): Filters? {
        if (filtersJson.isNullOrBlank()) return null
        return try {
            json.decodeFromString<Filters>(filtersJson)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Parses sorts JSON string to List<Sort>
     *
     * @param sortsJson JSON string (e.g., '[{"field": "severity", "order": "DESC"}]')
     * @return List of Sort, or null if JSON is null/invalid
     */
    fun parseSorts(sortsJson: String?): List<Sort>? {
        if (sortsJson.isNullOrBlank()) return null
        return try {
            json.decodeFromString<List<Sort>>(sortsJson)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Parses visibleColumns JSON string to List<String>
     *
     * @param visibleColumnsJson JSON string (e.g., '["title", "status", "severity"]')
     * @return List of column names, or null if JSON is null/invalid
     */
    fun parseVisibleColumns(visibleColumnsJson: String?): List<String>? {
        if (visibleColumnsJson.isNullOrBlank()) return null
        return try {
            json.decodeFromString<List<String>>(visibleColumnsJson)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Parses groupBy JSON string to GroupBy
     *
     * @param groupByJson JSON string (e.g., '{"field": "status"}')
     * @return GroupBy configuration, or null if JSON is null/invalid
     */
    fun parseGroupBy(groupByJson: String?): GroupBy? {
        if (groupByJson.isNullOrBlank()) return null
        return try {
            json.decodeFromString<GroupBy>(groupByJson)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Parses complete ViewConfiguration from DatabaseViewEntity
     *
     * @param filtersJson Filters JSON string
     * @param sortsJson Sorts JSON string
     * @param visibleColumnsJson VisibleColumns JSON string
     * @param groupByJson GroupBy JSON string
     * @return Parsed ViewConfiguration
     */
    fun parseViewConfiguration(
        filtersJson: String?,
        sortsJson: String?,
        visibleColumnsJson: String?,
        groupByJson: String?
    ): ViewConfiguration {
        return ViewConfiguration(
            filters = parseFilters(filtersJson),
            sorts = parseSorts(sortsJson),
            visibleColumns = parseVisibleColumns(visibleColumnsJson),
            groupBy = parseGroupBy(groupByJson)
        )
    }
}
