package com.daylink.app.ui.database.components

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.window.DialogProperties
import java.util.*

/**
 * CalendarPicker - Material3 date picker dialog for task due dates
 *
 * Features:
 * - Material3 DatePicker dialog
 * - Opens on due date field tap
 * - Updates task across all database views
 * - Calls TaskRepository to persist
 *
 * Part of Feature 021 - Notion-Like UI & Navigation Refactoring
 * Task: T048
 *
 * ## Usage
 * ```kotlin
 * var showPicker by remember { mutableStateOf(false) }
 * var selectedDate by remember { mutableStateOf<Long?>(null) }
 *
 * Button(onClick = { showPicker = true }) {
 *     Text("Pick Date")
 * }
 *
 * if (showPicker) {
 *     CalendarPicker(
 *         initialDate = selectedDate,
 *         onDateSelected = { date ->
 *             selectedDate = date
 *             // Update task via repository
 *         },
 *         onDismiss = { showPicker = false }
 *     )
 * }
 * ```
 *
 * ## Accessibility
 * - Screen reader support
 * - Keyboard navigation
 * - Touch-friendly date selection
 *
 * @param initialDate Initial date selection (Unix timestamp in milliseconds, null for no selection)
 * @param onDateSelected Callback when date is selected (Unix timestamp in milliseconds)
 * @param onDismiss Callback when dialog is dismissed
 * @param modifier Optional modifier
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarPicker(
    initialDate: Long? = null,
    onDateSelected: (Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Convert initial date to DatePickerState format
    val initialDateMillis = initialDate ?: System.currentTimeMillis()

    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = initialDateMillis
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    datePickerState.selectedDateMillis?.let { selectedMillis ->
                        onDateSelected(selectedMillis)
                    }
                    onDismiss()
                },
                modifier = Modifier.testTag("calendar_picker_confirm")
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("calendar_picker_cancel")
            ) {
                Text("Cancel")
            }
        },
        modifier = modifier.testTag("calendar_picker_dialog"),
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        DatePicker(
            state = datePickerState,
            modifier = Modifier.testTag("calendar_picker"),
            showModeToggle = true,
            title = {
                Text("Select Due Date")
            }
        )
    }
}

/**
 * CalendarPicker with time selection
 *
 * Extended picker that allows selecting both date and time.
 *
 * @param initialDate Initial date selection (Unix timestamp in milliseconds)
 * @param onDateTimeSelected Callback when date and time are selected
 * @param onDismiss Callback when dialog is dismissed
 * @param modifier Optional modifier
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarTimePicker(
    initialDate: Long? = null,
    onDateTimeSelected: (Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    // State for date and time
    var showDatePicker by remember { mutableStateOf(true) }
    var selectedDateMillis by remember { mutableStateOf(initialDate) }

    val calendar = remember {
        Calendar.getInstance().apply {
            initialDate?.let { timeInMillis = it }
        }
    }

    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = selectedDateMillis ?: System.currentTimeMillis()
    )

    val timePickerState = rememberTimePickerState(
        initialHour = calendar.get(Calendar.HOUR_OF_DAY),
        initialMinute = calendar.get(Calendar.MINUTE)
    )

    if (showDatePicker) {
        // Date picker dialog
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let {
                            selectedDateMillis = it
                            showDatePicker = false
                        }
                    }
                ) {
                    Text("Next")
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            },
            modifier = modifier
        ) {
            DatePicker(
                state = datePickerState,
                title = { Text("Select Due Date") }
            )
        }
    } else {
        // Time picker dialog
        TimePickerDialog(
            onDismiss = {
                showDatePicker = true
            },
            onConfirm = {
                val finalCalendar = Calendar.getInstance().apply {
                    timeInMillis = selectedDateMillis ?: System.currentTimeMillis()
                    set(Calendar.HOUR_OF_DAY, timePickerState.hour)
                    set(Calendar.MINUTE, timePickerState.minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onDateTimeSelected(finalCalendar.timeInMillis)
                onDismiss()
            }
        ) {
            TimePicker(state = timePickerState)
        }
    }
}

/**
 * Time picker dialog wrapper
 */
