# FilterCreateScreen UI Documentation

## Overview
This document provides detailed documentation of the Android FilterCreateScreen UI design, functionality, and data flow. This serves as a reference for replicating the exact same UI in React/Next.js.

**File Locations:**
- Screen: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/ui/screens/notifications/FilterCreateScreen.kt`
- ViewModel: `/home/anakin/programming/WORK/daylink/daylink/apps/android/app/src/main/java/com/daylink/app/ui/viewmodels/FilterCreateViewModel.kt`

---

## 1. Screen Layout Structure

### Top Level
```
Scaffold
├── TopAppBar
│   ├── Title: "Create Filter" or "Edit Filter"
│   ├── NavigationIcon: Close button (X icon)
│   └── Actions: "Save" TextButton
└── Content: Scrollable Column with 16dp padding
    ├── Filter Name (TextField) *
    ├── Description (TextField)
    ├── Action Selector (Card)
    ├── Priority Slider (Card)
    ├── Text Pattern Section (Card)
    ├── Source App Section (Card)
    ├── Date Range Section (Card)
    ├── Days of Week Section (Card)
    ├── Source Type Section (Card)
    └── Error Messages (Card)
```

---

## 2. Form Fields

### 2.1 Filter Name (Required)
- **Type**: `OutlinedTextField`
- **Label**: "Filter Name *"
- **Placeholder**: "e.g., Block work messages after hours"
- **Validation**:
  - Required (cannot be blank)
  - Max length: 100 characters
- **Error Message**: Shows below field in red
- **Default Value**: Empty string (or pre-populated from `filterData?.name`)

### 2.2 Description (Optional)
- **Type**: `OutlinedTextField`
- **Label**: "Description (optional)"
- **Placeholder**: "Add notes about this filter"
- **Multiline**: 2-4 lines
- **Validation**: None
- **Default Value**: Empty string (or pre-populated from `filterData?.description`)

---

## 3. Action Selector (Card Section)

### Component Type
**Material Design Card** with `surfaceVariant` background color

### UI Structure
```
Card
├── Title: "Action"
├── Two FilterChips in a Row:
│   ├── "Accept" chip
│   └── "Deny" chip
└── Help Text: Explains what the action does
```

### Behavior
- **Selection Type**: Single-selection (radio button behavior)
- **Visual State**: Selected chip has filled appearance
- **Help Text (dynamic)**:
  - Accept selected: "Notifications matching this filter will be delivered"
  - Deny selected: "Notifications matching this filter will be blocked"

### Default Value
- **Create Mode**: `FilterAction.ACCEPT`
- **Edit Mode**: Pre-populated from `filterData?.action`
- **Quick Filter Mode** (from notification): `FilterAction.DENY`

### Data Model
```kotlin
enum class FilterAction {
    ACCEPT,
    DENY
}
```

---

## 4. Priority Slider (Card Section)

### Component Type
**Material Design Card** with `surfaceVariant` background color

### UI Structure
```
Card
├── Title Row:
│   ├── "Priority" (left)
│   └── Current value as number (right, primary color)
├── Slider:
│   ├── Range: 1-10
│   ├── Steps: 8 (9 discrete values)
│   └── Current value indicator
└── Help Text: "Higher priority filters take precedence when multiple filters match"
```

### Behavior
- **Range**: 1 (lowest) to 10 (highest)
- **Discrete Steps**: User can only select integers 1-10
- **Display**: Shows current value in real-time as user drags

### Default Value
- **Create Mode**: 5
- **Edit Mode**: Pre-populated from `filterData?.priority`

---

## 5. Text Pattern Section (Card Section)

### Component Type
**Material Design Card** with `surfaceVariant` background color

### UI Structure
```
Card
├── Title Row:
│   ├── "Text Pattern" (left)
│   └── "Apply" button (right, only shown if pattern is valid)
├── Pattern TextField:
│   ├── Label: "Pattern"
│   ├── Placeholder: "e.g., urgent, meeting"
│   └── Single line
├── Pattern Type Selector (FilterChips):
│   ├── "Contains" chip
│   └── "Regex" chip
└── Help Text (shown when Regex selected):
    "Examples: ^urgent.* (starts with urgent), .*meeting.* (contains meeting)"
