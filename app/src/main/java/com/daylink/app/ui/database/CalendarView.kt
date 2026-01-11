package com.daylink.app.ui.database

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daylink.app.domain.models.Issue
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * CalendarView.kt - Calendar grid view for issues
 *
 * Part of Feature 020: Phase 6 - User Story 4 (Manage Projects and Issues)
 * Task: T096
 *
 * Displays issues in a month calendar grid organized by created date.
 * Features:
 * - 7-column grid (days of week)
 * - Issues grouped by date
 * - Click handling for date cells
 *
 * **Design**: Material3 grid layout
 * **Performance**: LazyVerticalGrid for efficient rendering
 *
 * @param issues List of issues to display
 * @param onDateClick Callback when user clicks a date cell
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-19
 */
@Composable
fun CalendarView(
    issues: List<Issue>,
    onDateClick: (LocalDate, List<Issue>) -> Unit,
    modifier: Modifier = Modifier
) {
    // Group issues by created date
    val issuesByDate = issues.groupBy { issue ->
        try {
            // Convert kotlinx.datetime.Instant to java.time.LocalDate
            val javaInstant = java.time.Instant.ofEpochMilli(issue.createdAt.toEpochMilliseconds())
            javaInstant
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
        } catch (e: Exception) {
            LocalDate.now()
        }
    }

    // Get current month dates (simple implementation)
    val today = LocalDate.now()
    val firstDayOfMonth = today.withDayOfMonth(1)
    val lastDayOfMonth = today.withDayOfMonth(today.lengthOfMonth())

    val dates = mutableListOf<LocalDate>()
    var currentDate = firstDayOfMonth
    while (!currentDate.isAfter(lastDayOfMonth)) {
        dates.add(currentDate)
        currentDate = currentDate.plusDays(1)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        // Month header
        Text(
            text = today.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // Days of week header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach { day ->
                Text(
                    text = day,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Calendar grid
        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            contentPadding = PaddingValues(0.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items(dates) { date ->
                DateCell(
                    date = date,
                    issueCount = issuesByDate[date]?.size ?: 0,
                    onClick = { onDateClick(date, issuesByDate[date] ?: emptyList()) }
                )
            }
        }
    }
}

/**
 * DateCell - Single date cell in the calendar
 *
 * @param date The date this cell represents
 * @param issueCount Number of issues on this date
 * @param onClick Callback when cell is clicked
 */
@Composable
private fun DateCell(
    date: LocalDate,
    issueCount: Int,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier
            .aspectRatio(1f)
            .padding(2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyMedium
            )
            if (issueCount > 0) {
                Text(
                    text = "$issueCount",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