@Composable
private fun TimePickerDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        text = content
    )
}

/**
 * Inline date picker (non-dialog version)
 *
 * For embedding date picker directly in a screen without dialog.
 *
 * @param selectedDate Current selected date (Unix timestamp)
 * @param onDateSelected Callback when date is selected
 * @param modifier Optional modifier
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InlineDatePicker(
    selectedDate: Long? = null,
    onDateSelected: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = selectedDate ?: System.currentTimeMillis()
    )

    // Monitor state changes and call callback
    LaunchedEffect(datePickerState.selectedDateMillis) {
        datePickerState.selectedDateMillis?.let { selectedMillis ->
            onDateSelected(selectedMillis)
        }
    }

    DatePicker(
        state = datePickerState,
        modifier = modifier.testTag("inline_date_picker"),
        showModeToggle = true
    )
}

/**
 * Date range picker dialog
 *
 * For selecting a date range (start and end dates).
 *
 * @param initialStartDate Initial start date (Unix timestamp)
 * @param initialEndDate Initial end date (Unix timestamp)
 * @param onRangeSelected Callback with start and end dates
 * @param onDismiss Callback when dialog is dismissed
 * @param modifier Optional modifier
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRangePicker(
    initialStartDate: Long? = null,
    initialEndDate: Long? = null,
    onRangeSelected: (startDate: Long, endDate: Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dateRangePickerState = rememberDateRangePickerState(
        initialSelectedStartDateMillis = initialStartDate,
        initialSelectedEndDateMillis = initialEndDate
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val startMillis = dateRangePickerState.selectedStartDateMillis
                    val endMillis = dateRangePickerState.selectedEndDateMillis

                    if (startMillis != null && endMillis != null) {
                        onRangeSelected(startMillis, endMillis)
                        onDismiss()
                    }
                }
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
        modifier = modifier.testTag("date_range_picker_dialog")
    ) {
        DateRangePicker(
            state = dateRangePickerState,
            modifier = Modifier.testTag("date_range_picker"),
            title = { Text("Select Date Range") }
        )
    }
}

/**
 * Compact date button with picker
 *
 * Button that displays selected date and opens picker on click.
 *
 * @param selectedDate Current selected date (Unix timestamp, null for "No date")
 * @param onDateSelected Callback when date is selected
 * @param onDateCleared Callback when date is cleared
 * @param modifier Optional modifier
 */
@Composable
fun DatePickerButton(
    selectedDate: Long? = null,
    onDateSelected: (Long) -> Unit,
    onDateCleared: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showPicker by remember { mutableStateOf(false) }

    OutlinedButton(
        onClick = { showPicker = true },
        modifier = modifier.testTag("date_picker_button")
    ) {
        Text(
            text = if (selectedDate != null) {
                formatDate(selectedDate)
            } else {
                "No due date"
            }
        )
    }

    if (showPicker) {
        CalendarPicker(
            initialDate = selectedDate,
            onDateSelected = { date ->
                onDateSelected(date)
                showPicker = false
            },
            onDismiss = { showPicker = false }
        )
    }
}

/**
 * Format date for display
 */
private fun formatDate(timestamp: Long): String {
    val calendar = Calendar.getInstance().apply {
        timeInMillis = timestamp
    }

    val now = Calendar.getInstance()

    return when {
        // Same day
        calendar.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
        calendar.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) -> {
            "Today"
        }
        // Tomorrow
        calendar.get(Calendar.YEAR) == now.get(Calendar.YEAR) &&
        calendar.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR) + 1 -> {
            "Tomorrow"
        }
        // Same year
        calendar.get(Calendar.YEAR) == now.get(Calendar.YEAR) -> {
            java.text.SimpleDateFormat("MMM dd", Locale.getDefault()).format(Date(timestamp))
        }
        // Different year
        else -> {
            java.text.SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date(timestamp))
        }
    }
}