```

### Behavior
- **Pattern Types**: `CONTAINS` or `REGEX`
- **Validation**:
  - If `REGEX` type selected, validates regex pattern
  - Shows error message below field if invalid regex
- **Quick Apply Button**:
  - Appears when pattern is non-empty and valid
  - Creates filter with ONLY this criterion (ignores other fields)
  - Auto-generates filter name if empty: "Quick Filter: Text Pattern"

### Default Value
- **Pattern**: Empty string (or pre-populated from `filterData?.criteria?.textPattern?.pattern`)
- **Pattern Type**: `TextPatternType.CONTAINS` (or pre-populated from `filterData?.criteria?.textPattern?.type`)
- **Quick Filter Mode**: Pre-populated with first 100 chars of notification message

### Data Model
```kotlin
enum class TextPatternType {
    CONTAINS,
    REGEX,
    EXACT,
    STARTS_WITH,
    ENDS_WITH
}

data class TextPatternCriteria(
    val pattern: String,
    val type: TextPatternType
)
```

**Note**: UI only shows `CONTAINS` and `REGEX` options, but backend supports all 5 types.

---

## 6. Source App Section (Card Section)

### Component Type
**Material Design Card** with `surfaceVariant` background color

### UI Structure
```
Card
├── Title Row:
│   ├── "Source App" (left)
│   └── "Apply" button (right, only shown if package name is non-empty)
└── Two Input Modes:
    ├── Dropdown Mode (default, if apps available):
    │   ├── ExposedDropdownMenuBox
    │   ├── Shows friendly name or "Select an app"
    │   ├── Dropdown list shows:
    │   │   ├── App items: Friendly name + package name
    │   │   └── "Custom input..." option
    └── Custom Input Mode:
        ├── Package Name TextField
        ├── Friendly Name TextField (optional)
        └── "Select from list" button (if apps available)
```

### Dropdown Data Source

**ViewModel Method**:
```kotlin
fun loadAvailableSourceApps(workspaceId: String)
```

**How it works**:
1. Called on screen initialization: `LaunchedEffect(workspaceId) { viewModel.loadAvailableSourceApps(workspaceId) }`
2. Queries `NotificationRepository.getAvailableSourceApps(workspaceId)`
3. Returns `List<Pair<String, String>>` where:
   - `first` = friendly name (e.g., "WhatsApp")
   - `second` = package name (e.g., "com.whatsapp")
4. Data comes from distinct notifications in the workspace (real apps that have sent notifications)

**StateFlow**:
```kotlin
val availableSourceApps: StateFlow<List<Pair<String, String>>>
```

### Dropdown Menu Items
Each item displays:
- **Primary Text**: Friendly app name (e.g., "WhatsApp")
- **Secondary Text**: Package name in smaller font (e.g., "com.whatsapp")

Bottom option:
- **Divider** (HorizontalDivider)
- **"Custom input..."** - switches to manual input mode

### Behavior
- **Default Mode**: Dropdown (if apps available), otherwise custom input
- **Mode Switching**: User can toggle between dropdown and custom input
- **Quick Apply Button**:
  - Appears when package name is non-empty
  - Creates filter with ONLY this criterion
  - Auto-generates filter name if empty: "Quick Filter: Source App"

### Default Value
- **Package Name**: Empty string (or pre-populated from `filterData?.criteria?.sourceApp?.packageName`)
- **Friendly Name**: Empty string (or pre-populated from `filterData?.criteria?.sourceApp?.friendlyName`)
- **Quick Filter Mode**: Pre-populated from notification's `packageName` and `friendlySourceApp`

### Data Model
```kotlin
data class SourceAppCriteria(
    val packageName: String,
    val friendlyName: String?
)
```

---

## 7. Date Range Section (Card Section)

### Component Type
**Material Design Card** with `surfaceVariant` background color

### UI Structure
```
Card
├── Title Row:
│   ├── "Date Range" + Switch (left)
│   └── "Apply" button (right, only shown if enabled and valid)
└── Content (shown when enabled):
    ├── "Start" label
    ├── Start Date/Time Row:
    │   ├── Date button (shows date, weight=1)
    │   └── Time button (shows HH:MM, weight=1)
    ├── "End" label
    ├── End Date/Time Row:
    │   ├── Date button (shows date, weight=1)
    │   └── Time button (shows HH:MM, weight=1)
    └── Error message (if validation fails)
