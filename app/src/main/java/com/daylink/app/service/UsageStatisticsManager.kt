/**
 * UsageStatisticsManager.kt - Application Usage Tracking and Analytics Service
 *
 * Part of Android Native Refactoring (Feature 017) implementing comprehensive usage
 * analytics for voice assistant interactions. Tracks messages, session time, features,
 * and calculates daily/weekly/monthly/all-time statistics with streak tracking.
 *
 * **Architecture Layer**: Service Layer - Analytics and Metrics
 * **Service Type**: Singleton Manager with Room Database persistence
 * **Lifecycle**: Application lifetime - initialized on first getInstance() call
 *
 * **Key Responsibilities**:
 * - Record user interactions (messages, voice inputs, text inputs)
 * - Track session duration and feature usage
 * - Calculate usage statistics (daily, weekly, monthly, all-time)
 * - Compute usage streaks (current streak, longest streak)
 * - Provide Flow-based reactive queries for UI updates
 * - Automatic data cleanup (removes data >365 days old)
 *
 * **Statistics Tracked**:
 * - Messages count (total, voice, text)
 * - Session time (seconds per day, aggregated)
 * - Characters typed and words spoken
 * - Average response time
 * - Most active hour of day
 * - Favorite features
 * - Usage streaks (days used consecutively)
 *
 * **Database Schema**:
 * - UsageStatistics table with date as primary key
 * - Daily aggregation of all metrics
 * - Room DAO with suspend functions and Flow queries
 *
 * **Statistics Aggregations**:
 * - **Daily**: Today's usage (messages, time, inputs)
 * - **Weekly**: Last 7 days aggregated (average per day, most active day)
 * - **Monthly**: Last 30 days aggregated (total hours, most active week)
 * - **All-Time**: Since first use (total days, streaks, first use date)
 *
 * **Streak Calculation**:
 * - Current streak: Consecutive days from today with messages > 0
 * - Longest streak: Maximum consecutive days with messages > 0 in history
 * - Breaks on any day with 0 messages
 *
 * **Thread Safety**: Uses CoroutineScope(SupervisorJob + Dispatchers.IO) for async operations
 *
 * **Performance**:
 * - LRU cleanup keeps last 365 days only
 * - Daily aggregation prevents per-message overhead
 * - Flow-based queries for reactive UI updates
 *
 * @since 2025-01-14 (Phase 3)
 * @see UsageStatistics
 * @see UsageStatisticsDao
 * @see AppDatabase
 */
package com.daylink.app.service

import android.content.Context
import android.util.Log
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.UsageStatistics
import com.daylink.app.data.UsageStatisticsDao
import com.daylink.app.data.UsageStatisticsSummary
import com.daylink.app.data.UsageStatisticsWeekly
import com.daylink.app.data.UsageStatisticsMonthly
import com.daylink.app.data.UsageStatisticsAllTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

/**
 * UsageStatisticsManager - Singleton service for tracking app usage analytics
 *
 * Provides comprehensive usage tracking with daily aggregation, reactive Flow queries,
 * and automatic data cleanup. Thread-safe with singleton pattern and coroutine-based async.
 *
 * **Usage Example**:
 * ```kotlin
 * val manager = UsageStatisticsManager.getInstance(context)
 *
 * // Record message sent
 * manager.recordMessage(isVoiceInput = true, responseTimeMs = 1500, wordsCount = 10)
 *
 * // Record session time
 * manager.recordSessionTime(timeSeconds = 120)
 *
 * // Get today's stats (reactive)
 * lifecycleScope.launch {
 *     manager.getTodayStatisticsFlow().collect { stats ->
 *         updateUI(stats)
 *     }
 * }
 *
 * // Get full summary (suspend)
 * lifecycleScope.launch {
 *     val summary = manager.getUsageStatisticsSummary()
 *     displaySummary(summary)
 * }
 * ```
 *
 * **Cleanup**:
 * Call cleanupOldData() periodically to remove data older than 365 days.
 * Recommended: Weekly or monthly cleanup via WorkManager.
 */
class UsageStatisticsManager private constructor(private val context: Context) {
    
    private val database = AppDatabase.get(context)
    private val dao: UsageStatisticsDao = database.usageStatisticsDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    
    companion object {
        private const val TAG = "UsageStatisticsManager"
        @Volatile
        private var INSTANCE: UsageStatisticsManager? = null
        
        fun getInstance(context: Context): UsageStatisticsManager {
            return INSTANCE ?: synchronized(this) {
                try {
                    INSTANCE ?: UsageStatisticsManager(context.applicationContext).also { INSTANCE = it }
                } catch (e: Exception) {
                    Log.e(TAG, "Error creating UsageStatisticsManager: ${e.message}", e)
                    throw e
                }
            }
        }
    }
    
