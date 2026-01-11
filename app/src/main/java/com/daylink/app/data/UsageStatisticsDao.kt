package com.daylink.app.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.*

@Dao
interface UsageStatisticsDao {
    
    @Query("SELECT * FROM usage_statistics WHERE date = :date")
    suspend fun getStatisticsForDate(date: String): UsageStatistics?
    
    @Query("SELECT * FROM usage_statistics WHERE date = :date")
    fun getStatisticsForDateFlow(date: String): Flow<UsageStatistics?>
    
    @Query("SELECT * FROM usage_statistics WHERE date >= :startDate AND date <= :endDate ORDER BY date DESC")
    suspend fun getStatisticsInRange(startDate: String, endDate: String): List<UsageStatistics>
    
    @Query("SELECT * FROM usage_statistics ORDER BY date DESC LIMIT 30")
    suspend fun getRecentStatistics(): List<UsageStatistics>
    
    @Query("SELECT COUNT(*) FROM usage_statistics WHERE messagesCount > 0")
    suspend fun getTotalActiveDays(): Int
    
    @Query("SELECT SUM(messagesCount) FROM usage_statistics")
    suspend fun getTotalMessages(): Int
    
    @Query("SELECT SUM(voiceInputsCount) FROM usage_statistics") 
    suspend fun getTotalVoiceInputs(): Int
    
    @Query("SELECT SUM(textInputsCount) FROM usage_statistics")
    suspend fun getTotalTextInputs(): Int
    
    @Query("SELECT SUM(totalTimeSeconds) FROM usage_statistics")
    suspend fun getTotalTimeSeconds(): Int
    
    @Query("SELECT MIN(date) FROM usage_statistics WHERE messagesCount > 0")
    suspend fun getFirstUseDate(): String?
    
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateStatistics(statistics: UsageStatistics)
    
    @Update
    suspend fun updateStatistics(statistics: UsageStatistics)
    
    @Query("DELETE FROM usage_statistics WHERE date < :cutoffDate")
    suspend fun deleteOldStatistics(cutoffDate: String)
    
    // Helper functions for common date operations
    companion object {
        private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        
        fun getTodayDate(): String {
            return dateFormat.format(Date())
        }
        
        fun getWeekStartDate(): String {
            val calendar = Calendar.getInstance()
            calendar.add(Calendar.DAY_OF_YEAR, -6)
            return dateFormat.format(calendar.time)
        }
        
        fun getMonthStartDate(): String {
            val calendar = Calendar.getInstance()
            calendar.add(Calendar.DAY_OF_YEAR, -29)
            return dateFormat.format(calendar.time)
        }
    }
}