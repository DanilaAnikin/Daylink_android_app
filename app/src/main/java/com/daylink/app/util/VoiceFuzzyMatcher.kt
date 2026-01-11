package com.daylink.app.util

import com.daylink.app.domain.models.Project
import com.daylink.app.domain.models.Task
import kotlin.math.min

/**
 * Fuzzy string matching helper for voice commands.
 * Uses Levenshtein distance algorithm to match user input to project/task names.
 */
object VoiceFuzzyMatcher {

    private const val MATCH_THRESHOLD = 3 // Maximum edit distance for a match

    /**
     * Matches a voice input string to a project from the given list.
     *
     * @param input The voice input string (e.g., "Q4 launch")
     * @param projects List of available projects
     * @return Matched project or null if no match/ambiguous
     */
    fun matchProject(input: String, projects: List<Project>): MatchResult<Project> {
        if (projects.isEmpty()) {
            return MatchResult.NotFound
        }

        val normalizedInput = normalizeForMatching(input)

        // Calculate distances for all projects
        val matches = projects.map { project ->
            val normalizedTitle = normalizeForMatching(project.title)
            val distance = levenshteinDistance(normalizedInput, normalizedTitle)
            ProjectMatch(project, distance)
        }.filter { it.distance <= MATCH_THRESHOLD }
            .sortedBy { it.distance }

        return when {
            matches.isEmpty() -> MatchResult.NotFound
            matches.size == 1 -> MatchResult.SingleMatch(matches.first().project)
            matches.size > 1 && matches[0].distance < matches[1].distance -> {
                // First match is significantly better
                MatchResult.SingleMatch(matches.first().project)
            }
            else -> {
                // Ambiguous - multiple matches with similar distances
                MatchResult.Ambiguous(matches.map { it.project })
            }
        }
    }

    /**
     * Matches a voice input string to a task from the given list.
     *
     * @param input The voice input string
     * @param tasks List of available tasks
     * @return Matched task or null if no match/ambiguous
     */
    fun matchTask(input: String, tasks: List<Task>): MatchResult<Task> {
        if (tasks.isEmpty()) {
            return MatchResult.NotFound
        }

        val normalizedInput = normalizeForMatching(input)

        // Calculate distances for all tasks
        val matches = tasks.map { task ->
            val normalizedTitle = normalizeForMatching(task.title)
            val distance = levenshteinDistance(normalizedInput, normalizedTitle)
            TaskMatch(task, distance)
        }.filter { it.distance <= MATCH_THRESHOLD }
            .sortedBy { it.distance }

        return when {
            matches.isEmpty() -> MatchResult.NotFound
            matches.size == 1 -> MatchResult.SingleMatch(matches.first().task)
            matches.size > 1 && matches[0].distance < matches[1].distance -> {
                MatchResult.SingleMatch(matches.first().task)
            }
            else -> {
                MatchResult.Ambiguous(matches.map { it.task })
            }
        }
    }

    /**
     * Calculates Levenshtein distance between two strings.
     * Returns the minimum number of single-character edits required to change one word into the other.
     */
    private fun levenshteinDistance(s1: String, s2: String): Int {
        val m = s1.length
        val n = s2.length

        val dp = Array(m + 1) { IntArray(n + 1) }

        // Initialize base cases
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j

        // Fill dp table
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1

                dp[i][j] = min(
                    min(
                        dp[i - 1][j] + 1,      // Deletion
                        dp[i][j - 1] + 1       // Insertion
                    ),
                    dp[i - 1][j - 1] + cost    // Substitution
                )
            }
        }

        return dp[m][n]
    }

    /**
     * Normalizes a string for matching by:
     * - Converting to lowercase
     * - Removing special characters
     * - Trimming whitespace
     */
    private fun normalizeForMatching(input: String): String {
        return input.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), "")
            .trim()
            .replace(Regex("\\s+"), " ")
    }

    /**
     * Data class for project match with distance
     */
    private data class ProjectMatch(val project: Project, val distance: Int)

    /**
     * Data class for task match with distance
     */
    private data class TaskMatch(val task: Task, val distance: Int)
}

/**
 * Sealed class representing the result of a fuzzy match operation.
 */
sealed class MatchResult<out T> {
    /**
     * Exactly one match found
     */
    data class SingleMatch<T>(val item: T) : MatchResult<T>()

    /**
     * Multiple ambiguous matches found
     */
    data class Ambiguous<T>(val items: List<T>) : MatchResult<T>()

    /**
     * No matches found
     */
    object NotFound : MatchResult<Nothing>()
}