    // Record usage events
    fun recordMessage(isVoiceInput: Boolean, responseTimeMs: Long = 0, charactersCount: Int = 0, wordsCount: Int = 0) {
        scope.launch {
            try {
                val today = getTodayDate()
                val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                
                val existing = dao.getStatisticsForDate(today) ?: UsageStatistics(date = today)
                
                val updated = existing.copy(
                    messagesCount = existing.messagesCount + 1,
                    voiceInputsCount = existing.voiceInputsCount + if (isVoiceInput) 1 else 0,
                    textInputsCount = existing.textInputsCount + if (!isVoiceInput) 1 else 0,
                    charactersTyped = existing.charactersTyped + charactersCount,
                    wordsSpoken = existing.wordsSpoken + wordsCount,
                    averageResponseTime = if (responseTimeMs > 0) {
                        (existing.averageResponseTime * existing.messagesCount + responseTimeMs) / (existing.messagesCount + 1)
                    } else existing.averageResponseTime,
                    mostUsedHour = currentHour // Could be more sophisticated
                )
                
                dao.insertOrUpdateStatistics(updated)
                Log.d(TAG, "Recorded message: voice=$isVoiceInput, chars=$charactersCount, words=$wordsCount")
            } catch (e: Exception) {
                Log.e(TAG, "Error recording message statistics: ${e.message}")
            }
        }
    }
    
    fun recordSessionTime(timeSeconds: Int) {
        scope.launch {
            try {
                val today = getTodayDate()
                val existing = dao.getStatisticsForDate(today) ?: UsageStatistics(date = today)
                
                val updated = existing.copy(
                    totalTimeSeconds = existing.totalTimeSeconds + timeSeconds
                )
                
                dao.insertOrUpdateStatistics(updated)
                Log.d(TAG, "Recorded session time: ${timeSeconds}s")
            } catch (e: Exception) {
                Log.e(TAG, "Error recording session time: ${e.message}")
            }
        }
    }
    
    fun recordFeatureUsage(feature: String) {
        scope.launch {
            try {
                val today = getTodayDate()
                val existing = dao.getStatisticsForDate(today) ?: UsageStatistics(date = today)
                
                val updated = existing.copy(
                    favoriteFeature = feature
                )
                
                dao.insertOrUpdateStatistics(updated)
                Log.d(TAG, "Recorded feature usage: $feature")
            } catch (e: Exception) {
                Log.e(TAG, "Error recording feature usage: ${e.message}")
            }
        }
    }
    
    // Get statistics
    suspend fun getTodayStatistics(): UsageStatistics {
        return dao.getStatisticsForDate(getTodayDate()) ?: UsageStatistics(date = getTodayDate())
    }
    
    fun getTodayStatisticsFlow(): Flow<UsageStatistics?> {
        return dao.getStatisticsForDateFlow(getTodayDate())
    }
    
    suspend fun getUsageStatisticsSummary(): UsageStatisticsSummary {
        val today = getTodayStatistics()
        val weekly = getWeeklyStatistics()
        val monthly = getMonthlyStatistics()
        val allTime = getAllTimeStatistics()
        
        return UsageStatisticsSummary(today, weekly, monthly, allTime)
    }
    
    private suspend fun getWeeklyStatistics(): UsageStatisticsWeekly {
        val weekStart = getDateDaysAgo(6)
        val weekEnd = getTodayDate()
        
        val weeklyData = dao.getStatisticsInRange(weekStart, weekEnd)
        
        val totalMessages = weeklyData.sumOf { it.messagesCount }
        val totalVoiceInputs = weeklyData.sumOf { it.voiceInputsCount }
        val totalTextInputs = weeklyData.sumOf { it.textInputsCount }
        val totalTimeMinutes = weeklyData.sumOf { it.totalTimeSeconds } / 60
        val averageMessagesPerDay = totalMessages / 7.0f
        val mostActiveDay = weeklyData.maxByOrNull { it.messagesCount }?.date ?: "No data"
        
        return UsageStatisticsWeekly(
            totalMessages, totalVoiceInputs, totalTextInputs, totalTimeMinutes,
            averageMessagesPerDay, mostActiveDay
        )
    }
    
