package com.daylink.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.*

@Entity(tableName = "usage_statistics")
data class UsageStatistics(
    @PrimaryKey
    val date: String, // Format: YYYY-MM-DD
    val messagesCount: Int = 0,
    val voiceInputsCount: Int = 0,
    val textInputsCount: Int = 0,
    val totalTimeSeconds: Int = 0,
    val charactersTyped: Int = 0,
    val wordsSpoken: Int = 0,
    val averageResponseTime: Float = 0f,
    val mostUsedHour: Int = 12, // 0-23
    val favoriteFeature: String = "chat"
)

data class UsageStatisticsSummary(
    val today: UsageStatistics,
    val thisWeek: UsageStatisticsWeekly,
    val thisMonth: UsageStatisticsMonthly,
    val allTime: UsageStatisticsAllTime
)

data class UsageStatisticsWeekly(
    val totalMessages: Int,
    val totalVoiceInputs: Int,
    val totalTextInputs: Int,
    val totalTimeMinutes: Int,
    val averageMessagesPerDay: Float,
    val mostActiveDay: String
)

data class UsageStatisticsMonthly(
    val totalMessages: Int,
    val totalVoiceInputs: Int,
    val totalTextInputs: Int,
    val totalTimeHours: Int,
    val averageMessagesPerDay: Float,
    val mostActiveWeek: String
)

data class UsageStatisticsAllTime(
    val totalMessages: Int,
    val totalVoiceInputs: Int,
    val totalTextInputs: Int,
    val totalTimeDays: Float,
    val daysUsed: Int,
    val firstUseDate: String,
    val longestStreak: Int,
    val currentStreak: Int
)