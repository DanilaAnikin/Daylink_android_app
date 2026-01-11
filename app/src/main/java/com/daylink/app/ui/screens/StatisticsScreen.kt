package com.daylink.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daylink.app.data.UsageStatistics
import com.daylink.app.data.UsageStatisticsSummary
import com.daylink.app.service.UsageStatisticsManager
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val statisticsManager = remember { 
        try {
            UsageStatisticsManager.getInstance(context)
        } catch (e: Exception) {
            android.util.Log.e("StatisticsScreen", "Failed to create statistics manager: ${e.message}", e)
            null
        }
    }
    
    var summaryData by remember { mutableStateOf<UsageStatisticsSummary?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    
    // Load statistics
    LaunchedEffect(statisticsManager) {
        if (statisticsManager != null) {
            scope.launch {
                try {
                    summaryData = statisticsManager.getUsageStatisticsSummary()
                } catch (e: Exception) {
                    android.util.Log.e("StatisticsScreen", "Error loading statistics: ${e.message}", e)
                    summaryData = null
                } finally {
                    isLoading = false
                }
            }
        } else {
            isLoading = false
        }
    }
    
    Scaffold(
        topBar = {
            TopAppBar(
                title = { 
                    Text(
                        "Usage Statistics",
                        fontWeight = FontWeight.Medium
                    ) 
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                )
            )
        }
    ) { padding ->
        if (isLoading) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                summaryData?.let { summary ->
                    
                    // Today's Statistics
                    StatisticsSection(
                        title = "Today",
                        icon = Icons.Default.Today,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        TodayStatisticsContent(summary.today)
                    }
                    
                    // This Week
                    StatisticsSection(
                        title = "This Week",
                        icon = Icons.Default.DateRange,
                        color = MaterialTheme.colorScheme.secondary
                    ) {
                        WeeklyStatisticsContent(summary.thisWeek)
                    }
                    
                    // This Month
                    StatisticsSection(
                        title = "This Month",
                        icon = Icons.Default.CalendarMonth,
                        color = MaterialTheme.colorScheme.tertiary
                    ) {
                        MonthlyStatisticsContent(summary.thisMonth)
                    }
                    
                    // All Time
                    StatisticsSection(
                        title = "All Time",
                        icon = Icons.Default.Timeline,
                        color = MaterialTheme.colorScheme.error
                    ) {
                        AllTimeStatisticsContent(summary.allTime)
                    }
                } ?: run {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                if (statisticsManager == null) "Statistics unavailable" else "No statistics available",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                if (statisticsManager == null) "Unable to load statistics system" else "Start using the app to see your usage statistics",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.7f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatisticsSection(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    color: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.1f)
        ),
        border = CardDefaults.outlinedCardBorder().copy(
            brush = androidx.compose.ui.graphics.SolidColor(color.copy(alpha = 0.3f)),
            width = 1.dp
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = color
                )
            }
            content()
        }
    }
}

@Composable
private fun TodayStatisticsContent(today: UsageStatistics) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StatisticItem("Messages", today.messagesCount.toString(), Icons.Default.Chat)
        StatisticItem("Voice Inputs", today.voiceInputsCount.toString(), Icons.Default.Mic)
        StatisticItem("Text Inputs", today.textInputsCount.toString(), Icons.Default.Keyboard)
    }
    
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StatisticItem("Time Used", "${(today.totalTimeSeconds / 60)} min", Icons.Default.Schedule)
        StatisticItem("Characters", today.charactersTyped.toString(), Icons.Default.TextFields)
        StatisticItem("Words Spoken", today.wordsSpoken.toString(), Icons.Default.RecordVoiceOver)
    }
    
    if (today.averageResponseTime > 0) {
        StatisticItem(
            "Avg Response", 
            "${today.averageResponseTime.roundToInt()}ms", 
            Icons.Default.Speed,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun WeeklyStatisticsContent(week: com.daylink.app.data.UsageStatisticsWeekly) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StatisticItem("Messages", week.totalMessages.toString(), Icons.Default.Chat)
        StatisticItem("Voice Inputs", week.totalVoiceInputs.toString(), Icons.Default.Mic)
        StatisticItem("Time", "${week.totalTimeMinutes} min", Icons.Default.Schedule)
    }
    
    StatisticItem(
        "Daily Average", 
        "${week.averageMessagesPerDay.roundToInt()} messages", 
        Icons.Default.TrendingUp,
        modifier = Modifier.fillMaxWidth()
    )
    
    StatisticItem(
        "Most Active Day", 
        week.mostActiveDay, 
        Icons.Default.Star,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun MonthlyStatisticsContent(month: com.daylink.app.data.UsageStatisticsMonthly) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StatisticItem("Messages", month.totalMessages.toString(), Icons.Default.Chat)
        StatisticItem("Voice Inputs", month.totalVoiceInputs.toString(), Icons.Default.Mic)
        StatisticItem("Time", "${month.totalTimeHours}h", Icons.Default.Schedule)
    }
    
    StatisticItem(
        "Daily Average", 
        "${month.averageMessagesPerDay.roundToInt()} messages", 
        Icons.Default.TrendingUp,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun AllTimeStatisticsContent(allTime: com.daylink.app.data.UsageStatisticsAllTime) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StatisticItem("Total Messages", allTime.totalMessages.toString(), Icons.Default.Chat)
        StatisticItem("Days Used", allTime.daysUsed.toString(), Icons.Default.CalendarToday)
        StatisticItem("Total Time", "${allTime.totalTimeDays.roundToInt()}d", Icons.Default.Schedule)
    }
    
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        StatisticItem("Current Streak", "${allTime.currentStreak} days", Icons.Default.Whatshot)
        StatisticItem("Longest Streak", "${allTime.longestStreak} days", Icons.Default.EmojiEvents)
    }
    
    StatisticItem(
        "First Use", 
        allTime.firstUseDate, 
        Icons.Default.FirstPage,
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun StatisticItem(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}