```

### Behavior
- **Enable/Disable**: Switch controls whether date range is active
- **Date Pickers**: Material Design `DatePickerDialog` with calendar UI
- **Time Pickers**: Material Design `TimePickerDialog` with clock UI
- **Validation**: End date/time must be after start date/time
- **Format**:
  - Date: ISO format (e.g., "2024-01-15")
  - Time: HH:MM format (e.g., "09:30")
- **Quick Apply Button**:
  - Appears when enabled and no validation errors
  - Creates filter with ONLY this criterion
  - Auto-generates filter name if empty: "Quick Filter: Date Range"

### Default Value
- **Enabled**: `false` (or `true` if `filterData?.criteria?.dateRange != null`)
- **Start Date/Time**: Current system date/time (or pre-populated from `filterData?.criteria?.dateRange?.start`)
- **End Date/Time**: Current system date/time (or pre-populated from `filterData?.criteria?.dateRange?.end`)

### Data Model
```kotlin
data class DateRangeCriteria(
    val start: Long,  // epoch milliseconds
    val end: Long     // epoch milliseconds
)
```

---

## 8. Days of Week Section (Card Section)

### Component Type
**Material Design Card** with `surfaceVariant` background color

### UI Structure
```
Card
├── Title Row:
│   ├── "Days of Week" (left)
│   └── "Apply" button (right, only shown if at least one day selected)
└── FlowRow of FilterChips:
    ├── Mon
    ├── Tue
    ├── Wed
    ├── Thu
    ├── Fri
    ├── Sat
    └── Sun
```

### Behavior
- **Selection Type**: Multi-selection (checkbox behavior)
- **Visual State**: Selected chips have filled appearance
- **Chip Labels**: 3-letter abbreviations (Mon, Tue, Wed, etc.)
- **Quick Apply Button**:
  - Appears when at least one day is selected
  - Creates filter with ONLY this criterion
  - Auto-generates filter name if empty: "Quick Filter: Days of Week"

### Default Value
- **Selected Days**: Empty set (or pre-populated from `filterData?.criteria?.daysOfWeek?.days`)

### Data Model
```kotlin
enum class DayOfWeekFilter {
    MONDAY,
    TUESDAY,
    WEDNESDAY,
    THURSDAY,
    FRIDAY,
    SATURDAY,
    SUNDAY
}

data class DaysOfWeekCriteria(
    val days: Set<DayOfWeekFilter>
)
```

---

## 9. Source Type Section (Card Section)

### Component Type
**Material Design Card** with `surfaceVariant` background color

### UI Structure
```
Card
├── Title Row:
│   ├── "Source Type" (left)
│   └── "Apply" button (right, only shown if type selected)
├── Radio Button List:
│   ├── Android System
│   │   ├── RadioButton
│   │   ├── Display Name: "Android System"
│   │   └── Description: "Notifications from apps like WhatsApp, Instagram"
│   ├── API / CLI
│   │   ├── RadioButton
│   │   ├── Display Name: "API / CLI"
│   │   └── Description: "Notifications from CLI commands or API calls"
│   └── Daylink Internal
│       ├── RadioButton
│       ├── Display Name: "Daylink Internal"
│       └── Description: "Notifications from Daylink app itself"
└── "Clear Selection" button (shown if type selected)
```

### Behavior
- **Selection Type**: Single-selection (radio button behavior)
- **Deselection**: Clicking selected option deselects it (toggles)
- **Clear Button**: Explicitly deselects the option
- **Quick Apply Button**:
  - Appears when a type is selected
  - Creates filter with ONLY this criterion
  - Auto-generates filter name if empty: "Quick Filter: Source Type"

### Default Value
- **Selected Type**: `null` (or pre-populated from `filterData?.criteria?.sourceType?.type`)

### Data Model
```kotlin
enum class NotificationSourceType {
    ANDROID_SYSTEM,    // sourceChannel = MOBILE_NOTIFICATION, MOBILE_VOICE, BROWSER
    CLI_API,           // sourceChannel = API
    DAYLINK_INTERNAL   // sourceChannel = INTERNAL
}

