# Issues Module

## Table of Contents
1. [Overview](#overview)
2. [Architecture](#architecture)
3. [Triage Workflow](#triage-workflow)
4. [Severity and Impact Matrix](#severity-and-impact-matrix)
5. [Data Layer](#data-layer)
6. [Repository Pattern](#repository-pattern)
7. [ViewModel Layer](#viewmodel-layer)
8. [UI Components](#ui-components)
9. [Issue Queues](#issue-queues)
10. [Issue-to-Task Conversion](#issue-to-task-conversion)
11. [Code Examples](#code-examples)

## Overview

The Issues Module provides comprehensive issue tracking and triage capabilities for bug reports, support requests, and change requests. It implements a structured workflow for issue classification, prioritization, and resolution with offline-first architecture.

### Key Features

- **Issue Submission** - Create bugs, support requests, and change requests via UI or voice
- **Triage Workflow** - Structured process: NEW → TRIAGED → ASSIGNED → IN_PROGRESS → RESOLVED
- **Severity/Impact Matrix** - 16 possible combinations for precise prioritization
- **Queue Management** - Separate queues for BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS
- **Issue-to-Task Conversion** - Convert triaged issues into project tasks
- **Offline Support** - Full functionality without network connection
- **Voice Integration** - Report bugs via voice (e.g., "report bug: button doesn't work")
- **Comment Threading** - Add comments with @mentions
- **Image Attachments** - Upload screenshots with compression

### Issue Status Workflow

```
NEW → TRIAGED → ASSIGNED → IN_PROGRESS → RESOLVED → CLOSED
 ↓       ↓         ↓           ↓            ↓
 └───────┴─────────┴───────────┴────────────┴───► ARCHIVED
```

**Status Definitions:**
- **NEW** - Issue just submitted, awaiting triage
- **TRIAGED** - Severity and impact assigned, ready for assignment
- **ASSIGNED** - Issue assigned to a team member
- **IN_PROGRESS** - Work started on resolution
- **RESOLVED** - Issue fixed (may be converted to task or marked complete)
- **CLOSED** - Issue verified as resolved
- **ARCHIVED** - Issue closed and hidden from active queues

## Architecture

The Issues Module follows the same Clean Architecture pattern as the Projects Module:

```
┌─────────────────────────────────────────┐
│         UI Layer (Presentation)         │
│  • IssuesScreen (Composable)            │
│  • IssueDetailScreen (Composable)       │
│  • TriageScreen (Composable)            │
│  • IssuesViewModel (@HiltViewModel)     │
└─────────────┬───────────────────────────┘
              │
┌─────────────▼───────────────────────────┐
│        Domain Layer (Business)          │
│  • Issue (data class)                   │
│  • IssueStatus (enum)                   │
│  • Severity (enum)                      │
│  • Impact (enum)                        │
│  • IssueQueue (enum)                    │
└─────────────┬───────────────────────────┘
              │
┌─────────────▼───────────────────────────┐
│          Data Layer                     │
│  • IssueRepository (interface)          │
│  • IssueRepositoryImpl                  │
│  • IssueDao (Room DAO)                  │
│  • IssuesApi (Retrofit)                 │
│  • CommentDao (Room DAO)                │
└─────────────────────────────────────────┘
```

## Triage Workflow

### Overview

The triage workflow is the core process for classifying and prioritizing issues:

```
1. NEW Issue Created
   ↓
2. Triage Team Reviews
   ↓
3. Assign Severity (CRITICAL/HIGH/MEDIUM/LOW)
   ↓
4. Assign Impact (CRITICAL/HIGH/MEDIUM/LOW)
   ↓
5. Status → TRIAGED
   ↓
6. Issue Ready for Assignment
```

### Triage Screen

The triage screen displays all NEW issues with tools for quick classification:

```kotlin
@Composable
fun TriageScreen(
    viewModel: IssuesViewModel = hiltViewModel(),
    workspaceId: String
) {
    val newIssues by viewModel.newIssuesUiState.collectAsState()

    LaunchedEffect(workspaceId) {
        viewModel.loadNewIssues(workspaceId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Triage Queue") },
                subtitle = { Text("${(newIssues as? UiState.Success)?.data?.size ?: 0} issues") }
            )
        }
    ) { padding ->
        when (val state = newIssues) {
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    EmptyState(
                        message = "No issues to triage",
                        icon = Icons.Default.CheckCircle
                    )
                } else {
                    TriageList(
                        issues = state.data,
                        onTriageIssue = { issue, severity, impact ->
                            viewModel.triageIssue(issue.id, severity, impact)
                        },
                        modifier = Modifier.padding(padding)
                    )
                }
            }
            // ... handle Loading and Error states
        }
    }
}
```

### Quick Triage Actions

The triage UI provides quick buttons for common severity/impact combinations:

```kotlin
@Composable
fun IssueTriageCard(
    issue: Issue,
    onTriage: (Severity, Impact) -> Unit
) {
    Card {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(issue.title, style = MaterialTheme.typography.titleMedium)
            Text(issue.description ?: "", style = MaterialTheme.typography.bodyMedium)

            Spacer(modifier = Modifier.height(16.dp))

            // Quick triage buttons
            Text("Quick Triage:", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Critical bug
                TriageButton(
                    label = "Critical Bug",
                    severity = Severity.CRITICAL,
                    impact = Impact.CRITICAL,
                    color = Color.Red,
                    onClick = { onTriage(Severity.CRITICAL, Impact.CRITICAL) }
                )

                // Important
                TriageButton(
                    label = "Important",
                    severity = Severity.HIGH,
                    impact = Impact.HIGH,
                    color = Color.Orange,
                    onClick = { onTriage(Severity.HIGH, Impact.HIGH) }
                )

                // Normal
                TriageButton(
                    label = "Normal",
                    severity = Severity.MEDIUM,
                    impact = Impact.MEDIUM,
                    color = Color.Blue,
                    onClick = { onTriage(Severity.MEDIUM, Impact.MEDIUM) }
                )

                // Low priority
                TriageButton(
                    label = "Low",
                    severity = Severity.LOW,
                    impact = Impact.LOW,
                    color = Color.Gray,
                    onClick = { onTriage(Severity.LOW, Impact.LOW) }
                )
            }

            // Or show detailed severity/impact pickers
            Button(onClick = { /* show detailed triage dialog */ }) {
                Text("Detailed Triage")
            }
        }
    }
}
```

## Severity and Impact Matrix

### Severity Levels

**Severity** measures the technical seriousness of the issue:

- **CRITICAL** - System crash, data loss, security vulnerability
- **HIGH** - Major feature broken, significant degradation
- **MEDIUM** - Minor feature broken, workaround available
- **LOW** - Cosmetic issue, minor inconvenience

### Impact Levels

**Impact** measures the business effect on users:

- **CRITICAL** - All users affected, business-critical function
- **HIGH** - Many users affected, important function
- **MEDIUM** - Some users affected, non-critical function
- **LOW** - Few users affected, nice-to-have feature

### Priority Matrix

The combination of severity and impact determines priority:

```
                    IMPACT
                Critical  High    Medium    Low
              ┌─────────┬───────┬─────────┬────────┐
    CRITICAL  │  P1     │  P1   │   P2    │   P2   │
              ├─────────┼───────┼─────────┼────────┤
S   HIGH      │  P1     │  P2   │   P2    │   P3   │
E             ├─────────┼───────┼─────────┼────────┤
V   MEDIUM    │  P2     │  P2   │   P3    │   P3   │
E             ├─────────┼───────┼─────────┼────────┤
R   LOW       │  P2     │  P3   │   P3    │   P4   │
I             └─────────┴───────┴─────────┴────────┘
T
Y

P1: Immediate attention required (within hours)
P2: High priority (within days)
P3: Medium priority (within weeks)
P4: Low priority (backlog)
```

### Implementation

```kotlin
enum class Severity {
    CRITICAL,
    HIGH,
    MEDIUM,
    LOW
}

enum class Impact {
    CRITICAL,
    HIGH,
    MEDIUM,
    LOW
}

data class Issue(
    val id: String,
    val workspaceId: String,
    val title: String,
    val description: String?,
    val status: IssueStatus,
    val severity: Severity,
    val impact: Impact,
    val queue: IssueQueue,
    val assigneeId: String?,
    val reporterId: String,
    val taskId: String?, // If converted to task
    val createdAt: Instant,
    val updatedAt: Instant
) {
    /**
     * Calculate priority based on severity and impact matrix
     */
    fun calculatePriority(): Int {
        return when (severity) {
            Severity.CRITICAL -> when (impact) {
                Impact.CRITICAL, Impact.HIGH -> 1
                Impact.MEDIUM, Impact.LOW -> 2
            }
            Severity.HIGH -> when (impact) {
                Impact.CRITICAL -> 1
                Impact.HIGH, Impact.MEDIUM -> 2
                Impact.LOW -> 3
            }
            Severity.MEDIUM -> when (impact) {
                Impact.CRITICAL, Impact.HIGH -> 2
                Impact.MEDIUM, Impact.LOW -> 3
            }
            Severity.LOW -> when (impact) {
                Impact.CRITICAL -> 2
                Impact.HIGH, Impact.MEDIUM -> 3
                Impact.LOW -> 4
            }
        }
    }
}
```

## Data Layer

### Domain Models

**Issue:**

```kotlin
data class Issue(
    val id: String,
    val workspaceId: String,
    val title: String,
    val description: String?,
    val status: IssueStatus,
    val severity: Severity,
    val impact: Impact,
    val queue: IssueQueue,
    val assigneeId: String?,
    val reporterId: String,
    val taskId: String?,
    val attachments: List<String>, // URLs
    val commentCount: Int,
    val createdAt: Instant,
    val updatedAt: Instant
)
```

**Comment:**

```kotlin
data class Comment(
    val id: String,
    val issueId: String?,
    val projectId: String?,
    val userId: String,
    val content: String,
    val mentions: List<String>, // User IDs mentioned with @
    val createdAt: Instant,
    val updatedAt: Instant
)
```

### Enums

**IssueStatus:**

```kotlin
enum class IssueStatus {
    NEW,
    TRIAGED,
    ASSIGNED,
    IN_PROGRESS,
    RESOLVED,
    CLOSED,
    ARCHIVED
}
```

**IssueQueue:**

```kotlin
enum class IssueQueue {
    BUGS,
    SUPPORT_REQUESTS,
    CHANGE_REQUESTS
}
```

### Database Entities

**IssueEntity:**

```kotlin
@Entity(tableName = "issues")
data class IssueEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "workspace_id") val workspaceId: String,
    val title: String,
    val description: String?,
    val status: String,
    val severity: String,
    val impact: String,
    val queue: String,
    @ColumnInfo(name = "assignee_id") val assigneeId: String?,
    @ColumnInfo(name = "reporter_id") val reporterId: String,
    @ColumnInfo(name = "task_id") val taskId: String?,
    val attachments: String, // JSON array
    @ColumnInfo(name = "comment_count") val commentCount: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long? = null
)
```

**CommentEntity:**

```kotlin
@Entity(tableName = "comments")
data class CommentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "issue_id") val issueId: String?,
    @ColumnInfo(name = "project_id") val projectId: String?,
    @ColumnInfo(name = "user_id") val userId: String,
    val content: String,
    val mentions: String, // JSON array of user IDs
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long
)
```

### DAOs

**IssueDao:**

```kotlin
@Dao
interface IssueDao {
    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId ORDER BY created_at DESC")
    fun getByWorkspace(workspaceId: String): Flow<List<IssueEntity>>

    @Query("SELECT * FROM issues WHERE id = :issueId")
    fun getByIdFlow(issueId: String): Flow<IssueEntity?>

    @Query("SELECT * FROM issues WHERE id = :issueId")
    suspend fun getById(issueId: String): IssueEntity?

    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId AND queue = :queue")
    fun getByQueue(workspaceId: String, queue: String): Flow<List<IssueEntity>>

    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId AND status = :status")
    fun getByStatus(workspaceId: String, status: String): Flow<List<IssueEntity>>

    @Query("SELECT * FROM issues WHERE workspace_id = :workspaceId AND severity = :severity")
    fun getBySeverity(workspaceId: String, severity: String): Flow<List<IssueEntity>>

    @Query("SELECT * FROM issues WHERE assignee_id = :assigneeId")
    fun getByAssignee(assigneeId: String): Flow<List<IssueEntity>>

    @Query("SELECT COUNT(*) FROM issues WHERE workspace_id = :workspaceId AND status = :status")
    suspend fun countByStatus(workspaceId: String, status: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(issue: IssueEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(issues: List<IssueEntity>)

    @Update
    suspend fun update(issue: IssueEntity)

    @Query("DELETE FROM issues WHERE id = :issueId")
    suspend fun deleteById(issueId: String)
}
```

**CommentDao:**

```kotlin
@Dao
interface CommentDao {
    @Query("SELECT * FROM comments WHERE issue_id = :issueId ORDER BY created_at ASC")
    fun getByIssue(issueId: String): Flow<List<CommentEntity>>

    @Query("SELECT * FROM comments WHERE project_id = :projectId ORDER BY created_at ASC")
    fun getByProject(projectId: String): Flow<List<CommentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(comment: CommentEntity)

    @Query("DELETE FROM comments WHERE id = :commentId")
    suspend fun deleteById(commentId: String)
}
```

## Repository Pattern

### IssueRepository Interface

```kotlin
interface IssueRepository {
    // Query operations
    fun getIssuesByWorkspace(workspaceId: String): Flow<List<Issue>>
    fun getIssueById(issueId: String): Flow<Issue?>
    fun getIssuesByQueue(workspaceId: String, queue: String): Flow<List<Issue>>
    fun getIssuesByStatus(workspaceId: String, status: String): Flow<List<Issue>>
    fun getIssuesBySeverity(workspaceId: String, severity: String): Flow<List<Issue>>
    fun getIssuesByAssignee(assigneeId: String): Flow<List<Issue>>
    fun getNewIssues(workspaceId: String): Flow<List<Issue>>
    fun getIssuesSortedBySeverity(workspaceId: String): Flow<List<Issue>>

    // Mutation operations
    suspend fun createIssue(request: CreateIssueRequest): ApiResult<Issue>
    suspend fun updateIssue(issueId: String, request: UpdateIssueRequest): ApiResult<Issue>
    suspend fun updateIssueStatus(issueId: String, request: UpdateIssueStatusRequest): ApiResult<Issue>
    suspend fun triageIssue(issueId: String, severity: String, impact: String): ApiResult<Issue>
    suspend fun assignIssue(issueId: String, request: AssignIssueRequest): ApiResult<Issue>
    suspend fun convertIssueToTask(issueId: String, request: ConvertIssueRequest): ApiResult<Task>
    suspend fun deleteIssue(issueId: String): ApiResult<Unit>

    // Comments
    suspend fun addComment(issueId: String, request: CreateCommentRequest): ApiResult<Unit>
    fun getComments(issueId: String): Flow<List<CommentResponse>>

    // Attachments
    suspend fun uploadAttachment(issueId: String, file: MultipartBody.Part): ApiResult<String>

    // Sync
    suspend fun syncIssues(workspaceId: String): ApiResult<Unit>
    suspend fun countIssuesByStatus(workspaceId: String, status: String): Int
}
```

### Key Repository Methods

**Triage Issue:**

```kotlin
override suspend fun triageIssue(
    issueId: String,
    severity: String,
    impact: String
): ApiResult<Issue> {
    val request = UpdateIssueRequest(
        severity = severity,
        impact = impact,
        status = IssueStatus.TRIAGED.name
    )
    return updateIssue(issueId, request)
}
```

**Assign Issue:**

```kotlin
override suspend fun assignIssue(
    issueId: String,
    request: AssignIssueRequest
): ApiResult<Issue> {
    return if (networkMonitor.isOnline) {
        when (val result = safeApiCall { issuesApi.assignIssue(issueId, request) }) {
            is ApiResult.Success -> {
                issueDao.update(result.data.toEntity())
                ApiResult.Success(result.data.toDomain())
            }
            is ApiResult.Error -> {
                queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                result
            }
            is ApiResult.NetworkError -> {
                queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                ApiResult.NetworkError
            }
        }
    } else {
        queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
        ApiResult.NetworkError
    }
}
```

**Convert Issue to Task:**

```kotlin
override suspend fun convertIssueToTask(
    issueId: String,
    request: ConvertIssueRequest
): ApiResult<Task> {
    return if (networkMonitor.isOnline) {
        when (val result = safeApiCall { issuesApi.convertIssueToTask(issueId, request) }) {
            is ApiResult.Success -> {
                // Task created successfully
                // Update issue with task_id and status=RESOLVED
                val issue = issueDao.getById(issueId)
                if (issue != null) {
                    val updatedIssue = issue.copy(
                        taskId = result.data.id,
                        status = IssueStatus.RESOLVED,
                        updatedAt = System.currentTimeMillis()
                    )
                    issueDao.update(updatedIssue)
                }
                ApiResult.Success(result.data.toDomain())
            }
            is ApiResult.Error -> {
                queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                result
            }
            is ApiResult.NetworkError -> {
                queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
                ApiResult.NetworkError
            }
        }
    } else {
        queueToOutbox(EntityType.ISSUE, Operation.UPDATE, request, issueId)
        ApiResult.NetworkError
    }
}
```

## ViewModel Layer

### IssuesViewModel

```kotlin
@HiltViewModel
class IssuesViewModel @Inject constructor(
    private val issueRepository: IssueRepository
) : ViewModel() {

    private val _issuesUiState = MutableStateFlow<UiState<List<Issue>>>(UiState.Loading)
    val issuesUiState: StateFlow<UiState<List<Issue>>> = _issuesUiState.asStateFlow()

    private val _newIssuesUiState = MutableStateFlow<UiState<List<Issue>>>(UiState.Loading)
    val newIssuesUiState: StateFlow<UiState<List<Issue>>> = _newIssuesUiState.asStateFlow()

    private val _issueDetailUiState = MutableStateFlow<UiState<Issue?>>(UiState.Loading)
    val issueDetailUiState: StateFlow<UiState<Issue?>> = _issueDetailUiState.asStateFlow()

    fun loadIssues(workspaceId: String) {
        viewModelScope.launch {
            issueRepository.getIssuesByWorkspace(workspaceId)
                .catch { e -> _issuesUiState.value = UiState.Error(e.message ?: "Unknown error") }
                .collect { issues -> _issuesUiState.value = UiState.Success(issues) }
        }
    }

    fun loadNewIssues(workspaceId: String) {
        viewModelScope.launch {
            issueRepository.getNewIssues(workspaceId)
                .catch { e -> _newIssuesUiState.value = UiState.Error(e.message ?: "Unknown error") }
                .collect { issues -> _newIssuesUiState.value = UiState.Success(issues) }
        }
    }

    fun loadIssuesByQueue(workspaceId: String, queue: IssueQueue) {
        viewModelScope.launch {
            issueRepository.getIssuesByQueue(workspaceId, queue.name)
                .collect { issues -> _issuesUiState.value = UiState.Success(issues) }
        }
    }

    fun triageIssue(issueId: String, severity: Severity, impact: Impact) {
        viewModelScope.launch {
            issueRepository.triageIssue(issueId, severity.name, impact.name)
        }
    }

    fun assignIssue(issueId: String, assigneeId: String) {
        viewModelScope.launch {
            issueRepository.assignIssue(
                issueId = issueId,
                request = AssignIssueRequest(assigneeId = assigneeId)
            )
        }
    }

    fun convertToTask(issueId: String, projectId: String) {
        viewModelScope.launch {
            issueRepository.convertIssueToTask(
                issueId = issueId,
                request = ConvertIssueRequest(projectId = projectId)
            )
        }
    }
}
```

## UI Components

### IssueCard

```kotlin
@Composable
fun IssueCard(
    issue: Issue,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Title and status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = issue.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IssueStatusBadge(status = issue.status)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Severity and Impact badges
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SeverityBadge(severity = issue.severity)
                ImpactBadge(impact = issue.impact)
                QueueBadge(queue = issue.queue)
            }

            // Description
            if (issue.description != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = issue.description,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Metadata
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Reported ${formatRelativeTime(issue.createdAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (issue.commentCount > 0) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Comment,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${issue.commentCount}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
```

### IssuesScreen with Queue Tabs

```kotlin
@Composable
fun IssuesScreen(
    viewModel: IssuesViewModel = hiltViewModel(),
    workspaceId: String,
    onIssueClick: (String) -> Unit,
    onAddIssue: () -> Unit
) {
    var selectedQueue by remember { mutableStateOf<IssueQueue?>(null) }
    val issuesUiState by viewModel.issuesUiState.collectAsState()

    LaunchedEffect(workspaceId, selectedQueue) {
        if (selectedQueue == null) {
            viewModel.loadIssues(workspaceId)
        } else {
            viewModel.loadIssuesByQueue(workspaceId, selectedQueue!!)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Issues") },
                actions = {
                    IconButton(onClick = { /* navigate to triage screen */ }) {
                        Badge(badgeContent = { Text("${getNewIssueCount()}") }) {
                            Icon(Icons.Default.FilterAlt, contentDescription = "Triage")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddIssue) {
                Icon(Icons.Default.Add, contentDescription = "Report Issue")
            }
        }
    ) { padding ->
        Column {
            // Queue tabs
            TabRow(selectedTabIndex = selectedQueue?.ordinal ?: -1) {
                Tab(
                    selected = selectedQueue == null,
                    onClick = { selectedQueue = null },
                    text = { Text("All") }
                )
                IssueQueue.values().forEach { queue ->
                    Tab(
                        selected = selectedQueue == queue,
                        onClick = { selectedQueue = queue },
                        text = { Text(queue.name.replace('_', ' ')) }
                    )
                }
            }

            // Issues list
            when (val state = issuesUiState) {
                is UiState.Success -> {
                    LazyColumn(
                        modifier = Modifier.padding(padding),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(state.data, key = { it.id }) { issue ->
                            IssueCard(
                                issue = issue,
                                onClick = { onIssueClick(issue.id) }
                            )
                        }
                    }
                }
                is UiState.Loading -> LoadingIndicator()
                is UiState.Error -> ErrorMessage(state.message)
            }
        }
    }
}
```

## Issue Queues

### Queue Types

Issues are organized into three queues:

1. **BUGS** - Software defects and errors
2. **SUPPORT_REQUESTS** - User help requests and questions
3. **CHANGE_REQUESTS** - Feature requests and enhancements

### Queue Filtering

```kotlin
fun filterByQueue(queue: IssueQueue) {
    viewModelScope.launch {
        issueRepository.getIssuesByQueue(workspaceId, queue.name)
            .collect { issues -> _issuesUiState.value = UiState.Success(issues) }
    }
}
```

### Queue Statistics

```kotlin
suspend fun getQueueStats(workspaceId: String): Map<IssueQueue, Int> {
    return IssueQueue.values().associate { queue ->
        val count = issueRepository.countIssuesByStatus(workspaceId, queue.name)
        queue to count
    }
}
```

## Issue-to-Task Conversion

### Workflow

```
Issue (TRIAGED) → Convert to Task → Task Created → Issue (RESOLVED)
```

### Implementation

**UI Dialog:**

```kotlin
@Composable
fun ConvertIssueDialog(
    issue: Issue,
    projects: List<Project>,
    onConvert: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedProjectId by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Convert Issue to Task") },
        text = {
            Column {
                Text("Issue: ${issue.title}")
                Spacer(modifier = Modifier.height(16.dp))

                Text("Select Project:")
                ProjectDropdown(
                    projects = projects,
                    selectedId = selectedProjectId,
                    onSelect = { selectedProjectId = it }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    selectedProjectId?.let { onConvert(it) }
                    onDismiss()
                },
                enabled = selectedProjectId != null
            ) {
                Text("Convert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
```

**ViewModel:**

```kotlin
fun convertIssueToTask(issueId: String, projectId: String) {
    viewModelScope.launch {
        val request = ConvertIssueRequest(projectId = projectId)

        when (val result = issueRepository.convertIssueToTask(issueId, request)) {
            is ApiResult.Success -> {
                showMessage("Issue converted to task successfully")
                // Navigate to task detail
                navigateToTask(result.data.id)
            }
            is ApiResult.Error -> {
                showMessage("Failed to convert: ${result.message}")
            }
            is ApiResult.NetworkError -> {
                showMessage("Queued for conversion when online")
            }
        }
    }
}
```

## Code Examples

### Report Bug via Voice

```kotlin
// In VoiceCommandRouter.kt
suspend fun handleReportBugCommand(
    command: String,
    workspaceId: String,
    userId: String
): VoiceResponse {
    // Extract description after "report bug:" or "report bug"
    val description = command
        .removePrefix("report bug:")
        .removePrefix("report bug")
        .trim()

    if (description.isBlank()) {
        return VoiceResponse.Error("Please provide a bug description")
    }

    val request = CreateIssueRequest(
        workspaceId = workspaceId,
        title = description.take(100), // First 100 chars as title
        description = description,
        severity = Severity.MEDIUM.name,
        impact = Impact.MEDIUM.name,
        queue = IssueQueue.BUGS.name
    )

    return when (val result = issueRepository.createIssue(request)) {
        is ApiResult.Success -> {
            VoiceResponse.Success("Bug report submitted successfully. Issue ID: ${result.data.id}")
        }
        is ApiResult.NetworkError -> {
            VoiceResponse.Success("Bug report queued for submission when online")
        }
        is ApiResult.Error -> {
            VoiceResponse.Error("Failed to submit bug report: ${result.message}")
        }
    }
}
```

### Add Comment with @Mentions

```kotlin
@Composable
fun CommentInput(
    issueId: String,
    workspaceMembers: List<User>,
    onSubmit: (String, List<String>) -> Unit
) {
    var commentText by remember { mutableStateOf("") }
    var showMentionSuggestions by remember { mutableStateOf(false) }
    var mentionedUsers by remember { mutableStateOf<List<String>>(emptyList()) }

    Column {
        // Text input
        OutlinedTextField(
            value = commentText,
            onValueChange = { newText ->
                commentText = newText

                // Detect @ symbol for mentions
                if (newText.endsWith("@")) {
                    showMentionSuggestions = true
                }

                // Parse @mentions
                mentionedUsers = parseMentions(newText, workspaceMembers)
            },
            label = { Text("Add comment") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 5
        )

        // Mention suggestions
        if (showMentionSuggestions) {
            MentionSuggestions(
                users = workspaceMembers,
                onUserSelected = { user ->
                    commentText += user.name
                    showMentionSuggestions = false
                }
            )
        }

        // Submit button
        Button(
            onClick = {
                onSubmit(commentText, mentionedUsers)
                commentText = ""
                mentionedUsers = emptyList()
            },
            enabled = commentText.isNotBlank()
        ) {
            Text("Post Comment")
        }
    }
}

fun parseMentions(text: String, users: List<User>): List<String> {
    val mentionPattern = Regex("@(\\w+)")
    return mentionPattern.findAll(text)
        .mapNotNull { match ->
            val username = match.groupValues[1]
            users.find { it.name.equals(username, ignoreCase = true) }?.id
        }
        .toList()
}
```

### Upload Image Attachment

```kotlin
fun uploadAttachment(issueId: String, imageUri: Uri) {
    viewModelScope.launch {
        try {
            // Compress image
            val compressedFile = compressImage(imageUri)

            // Create multipart request
            val requestFile = compressedFile.asRequestBody("image/jpeg".toMediaType())
            val multipartBody = MultipartBody.Part.createFormData(
                "file",
                compressedFile.name,
                requestFile
            )

            // Upload
            when (val result = issueRepository.uploadAttachment(issueId, multipartBody)) {
                is ApiResult.Success -> {
                    showMessage("Image uploaded successfully")
                    // Add URL to issue attachments
                    updateIssueAttachments(issueId, result.data)
                }
                is ApiResult.Error -> {
                    showMessage("Upload failed: ${result.message}")
                }
                is ApiResult.NetworkError -> {
                    showMessage("Cannot upload while offline")
                }
            }
        } catch (e: Exception) {
            showMessage("Error: ${e.message}")
        }
    }
}

private fun compressImage(uri: Uri): File {
    // Compress to max 1MB with 80% quality
    val bitmap = BitmapFactory.decodeStream(context.contentResolver.openInputStream(uri))
    val outputFile = File(context.cacheDir, "compressed_${System.currentTimeMillis()}.jpg")

    FileOutputStream(outputFile).use { out ->
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
    }

    return outputFile
}
```

## Summary

The Issues Module provides comprehensive issue tracking with:

- **Structured Triage** - NEW → TRIAGED → ASSIGNED → RESOLVED workflow
- **Severity/Impact Matrix** - 16 combinations for precise prioritization
- **Queue Management** - Separate BUGS, SUPPORT_REQUESTS, CHANGE_REQUESTS
- **Task Conversion** - Transform triaged issues into actionable tasks
- **Voice Integration** - Report bugs via voice commands
- **Comment Threading** - Add comments with @mentions and notifications
- **Image Attachments** - Upload screenshots with compression
- **Offline Support** - Full functionality without network connection

This module demonstrates advanced Android development with Room database queries, Retrofit API integration, and reactive Kotlin Flow for real-time UI updates.