    private suspend fun getMonthlyStatistics(): UsageStatisticsMonthly {
        val monthStart = getDateDaysAgo(29)
        val monthEnd = getTodayDate()
        
        val monthlyData = dao.getStatisticsInRange(monthStart, monthEnd)
        
        val totalMessages = monthlyData.sumOf { it.messagesCount }
        val totalVoiceInputs = monthlyData.sumOf { it.voiceInputsCount }
        val totalTextInputs = monthlyData.sumOf { it.textInputsCount }
        val totalTimeHours = monthlyData.sumOf { it.totalTimeSeconds } / 3600
        val averageMessagesPerDay = totalMessages / 30.0f
        val mostActiveWeek = "Week of ${monthlyData.maxByOrNull { it.messagesCount }?.date ?: "No data"}"
        
        return UsageStatisticsMonthly(
            totalMessages, totalVoiceInputs, totalTextInputs, totalTimeHours,
            averageMessagesPerDay, mostActiveWeek
        )
    }
    
    private suspend fun getAllTimeStatistics(): UsageStatisticsAllTime {
        val totalMessages = dao.getTotalMessages() ?: 0
        val totalVoiceInputs = dao.getTotalVoiceInputs() ?: 0
        val totalTextInputs = dao.getTotalTextInputs() ?: 0
        val totalTimeSeconds = dao.getTotalTimeSeconds() ?: 0
        val totalTimeDays = totalTimeSeconds / (24.0f * 3600.0f)
        val daysUsed = dao.getTotalActiveDays()
        val firstUseDate = dao.getFirstUseDate() ?: getTodayDate()
        
        // Calculate streaks (simplified)
        val recentData = dao.getRecentStatistics()
        val currentStreak = calculateCurrentStreak(recentData)
        val longestStreak = calculateLongestStreak(recentData)
        
        return UsageStatisticsAllTime(
            totalMessages, totalVoiceInputs, totalTextInputs, totalTimeDays,
            daysUsed, firstUseDate, longestStreak, currentStreak
        )
    }
    
    private fun calculateCurrentStreak(data: List<UsageStatistics>): Int {
        if (data.isEmpty()) return 0
        
        var streak = 0
        val today = Calendar.getInstance()
        
        for (i in 0 until data.size) {
            try {
                val messageDate = dateFormat.parse(data[i].date) ?: break
                val messageCalendar = Calendar.getInstance()
                messageCalendar.time = messageDate
                
                val expectedDate = Calendar.getInstance()
                expectedDate.time = today.time
                expectedDate.add(Calendar.DAY_OF_YEAR, -i)
                
                if (isSameDay(messageCalendar, expectedDate) && data[i].messagesCount > 0) {
                    streak++
                } else {
                    break
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing date ${data[i].date}: ${e.message}")
                break
            }
        }
        
        return streak
    }
    
    private fun calculateLongestStreak(data: List<UsageStatistics>): Int {
        if (data.isEmpty()) return 0
        
        var maxStreak = 0
        var currentStreak = 0
        var lastDate: Calendar? = null
        
        for (stat in data.sortedBy { it.date }) {
            try {
                val date = dateFormat.parse(stat.date) ?: continue
                val currentDate = Calendar.getInstance()
                currentDate.time = date
                
                if (stat.messagesCount > 0) {
                    if (lastDate == null || isDaysApart(lastDate!!, currentDate, 1)) {
                        currentStreak++
                    } else {
                        currentStreak = 1
                    }
                    maxStreak = maxOf(maxStreak, currentStreak)
                    lastDate = Calendar.getInstance()
                    lastDate!!.time = date
                } else {
                    currentStreak = 0
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error parsing date ${stat.date}: ${e.message}")
                continue
            }
        }
        
        return maxStreak
    }
    
    // Clean up old data
    fun cleanupOldData() {
        scope.launch {
            try {
                val cutoffDate = getDateDaysAgo(365)
                dao.deleteOldStatistics(cutoffDate)
                Log.d(TAG, "Cleaned up statistics older than $cutoffDate")
            } catch (e: Exception) {
                Log.e(TAG, "Error cleaning up old statistics: ${e.message}")
            }
        }
    }
    
    private fun getTodayDate(): String = dateFormat.format(Date())
    
    private fun getDateDaysAgo(days: Int): String {
        val calendar = Calendar.getInstance()
        calendar.add(Calendar.DAY_OF_YEAR, -days)
        return dateFormat.format(calendar.time)
    }
    
    private fun isSameDay(cal1: Calendar, cal2: Calendar): Boolean {
        return cal1.get(Calendar.YEAR) == cal2.get(Calendar.YEAR) &&
               cal1.get(Calendar.DAY_OF_YEAR) == cal2.get(Calendar.DAY_OF_YEAR)
    }
    
    private fun isDaysApart(date1: Calendar, date2: Calendar, days: Int): Boolean {
        val diffInMs = abs(date2.timeInMillis - date1.timeInMillis)
        val diffInDays = diffInMs / (1000 * 60 * 60 * 24)
        return diffInDays == days.toLong()
    }
}