data class SourceTypeCriteria(
    val type: NotificationSourceType
)
```

---

## 10. Quick Apply Feature

### Purpose
Allow users to quickly create a filter with a single criterion without filling out other fields.

### How it Works
Each criterion section has an "Apply" button that:
1. Validates the specific criterion
2. Auto-generates filter name if empty (format: "Quick Filter: {Criterion Name}")
3. Creates filter with:
   - User-entered name and description
   - Selected action and priority
   - **ONLY the specific criterion** (ignores all other fields)
4. Calls `onSave(filter)` callback

### Implementation
```kotlin
fun quickApply(criteriaName: String, buildCriteria: () -> FilterCriteria) {
    if (filterName.isBlank()) {
        filterName = "Quick Filter: $criteriaName"
    }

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
```

---

## 11. Form Validation

### Validation Rules

#### Filter Name
- **Required**: Cannot be blank
- **Max Length**: 100 characters
- **Error Message**: "Filter name is required" or "Filter name must be 100 characters or less"

#### Criteria
- **Required**: At least one criterion must be set (non-null and non-empty)
- **Check**: `hasTextPattern || hasSourceApp || hasDateRange || hasDaysOfWeek || hasSourceType`
- **Error Message**: "At least one criterion is required"

#### Date Range
- **Rule**: End date/time must be after start date/time
- **Error Message**: "End date/time must be after start date/time"

#### Regex Pattern
- **Rule**: Must be valid regex if `TextPatternType.REGEX` selected
- **Validation**: Uses Kotlin `Regex(pattern)` constructor
- **Error Message**: "Invalid regex pattern: {exception message}"

### Validation Trigger
- **On Change**: Clears specific field errors
- **On Save**: Validates entire form before submission

### Error Display
- **Field Errors**: Shown below the specific field (red text)
- **Global Errors**: Shown in red Card at bottom of form

---

## 12. Mode-Specific Behavior

### Create Mode
- **Title**: "Create Filter"
- **Filter ID**: Generate new UUID
- **Created At**: Set to current timestamp
- **Is Enabled**: Default to `true`

### Edit Mode (filterId provided)
- **Title**: "Edit Filter"
- **Loading**: Shows `CircularProgressIndicator` while loading filter
- **Pre-population**: All fields populated from loaded filter
- **Filter ID**: Preserve existing ID
- **Created At**: Preserve existing timestamp
- **Is Enabled**: Preserve existing state

### Quick Filter Mode (notificationId provided)
- **Title**: "Create Filter"
- **Loading**: Loads notification data first
- **Pre-population**:
  - Source App: From notification's `packageName` and `friendlySourceApp`
  - Text Pattern: First 100 chars of notification's `message`
  - Action: Default to `DENY` (block similar notifications)
- **Condition**: Only pre-populates if `filterData == null` (not editing)

---

## 13. ViewModel State Management

### StateFlows

```kotlin
val isSaving: StateFlow<Boolean>
// Indicates saving/loading in progress

val existingFilter: StateFlow<AdvancedNotificationFilter?>
// Filter being edited (null for create mode)

val notificationData: StateFlow<Notification?>
// Notification data for quick filter creation

val availableSourceApps: StateFlow<List<Pair<String, String>>>
// Available source apps for dropdown
```

### SharedFlow

```kotlin
val saveResult: SharedFlow<Result<String>>
// One-time events for save success/failure
// Success: Returns filter ID
// Failure: Returns exception
```

### Key Methods

#### loadFilter(filterId: String)
- Loads existing filter for edit mode
- Updates `existingFilter` state
- Emits failure if filter not found

#### loadNotification(notificationId: String, workspaceId: String)
- Loads notification for pre-population
- Updates `notificationData` state
- Used for quick filter creation from notification detail

#### loadAvailableSourceApps(workspaceId: String)
- Queries distinct source apps from notifications
- Returns `List<Pair<friendlyName, packageName>>`
- Called on screen initialization

#### saveFilter(filter: AdvancedNotificationFilter)
- Determines create vs update based on `existingFilter` state
- Validates input before saving
- Emits result to `saveResult` SharedFlow

#### createFilter(...)
- Creates new filter with individual parameters
- Validates input
- Emits result to `saveResult` SharedFlow

#### updateFilter(filter: AdvancedNotificationFilter)
- Updates existing filter
- Validates input
- Emits result to `saveResult` SharedFlow

---

## 14. Data Models Summary

### AdvancedNotificationFilter
```kotlin
data class AdvancedNotificationFilter(
    val id: String,
    val workspaceId: String,
    val userId: String,
    val name: String,
    val description: String?,
    val action: FilterAction,
    val priority: Int,
    val isEnabled: Boolean,
    val criteria: FilterCriteria,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?
)
```

### FilterCriteria (AND logic)
```kotlin
data class FilterCriteria(
    val textPattern: TextPatternCriteria?,
    val sourceApp: SourceAppCriteria?,
    val dateRange: DateRangeCriteria?,
    val daysOfWeek: DaysOfWeekCriteria?,
    val sourceType: SourceTypeCriteria?
)
```

### Individual Criteria Types
```kotlin
data class TextPatternCriteria(
    val pattern: String,
    val type: TextPatternType
)

data class SourceAppCriteria(
    val packageName: String,
    val friendlyName: String?
)

data class DateRangeCriteria(
    val start: Long,  // epoch milliseconds
    val end: Long     // epoch milliseconds
)

data class DaysOfWeekCriteria(
    val days: Set<DayOfWeekFilter>
)

data class SourceTypeCriteria(
    val type: NotificationSourceType
)
```

### Enums
```kotlin
enum class FilterAction { ACCEPT, DENY }

enum class TextPatternType { CONTAINS, REGEX, EXACT, STARTS_WITH, ENDS_WITH }

enum class NotificationSourceType { ANDROID_SYSTEM, CLI_API, DAYLINK_INTERNAL }

enum class DayOfWeekFilter { MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY }
```

---

## 15. Styling and Theme

### Colors
- **Card Background**: `MaterialTheme.colorScheme.surfaceVariant`
- **Text Color**: `MaterialTheme.colorScheme.onSurfaceVariant`
- **Primary Color**: `MaterialTheme.colorScheme.primary`
- **Error Color**: `MaterialTheme.colorScheme.error`
- **Error Container**: `MaterialTheme.colorScheme.errorContainer`

### Typography
- **Title**: `MaterialTheme.typography.titleSmall`
- **Body**: `MaterialTheme.typography.bodyMedium`
- **Caption**: `MaterialTheme.typography.bodySmall`
- **Label**: `MaterialTheme.typography.labelMedium`

### Spacing
- **Outer Padding**: 16dp
- **Card Spacing**: 16dp vertical gap
- **Inner Card Padding**: 16dp
- **Chip Spacing**: 8dp
- **Component Spacing**: 12dp (within cards)

### Card Design
All criterion sections use consistent Card design:
- Background: `surfaceVariant`
- Corner radius: Material default (12dp)
- No elevation/shadow
- Padding: 16dp
- Spacing: 12dp between elements

---

## 16. Accessibility

### Semantics
- **Headings**: Top bar title marked with `heading()` modifier
- **Content Descriptions**: All interactive elements have descriptions
- **Form Fields**: Labels and error messages properly associated
- **State Announcements**: Selected/deselected states announced

### Examples
```kotlin
// Text button
modifier = Modifier.semantics {
    contentDescription = "Save filter"
}

// Filter chip
modifier = Modifier.semantics {
    contentDescription = if (selected) {
        "Accept action selected"
    } else {
        "Accept action"
    }
}
```

---

## 17. React/Next.js Implementation Notes

### Component Equivalents

| Android (Jetpack Compose) | React/Next.js (shadcn/ui) |
|---------------------------|---------------------------|
| `OutlinedTextField` | `<Input>` or `<Textarea>` |
| `FilterChip` | Custom button/badge component |
| `Slider` | `<Slider>` from shadcn/ui |
| `Switch` | `<Switch>` from shadcn/ui |
| `RadioButton` | `<RadioGroup>` from shadcn/ui |
| `DatePickerDialog` | `<Popover>` + `<Calendar>` from shadcn/ui |
| `ExposedDropdownMenuBox` | `<Select>` from shadcn/ui |
| `Card` | `<Card>` from shadcn/ui |

### State Management
- Use React hooks (`useState`, `useEffect`)
- Consider React Hook Form for form validation
- Use custom hook for ViewModel logic

### API Integration
- Replace ViewModel methods with API calls to backend
- Use React Query or SWR for data fetching
- Map Kotlin data models to TypeScript interfaces

### Validation
- Implement same validation rules
- Use Zod or Yup for schema validation
- Display errors in same locations as Android UI

### Quick Apply Feature
- Implement same logic for quick filter creation
- Show Apply button only when criterion is valid
- Auto-generate filter name with same format

---

## 18. Key Takeaways for React Implementation

1. **Exact Layout**: Replicate card-based layout with same sections
2. **Action Selector**: Use two-chip selector (not dropdown/radio)
3. **Source App Dropdown**: Load from backend API, show friendly name + package name
4. **Date Range**: Use switch to enable/disable, show date and time separately
5. **Days of Week**: Use multi-select chip grid (FlowRow equivalent)
6. **Source Type**: Use radio buttons with descriptions (not dropdown)
7. **Quick Apply**: Implement quick-action buttons next to each criterion
8. **Validation**: Show errors inline below fields + global error at bottom
9. **Mode Detection**: Support create/edit/quick filter modes based on props
10. **Material Design**: Match color scheme, typography, and spacing

---

## Example Screenshots (Conceptual)

### Action Selector
```
┌─────────────────────────────────────┐
│ Action                              │
│                                     │
│ [Accept] [Deny]                     │
│                                     │
│ Notifications matching this filter  │
│ will be delivered                   │
└─────────────────────────────────────┘
```

### Source App Dropdown
```
┌─────────────────────────────────────┐
│ Source App              [Apply]     │
│                                     │
│ ┌─────────────────────────────────┐ │
│ │ WhatsApp              ▼         │ │
│ └─────────────────────────────────┘ │
│                                     │
│ Dropdown shows:                     │
│ • WhatsApp                          │
│   com.whatsapp                      │
│ • Instagram                         │
│   com.instagram.android             │
│ ────────────────────────────────    │
│ • Custom input...                   │
└─────────────────────────────────────┘
```

### Days of Week
```
┌─────────────────────────────────────┐
│ Days of Week            [Apply]     │
│                                     │
│ [Mon] [Tue] [Wed] [Thu] [Fri]       │
│ [Sat] [Sun]                         │
└─────────────────────────────────────┘
```

---

## Conclusion

This documentation captures the complete UI design and functionality of the Android FilterCreateScreen. Use it as a reference to build an identical experience in React/Next.js with shadcn/ui components.

**Key Implementation Priority:**
1. Basic form layout with all fields
2. Action selector and priority slider
3. Text pattern and source app sections
4. Date range and days of week sections
5. Source type section
6. Validation logic
7. Quick apply feature
8. Create/edit/quick filter modes
9. Error handling and display
10. Polish: styling, spacing, accessibility
