package com.daylink.app.ui.screens.notifications

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.domain.models.*
import com.daylink.app.ui.components.notifications.AppInfo
import com.daylink.app.ui.components.notifications.SearchableAppSelectorDialog
import com.daylink.app.ui.viewmodels.FilterCreateViewModel
import kotlinx.datetime.*
import timber.log.Timber
import java.util.UUID

/**
 * FilterCreateScreen - Create or edit advanced notification filters.
 *
 * Features:
 * - Filter name and description
 * - Action selector (ACCEPT/DENY)
 * - Priority slider (1-10)
 * - Text pattern with type (contains/regex)
 * - Source app filtering
 * - Date range selection
 * - Days of week selection
 * - Source type filtering
 * - Form validation
 * - Support for both create and edit modes
 * - Quick filter creation from notification (pre-population)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterCreateScreen(
    workspaceId: String,
    userId: String,
    filterId: String? = null,
    notificationId: String? = null,
    initialData: AdvancedNotificationFilter? = null,
    onNavigateBack: () -> Unit,
    onSave: (AdvancedNotificationFilter) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FilterCreateViewModel = hiltViewModel()
) {
    Timber.d("FilterCreateScreen composing - workspaceId=$workspaceId, userId=$userId, filterId=$filterId, notificationId=$notificationId")

    // Load filter if filterId is provided (edit mode)
    val loadedFilter by viewModel.existingFilter.collectAsState()
    val isLoading by viewModel.isSaving.collectAsState()

    // Load notification data if notificationId is provided (quick filter creation)
    val notificationData by viewModel.notificationData.collectAsState()

    // Use loaded filter or initialData
    val filterData = loadedFilter ?: initialData

    // Load filter on first composition if filterId is provided
    LaunchedEffect(filterId) {
        if (filterId != null) {
            viewModel.loadFilter(filterId)
        }
    }

    // Load notification on first composition if notificationId is provided
    LaunchedEffect(notificationId) {
        if (notificationId != null) {
            viewModel.loadNotification(notificationId, workspaceId)
        }
    }

    // Load available source apps for dropdown
    LaunchedEffect(workspaceId) {
        viewModel.loadAvailableSourceApps(workspaceId)
    }

    // Collect available source apps
    val availableSourceApps by viewModel.availableSourceApps.collectAsState()

    // Form state
    var filterName by remember(filterData) { mutableStateOf(filterData?.name ?: "") }
    var description by remember(filterData) { mutableStateOf(filterData?.description ?: "") }
    var selectedAction by remember(filterData) { mutableStateOf<FilterAction>(filterData?.action ?: FilterAction.ACCEPT) }
    var priority by remember(filterData) { mutableFloatStateOf((filterData?.priority ?: 5).toFloat()) }

    // Text pattern
    var textPattern by remember(filterData) { mutableStateOf(filterData?.criteria?.textPattern?.pattern ?: "") }
    var textPatternType by remember(filterData) { mutableStateOf(filterData?.criteria?.textPattern?.type ?: TextPatternType.CONTAINS) }

    // Source app
    var sourceAppPackage by remember(filterData) { mutableStateOf(filterData?.criteria?.sourceApp?.packageName ?: "") }
    var sourceAppName by remember(filterData) { mutableStateOf(filterData?.criteria?.sourceApp?.friendlyName ?: "") }

    // Pre-populate fields when notification data is loaded (quick filter creation)
    LaunchedEffect(notificationData) {
        notificationData?.let { notification ->
            // Only pre-populate if this is a new filter (not editing)
            if (filterData == null) {
                // Pre-populate source app from notification
                if (sourceAppPackage.isEmpty()) {
                    sourceAppPackage = notification.packageName ?: ""
                    sourceAppName = notification.friendlySourceApp ?: ""
                }

                // Pre-populate text pattern from notification message (first 100 chars)
                if (textPattern.isEmpty()) {
                    textPattern = notification.message.take(100)
                }

                // Generate suggested filter name: "<application> <first 3 words of message>"
                if (filterName.isEmpty()) {
                    val appName = notification.friendlySourceApp ?: "App"
                    val messageWords = notification.message.split(Regex("\\s+"))
                        .filter { it.isNotBlank() }
                        .take(3)
                        .joinToString(" ")
                    filterName = if (messageWords.isNotEmpty()) {
                        "$appName $messageWords"
                    } else {
                        "Filter from $appName"
                    }
                }

                // Default action to DENY for quick filtering
                selectedAction = FilterAction.DENY
            }
        }
    }

    // Date range
    var dateRangeEnabled by remember(filterData) { mutableStateOf(filterData?.criteria?.dateRange != null) }
    var startDateTime by remember(filterData) {
        mutableStateOf(
            filterData?.criteria?.dateRange?.start?.let {
                Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.currentSystemDefault())
            } ?: Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        )
    }
    var endDateTime by remember(filterData) {
        mutableStateOf(
            filterData?.criteria?.dateRange?.end?.let {
                Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.currentSystemDefault())
            } ?: Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        )
    }

    // Days of week
    var selectedDays by remember(filterData) {
        mutableStateOf(filterData?.criteria?.daysOfWeek?.days ?: emptySet())
    }

    // Source type
    var selectedSourceType by remember(filterData) { mutableStateOf(filterData?.criteria?.sourceType?.type) }

    // Validation errors
    var nameError by remember { mutableStateOf<String?>(null) }
    var criteriaError by remember { mutableStateOf<String?>(null) }
    var dateRangeError by remember { mutableStateOf<String?>(null) }
    var regexError by remember { mutableStateOf<String?>(null) }

    // Date/time pickers
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showStartTimePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }
    var showEndTimePicker by remember { mutableStateOf(false) }

    val startDatePickerState = rememberDatePickerState(
        initialSelectedDateMillis = startDateTime.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    )
    val endDatePickerState = rememberDatePickerState(
        initialSelectedDateMillis = endDateTime.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    )

    // Update date when picker selection changes
    LaunchedEffect(startDatePickerState.selectedDateMillis) {
        startDatePickerState.selectedDateMillis?.let { millis ->
            val newDate = Instant.fromEpochMilliseconds(millis)
                .toLocalDateTime(TimeZone.currentSystemDefault()).date
            startDateTime = LocalDateTime(
                newDate,
                startDateTime.time
            )
        }
    }

    LaunchedEffect(endDatePickerState.selectedDateMillis) {
        endDatePickerState.selectedDateMillis?.let { millis ->
            val newDate = Instant.fromEpochMilliseconds(millis)
                .toLocalDateTime(TimeZone.currentSystemDefault()).date
            endDateTime = LocalDateTime(
                newDate,
                endDateTime.time
            )
        }
    }

    // Helper function to quickly apply a filter with one criterion
    fun quickApply(criteriaName: String, buildCriteria: () -> FilterCriteria) {
        if (filterName.isBlank()) {
            filterName = "Quick Filter: $criteriaName"
        }

        val now = System.currentTimeMillis()
        val filter = AdvancedNotificationFilter(
            id = filterData?.id ?: UUID.randomUUID().toString(),
            workspaceId = workspaceId,
            userId = userId,
            name = filterName.trim(),
            description = description.trim().takeIf { it.isNotEmpty() },
            action = selectedAction,
            priority = priority.toInt(),
            isEnabled = filterData?.isEnabled ?: true,
            criteria = buildCriteria(),
            createdAt = filterData?.createdAt ?: now,
            updatedAt = now,
            deletedAt = null
        )
        onSave(filter)
    }

    // Check if at least one criterion is selected
    val hasAnyCriteria = textPattern.isNotBlank() ||
        sourceAppPackage.isNotBlank() ||
        dateRangeEnabled ||
        selectedDays.isNotEmpty() ||
        selectedSourceType != null

    // Validation
    fun validateForm(): Boolean {
        nameError = when {
            filterName.isBlank() -> "Filter name is required"
            filterName.length > 100 -> "Filter name must be 100 characters or less"
            else -> null
        }

        // Check if at least one criterion is set
        val hasTextPattern = textPattern.isNotBlank()
        val hasSourceApp = sourceAppPackage.isNotBlank()
        val hasDateRange = dateRangeEnabled
        val hasDaysOfWeek = selectedDays.isNotEmpty()
        val hasSourceType = selectedSourceType != null

        criteriaError = if (!hasTextPattern && !hasSourceApp && !hasDateRange && !hasDaysOfWeek && !hasSourceType) {
            "At least one criterion is required"
        } else {
            null
        }

        // Validate date range
        if (dateRangeEnabled) {
            val startMillis = startDateTime.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
            val endMillis = endDateTime.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
            dateRangeError = if (endMillis < startMillis) {
                "End date/time must be after start date/time"
            } else {
                null
            }
        } else {
            dateRangeError = null
        }

        // Validate regex pattern
        if (textPattern.isNotBlank() && textPatternType == TextPatternType.REGEX) {
            regexError = try {
                Regex(textPattern)
                null
            } catch (e: Exception) {
                "Invalid regex pattern: ${e.message}"
            }
        } else {
            regexError = null
        }

        return nameError == null && criteriaError == null && dateRangeError == null && regexError == null
    }

    // Save handler
    fun handleSave() {
        if (validateForm()) {
            val now = System.currentTimeMillis()
            val filter = AdvancedNotificationFilter(
                id = filterData?.id ?: UUID.randomUUID().toString(),
                workspaceId = workspaceId,
                userId = userId,
                name = filterName.trim(),
                description = description.trim().takeIf { it.isNotEmpty() },
                action = selectedAction,
                priority = priority.toInt(),
                isEnabled = filterData?.isEnabled ?: true,
                criteria = FilterCriteria(
                    textPattern = if (textPattern.isNotBlank()) {
                        TextPatternCriteria(textPattern, textPatternType)
                    } else null,
                    sourceApp = if (sourceAppPackage.isNotBlank()) {
                        SourceAppCriteria(
                            packageName = sourceAppPackage.trim(),
                            friendlyName = sourceAppName.trim().takeIf { it.isNotEmpty() }
                        )
                    } else null,
                    dateRange = if (dateRangeEnabled) {
                        DateRangeCriteria(
                            start = startDateTime.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds(),
                            end = endDateTime.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
                        )
                    } else null,
                    daysOfWeek = if (selectedDays.isNotEmpty()) {
                        DaysOfWeekCriteria(selectedDays)
                    } else null,
                    sourceType = selectedSourceType?.let { SourceTypeCriteria(it) }
                ),
                createdAt = filterData?.createdAt ?: now,
                updatedAt = now,
                deletedAt = null
            )
            onSave(filter)
        }
    }

    // Show loading indicator while loading filter
    if (isLoading && filterId != null) {
        Timber.d("FilterCreateScreen: showing loading indicator")
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator()
        }
        return
    }

    Timber.d("FilterCreateScreen: rendering Scaffold")
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = if (filterData != null) "Edit Filter" else "Create Filter",
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.semantics {
                            contentDescription = "Close"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Save Button at the top
            Button(
                onClick = { handleSave() },
                enabled = hasAnyCriteria,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .semantics {
                        contentDescription = "Save filter button"
                    },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasAnyCriteria) Color(0xFFD97757) else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (hasAnyCriteria) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Text(
                    text = "Save",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            // Filter Name
            OutlinedTextField(
                value = filterName,
                onValueChange = {
                    filterName = it
                    nameError = null
                },
                label = { Text("Filter Name *") },
                placeholder = { Text("e.g., Block work messages after hours") },
                isError = nameError != null,
                supportingText = nameError?.let { { Text(it) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Filter name field, required"
                    },
                singleLine = true
            )

            // Description
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                placeholder = { Text("Add notes about this filter") },
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Filter description field, optional"
                    },
                minLines = 2,
                maxLines = 4
            )

            // Action Selector
            ActionSelector(
                selectedAction = selectedAction,
                onActionSelected = { selectedAction = it }
            )

            // Priority Slider
            PrioritySlider(
                priority = priority,
                onPriorityChange = { priority = it }
            )

            // Text Pattern Section
            TextPatternSection(
                pattern = textPattern,
                onPatternChange = { textPattern = it; regexError = null },
                patternType = textPatternType,
                onPatternTypeChange = { textPatternType = it; regexError = null },
                regexError = regexError
            )

            // Source App Section
            SourceAppSection(
                packageName = sourceAppPackage,
                onPackageNameChange = { sourceAppPackage = it },
                friendlyName = sourceAppName,
                onFriendlyNameChange = { sourceAppName = it },
                availableApps = availableSourceApps
            )

            // Date Range Section
            DateRangeSection(
                enabled = dateRangeEnabled,
                onEnabledChange = {
                    dateRangeEnabled = it
                    dateRangeError = null
                },
                startDateTime = startDateTime,
                onStartDateClick = { showStartDatePicker = true },
                onStartTimeClick = { showStartTimePicker = true },
                endDateTime = endDateTime,
                onEndDateClick = { showEndDatePicker = true },
                onEndTimeClick = { showEndTimePicker = true },
                dateRangeError = dateRangeError
            )

            // Days of Week Section
            DaysOfWeekSection(
                selectedDays = selectedDays,
                onDaysChange = { selectedDays = it }
            )

            // Source Type Section
            SourceTypeSection(
                selectedSourceType = selectedSourceType,
                onSourceTypeChange = { selectedSourceType = it }
            )

            // Error Messages
            if (criteriaError != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = criteriaError!!,
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }

    // Date Pickers
    if (showStartDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(onClick = { showStartDatePicker = false }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = startDatePickerState)
        }
    }

    if (showEndDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = endDatePickerState)
        }
    }

    // Time Pickers
    if (showStartTimePicker) {
        TimePickerDialog(
            onDismissRequest = { showStartTimePicker = false },
            confirmButton = {
                TextButton(onClick = { showStartTimePicker = false }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartTimePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            val timePickerState = rememberTimePickerState(
                initialHour = startDateTime.hour,
                initialMinute = startDateTime.minute
            )
            TimePicker(state = timePickerState)
            LaunchedEffect(timePickerState.hour, timePickerState.minute) {
                startDateTime = LocalDateTime(
                    startDateTime.date,
                    LocalTime(timePickerState.hour, timePickerState.minute)
                )
            }
        }
    }

    if (showEndTimePicker) {
        TimePickerDialog(
            onDismissRequest = { showEndTimePicker = false },
            confirmButton = {
                TextButton(onClick = { showEndTimePicker = false }) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndTimePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            val timePickerState = rememberTimePickerState(
                initialHour = endDateTime.hour,
                initialMinute = endDateTime.minute
            )
            TimePicker(state = timePickerState)
            LaunchedEffect(timePickerState.hour, timePickerState.minute) {
                endDateTime = LocalDateTime(
                    endDateTime.date,
                    LocalTime(timePickerState.hour, timePickerState.minute)
                )
            }
        }
    }
}

@Composable
private fun ActionSelector(
    selectedAction: FilterAction,
    onActionSelected: (FilterAction) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Action",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = selectedAction == FilterAction.ACCEPT,
                    onClick = { onActionSelected(FilterAction.ACCEPT) },
                    label = { Text("Accept") },
                    modifier = Modifier.semantics {
                        contentDescription = if (selectedAction == FilterAction.ACCEPT) {
                            "Accept action selected"
                        } else {
                            "Accept action"
                        }
                    }
                )
                FilterChip(
                    selected = selectedAction == FilterAction.DENY,
                    onClick = { onActionSelected(FilterAction.DENY) },
                    label = { Text("Deny") },
                    modifier = Modifier.semantics {
                        contentDescription = if (selectedAction == FilterAction.DENY) {
                            "Deny action selected"
                        } else {
                            "Deny action"
                        }
                    }
                )
            }

            Text(
                text = if (selectedAction == FilterAction.ACCEPT) {
                    "Notifications matching this filter will be delivered"
                } else {
                    "Notifications matching this filter will be blocked"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PrioritySlider(
    priority: Float,
    onPriorityChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Priority",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = priority.toInt().toString(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Slider(
                value = priority,
                onValueChange = onPriorityChange,
                valueRange = 1f..10f,
                steps = 8, // 9 steps for 10 discrete values (1-10)
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = "Priority slider, current value ${priority.toInt()}"
                    }
            )

            Text(
                text = "Higher priority filters take precedence when multiple filters match",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TextPatternSection(
    pattern: String,
    onPatternChange: (String) -> Unit,
    patternType: TextPatternType,
    onPatternTypeChange: (TextPatternType) -> Unit,
    regexError: String?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Text Pattern",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = pattern,
                onValueChange = onPatternChange,
                label = { Text("Pattern") },
                placeholder = { Text("e.g., urgent, meeting") },
                isError = regexError != null,
                supportingText = regexError?.let { { Text(it) } },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilterChip(
                    selected = patternType == TextPatternType.CONTAINS,
                    onClick = { onPatternTypeChange(TextPatternType.CONTAINS) },
                    label = { Text("Contains") }
                )
                FilterChip(
                    selected = patternType == TextPatternType.REGEX,
                    onClick = { onPatternTypeChange(TextPatternType.REGEX) },
                    label = { Text("Regex") }
                )
            }

            if (patternType == TextPatternType.REGEX) {
                Text(
                    text = "Examples: ^urgent.* (starts with urgent), .*meeting.* (contains meeting)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SourceAppSection(
    packageName: String,
    onPackageNameChange: (String) -> Unit,
    friendlyName: String,
    onFriendlyNameChange: (String) -> Unit,
    availableApps: List<Pair<String, String>>,
    modifier: Modifier = Modifier
) {
    var showAppSelector by remember { mutableStateOf(false) }
    var customInputMode by remember { mutableStateOf(false) }

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Source App",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!customInputMode && availableApps.isNotEmpty()) {
                // Button to open searchable dialog
                OutlinedButton(
                    onClick = { showAppSelector = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = if (friendlyName.isNotBlank()) {
                                "Selected app: $friendlyName. Tap to change"
                            } else {
                                "Select an app"
                            }
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (friendlyName.isNotBlank()) friendlyName else "Select an app",
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (friendlyName.isNotBlank()) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        if (packageName.isNotBlank()) {
                            Text(
                                text = packageName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Switch to custom input option
                TextButton(
                    onClick = { customInputMode = true },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("Enter custom package name")
                }
            } else {
                // Custom input mode (or no apps available)
                OutlinedTextField(
                    value = packageName,
                    onValueChange = onPackageNameChange,
                    label = { Text("Package Name") },
                    placeholder = { Text("e.g., com.whatsapp") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = friendlyName,
                    onValueChange = onFriendlyNameChange,
                    label = { Text("Friendly Name (optional)") },
                    placeholder = { Text("e.g., WhatsApp") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (customInputMode && availableApps.isNotEmpty()) {
                    TextButton(
                        onClick = { customInputMode = false },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Select from list")
                    }
                }
            }
        }
    }

    // Searchable App Selector Dialog
    if (showAppSelector) {
        SearchableAppSelectorDialog(
            apps = availableApps.map { (appFriendlyName, appPackageName) ->
                AppInfo(
                    friendlyName = appFriendlyName,
                    packageName = appPackageName,
                    deviceCount = null // Could be enhanced to show device count if available
                )
            },
            selectedPackageName = packageName.takeIf { it.isNotBlank() },
            onAppSelected = { app ->
                onPackageNameChange(app.packageName)
                onFriendlyNameChange(app.friendlyName)
                showAppSelector = false
            },
            onCustomInput = {
                customInputMode = true
                showAppSelector = false
            },
            onDismiss = { showAppSelector = false },
            title = "Select Source App"
        )
    }
}

@Composable
private fun DateRangeSection(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    startDateTime: LocalDateTime,
    onStartDateClick: () -> Unit,
    onStartTimeClick: () -> Unit,
    endDateTime: LocalDateTime,
    onEndDateClick: () -> Unit,
    onEndTimeClick: () -> Unit,
    dateRangeError: String?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Date Range",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange
                )
            }

            if (enabled) {
                // Start date/time
                Text(
                    text = "Start",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onStartDateClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(startDateTime.date.toString())
                    }
                    OutlinedButton(
                        onClick = onStartTimeClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(String.format("%02d:%02d", startDateTime.hour, startDateTime.minute))
                    }
                }

                // End date/time
                Text(
                    text = "End",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = onEndDateClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(endDateTime.date.toString())
                    }
                    OutlinedButton(
                        onClick = onEndTimeClick,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(String.format("%02d:%02d", endDateTime.hour, endDateTime.minute))
                    }
                }

                if (dateRangeError != null) {
                    Text(
                        text = dateRangeError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DaysOfWeekSection(
    selectedDays: Set<DayOfWeekFilter>,
    onDaysChange: (Set<DayOfWeekFilter>) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Days of Week",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                DayOfWeekFilter.entries.forEach { day ->
                    val isSelected = selectedDays.contains(day)
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            onDaysChange(
                                if (isSelected) {
                                    selectedDays - day
                                } else {
                                    selectedDays + day
                                }
                            )
                        },
                        label = {
                            Text(
                                day.name.lowercase().replaceFirstChar { it.uppercase() }
                                    .take(3)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceTypeSection(
    selectedSourceType: NotificationSourceType?,
    onSourceTypeChange: (NotificationSourceType?) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Source Type",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            NotificationSourceType.entries.forEach { sourceType ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selectedSourceType == sourceType,
                        onClick = {
                            onSourceTypeChange(
                                if (selectedSourceType == sourceType) null else sourceType
                            )
                        }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = sourceType.getDisplayName(),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = sourceType.getDescription(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (selectedSourceType != null) {
                OutlinedButton(
                    onClick = { onSourceTypeChange(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Clear Selection")
                }
            }
        }
    }
}

@Composable
private fun TimePickerDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
    content: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        text = content
    )
}
