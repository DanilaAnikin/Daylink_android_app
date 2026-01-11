# Projects Module

## Table of Contents
1. [Overview](#overview)
2. [Architecture](#architecture)
3. [Data Layer](#data-layer)
4. [Repository Pattern](#repository-pattern)
5. [ViewModel Layer](#viewmodel-layer)
6. [UI Components](#ui-components)
7. [Workflows](#workflows)
8. [Task Hierarchy](#task-hierarchy)
9. [Progress Calculation](#progress-calculation)
10. [Code Examples](#code-examples)

## Overview

The Projects Module provides comprehensive project and task management capabilities with an offline-first architecture. Users can create, update, and archive projects with hierarchical task tracking, all while working seamlessly offline with automatic background synchronization.

### Key Features

- **Project Management** - Create, update, archive, and delete projects
- **Task Hierarchy** - Support for subtasks and task dependencies
- **Offline-First** - Full functionality without network connection
- **Background Sync** - Automatic synchronization every 15 minutes
- **Progress Tracking** - Real-time progress calculation based on task completion
- **Status Workflow** - Project lifecycle management (PLANNING → ACTIVE → COMPLETED → ARCHIVED)
- **Priority Levels** - Task prioritization (LOW, MEDIUM, HIGH, CRITICAL)
- **Voice Commands** - Create projects and tasks via voice (e.g., "create project Q4 Launch")

### Project Status Lifecycle

```
PLANNING → ACTIVE → ON_HOLD → COMPLETED → ARCHIVED
   ↓         ↓          ↓           ↓
   └─────────┴──────────┴───────────┴─────► ARCHIVED
```

**Status Definitions:**
- **PLANNING** - Project is being planned, not yet started
- **ACTIVE** - Project is currently in progress
- **ON_HOLD** - Project is temporarily paused
- **COMPLETED** - All tasks finished, project successfully completed
- **ARCHIVED** - Project closed and hidden from active views

## Architecture

The Projects Module follows Clean Architecture principles with three distinct layers:

```
┌─────────────────────────────────────────┐
│         UI Layer (Presentation)         │
│  • ProjectsScreen (Composable)          │
│  • ProjectDetailScreen (Composable)     │
│  • ProjectsViewModel (@HiltViewModel)   │
│  • TasksViewModel (@HiltViewModel)      │
└─────────────┬───────────────────────────┘
              │
┌─────────────▼───────────────────────────┐
│        Domain Layer (Business)          │
│  • Project (data class)                 │
│  • Task (data class)                    │
│  • ProjectStatus (enum)                 │
│  • TaskStatus (enum)                    │
│  • Priority (enum)                      │
└─────────────┬───────────────────────────┘
              │
┌─────────────▼───────────────────────────┐
│          Data Layer                     │
│  • ProjectRepository (interface)        │
│  • ProjectRepositoryImpl                │
│  • ProjectDao (Room DAO)                │
│  • ProjectsApi (Retrofit)               │
│  • OutboxDao (offline queue)            │
└─────────────────────────────────────────┘
```

### Module Integration

The Projects Module integrates with the app via Hilt dependency injection:

```kotlin
@Module
@InstallIn(SingletonComponent::class)
abstract class ProjectsModule {

    @Binds
    @IntoSet
    abstract fun bindProjectsModule(module: ProjectsModuleImpl): Module
}
```

This allows the module to be:
- Enabled/disabled per workspace in settings
- Discovered automatically via module registry
- Integrated with navigation and deep linking

## Data Layer

### Domain Models

**Project:**

```kotlin
data class Project(
    val id: String,
    val workspaceId: String,
    val title: String,
    val description: String?,
    val status: ProjectStatus,
    val priority: Priority,
    val startDate: Instant?,
    val endDate: Instant?,
    val progress: Int, // 0-100
    val taskCount: Int,
    val createdAt: Instant,
    val updatedAt: Instant,
    val createdBy: String
)
```

**Task:**

```kotlin
data class Task(
    val id: String,
    val projectId: String,
    val parentTaskId: String?, // For subtasks
    val title: String,
    val description: String?,
    val status: TaskStatus,
    val priority: Priority,
    val assigneeId: String?,
    val dueDate: Instant?,
    val estimatedHours: Int?,
    val actualHours: Int?,
    val completedAt: Instant?,
    val dependsOn: List<String>, // Task IDs this task depends on
    val createdAt: Instant,
    val updatedAt: Instant
)
```

### Enums

**ProjectStatus:**

```kotlin
enum class ProjectStatus {
    PLANNING,
    ACTIVE,
    ON_HOLD,
    COMPLETED,
    ARCHIVED
}
```

**TaskStatus:**

```kotlin
enum class TaskStatus {
    TODO,
    IN_PROGRESS,
    BLOCKED,
    DONE,
    ARCHIVED
}
```

**Priority:**

```kotlin
enum class Priority {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}
```

### Database Entities

**ProjectEntity:**

```kotlin
@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "workspace_id") val workspaceId: String,
    val title: String,
    val description: String?,
    val status: String, // Stored as string, converted to enum
    val priority: String,
    @ColumnInfo(name = "start_date") val startDate: Long?,
    @ColumnInfo(name = "end_date") val endDate: Long?,
    val progress: Int = 0,
    @ColumnInfo(name = "task_count") val taskCount: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "created_by") val createdBy: String,
    @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long? = null,
    @ColumnInfo(name = "is_synced") val isSynced: Boolean = false
)
```

**TaskEntity:**

```kotlin
@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("project_id"), Index("parent_task_id")]
)
data class TaskEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "project_id") val projectId: String,
    @ColumnInfo(name = "parent_task_id") val parentTaskId: String?,
    val title: String,
    val description: String?,
    val status: String,
    val priority: String,
    @ColumnInfo(name = "assignee_id") val assigneeId: String?,
    @ColumnInfo(name = "due_date") val dueDate: Long?,
    @ColumnInfo(name = "estimated_hours") val estimatedHours: Int?,
    @ColumnInfo(name = "actual_hours") val actualHours: Int?,
    @ColumnInfo(name = "completed_at") val completedAt: Long?,
    @ColumnInfo(name = "depends_on") val dependsOn: String, // JSON array of task IDs
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long? = null
)
```

### Data Access Objects (DAOs)

**ProjectDao:**

```kotlin
@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE workspace_id = :workspaceId ORDER BY created_at DESC")
    fun getByWorkspace(workspaceId: String): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    fun getByIdFlow(projectId: String): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getById(projectId: String): ProjectEntity?

    @Query("SELECT * FROM projects WHERE workspace_id = :workspaceId AND status = :status")
    fun getByWorkspaceAndStatus(workspaceId: String, status: String): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE workspace_id = :workspaceId AND priority = :priority")
    fun getByWorkspaceAndPriority(workspaceId: String, priority: String): Flow<List<ProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: ProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(projects: List<ProjectEntity>)

    @Update
    suspend fun update(project: ProjectEntity)

    @Delete
    suspend fun delete(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteById(projectId: String)

    @Query("DELETE FROM projects WHERE workspace_id = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)
}
```

**TaskDao:**

```kotlin
@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE project_id = :projectId ORDER BY created_at DESC")
    fun getByProject(projectId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :taskId")
    fun getByIdFlow(taskId: String): Flow<TaskEntity?>

    @Query("SELECT * FROM tasks WHERE id = :taskId")
    suspend fun getById(taskId: String): TaskEntity?

    @Query("SELECT * FROM tasks WHERE parent_task_id = :parentTaskId")
    fun getSubtasks(parentTaskId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE assignee_id = :assigneeId AND status != 'DONE'")
    fun getTasksByAssignee(assigneeId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE project_id = :projectId AND status = :status")
    fun getTasksByStatus(projectId: String, status: String): Flow<List<TaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<TaskEntity>)

    @Update
    suspend fun update(task: TaskEntity)

    @Delete
    suspend fun delete(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :taskId")
    suspend fun deleteById(taskId: String)

    @Query("DELETE FROM tasks WHERE project_id = :projectId")
    suspend fun deleteByProject(projectId: String)
}
```

## Repository Pattern

### ProjectRepository Interface

```kotlin
interface ProjectRepository {
    // Query operations (Flow for reactive updates)
    fun getProjectsByWorkspace(workspaceId: String): Flow<List<Project>>
    fun getProjectById(projectId: String): Flow<Project?>
    fun getProjectsByStatus(workspaceId: String, status: String): Flow<List<Project>>
    fun getProjectsByPriority(workspaceId: String, priority: String): Flow<List<Project>>

    // Mutation operations (suspend for one-time operations)
    suspend fun createProject(request: CreateProjectRequest): ApiResult<Project>
    suspend fun updateProject(projectId: String, request: UpdateProjectRequest): ApiResult<Project>
    suspend fun deleteProject(projectId: String): ApiResult<Unit>
    suspend fun archiveProject(projectId: String): ApiResult<Project>

    // Sync operations
    suspend fun syncProjects(workspaceId: String): ApiResult<Unit>
    suspend fun getProjectStats(projectId: String): ApiResult<Map<String, Int>>
}
```

### Offline-First Implementation

The repository implementation uses the **offline-first pattern**:

1. **Read from Room** - Always read from local database (Flow provides reactive updates)
2. **Write optimistically** - Update Room immediately, show changes in UI
3. **Sync to server** - Call API in background
4. **Handle failures** - Queue to outbox if offline or API fails
5. **Background sync** - ModuleSyncWorker processes outbox every 15 minutes

**Example: createProject**

```kotlin
override suspend fun createProject(request: CreateProjectRequest): ApiResult<Project> {
    return if (networkMonitor.isOnline) {
        when (val result = safeApiCall { projectsApi.createProject(request) }) {
            is ApiResult.Success -> {
                // Save to Room cache
                projectDao.insert(result.data.toEntity())
                ApiResult.Success(result.data.toDomain())
            }
            is ApiResult.Error -> {
                // Queue to outbox for retry
                queueToOutbox(EntityType.PROJECT, Operation.CREATE, request)
                result
            }
            is ApiResult.NetworkError -> {
                queueToOutbox(EntityType.PROJECT, Operation.CREATE, request)
                ApiResult.NetworkError
            }
        }
    } else {
        // Offline: queue to outbox immediately
        queueToOutbox(EntityType.PROJECT, Operation.CREATE, request)
        ApiResult.NetworkError
    }
}
```

**Example: updateProject with Optimistic UI**

```kotlin
override suspend fun updateProject(
    projectId: String,
    request: UpdateProjectRequest
): ApiResult<Project> {
    // Get current entity for rollback
    val original = projectDao.getById(projectId) ?: return ApiResult.Error(-1, "Project not found")

    // Optimistic update (update Room immediately)
    val optimisticEntity = original.copy(
        title = request.title ?: original.title,
        description = request.description ?: original.description,
        status = request.status ?: original.status,
        priority = request.priority ?: original.priority,
        progress = request.progress ?: original.progress,
        updatedAt = System.currentTimeMillis()
    )
    projectDao.update(optimisticEntity)

    return if (networkMonitor.isOnline) {
        when (val result = safeApiCall { projectsApi.updateProject(projectId, request) }) {
            is ApiResult.Success -> {
                // Update Room with server response (server wins)
                projectDao.update(result.data.toEntity())
                ApiResult.Success(result.data.toDomain())
            }
            is ApiResult.Error -> {
                // Rollback optimistic update
                projectDao.update(original)
                // Queue to outbox
                queueToOutbox(EntityType.PROJECT, Operation.UPDATE, request, projectId)
                result
            }
            is ApiResult.NetworkError -> {
                // Keep optimistic update, queue to outbox
                queueToOutbox(EntityType.PROJECT, Operation.UPDATE, request, projectId)
                ApiResult.NetworkError
            }
        }
    } else {
        // Keep optimistic update, queue to outbox
        queueToOutbox(EntityType.PROJECT, Operation.UPDATE, request, projectId)
        ApiResult.NetworkError
    }
}
```

## ViewModel Layer

### ProjectsViewModel

Manages UI state for the projects list screen:

```kotlin
@HiltViewModel
class ProjectsViewModel @Inject constructor(
    private val projectRepository: ProjectRepository,
    private val workspaceRepository: WorkspaceRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<List<Project>>>(UiState.Loading)
    val uiState: StateFlow<UiState<List<Project>>> = _uiState.asStateFlow()

    private val _currentWorkspaceId = MutableStateFlow<String?>(null)

    fun loadProjects(workspaceId: String) {
        _currentWorkspaceId.value = workspaceId

        viewModelScope.launch {
            projectRepository.getProjectsByWorkspace(workspaceId)
                .catch { e -> _uiState.value = UiState.Error(e.message ?: "Unknown error") }
                .collect { projects -> _uiState.value = UiState.Success(projects) }
        }
    }

    fun filterByStatus(status: ProjectStatus) {
        val workspaceId = _currentWorkspaceId.value ?: return

        viewModelScope.launch {
            projectRepository.getProjectsByStatus(workspaceId, status.name)
                .collect { projects -> _uiState.value = UiState.Success(projects) }
        }
    }

    fun createProject(request: CreateProjectRequest) {
        viewModelScope.launch {
            when (val result = projectRepository.createProject(request)) {
                is ApiResult.Success -> {
                    // Project added to Room, UI will update via Flow
                }
                is ApiResult.Error -> {
                    // Show error message
                }
                is ApiResult.NetworkError -> {
                    // Queued to outbox, show "Queued for sync" message
                }
            }
        }
    }

    fun syncProjects() {
        val workspaceId = _currentWorkspaceId.value ?: return

        viewModelScope.launch {
            projectRepository.syncProjects(workspaceId)
        }
    }
}
```

### TasksViewModel

Manages UI state for task list and task detail screens:

```kotlin
@HiltViewModel
class TasksViewModel @Inject constructor(
    private val taskRepository: TaskRepository,
    private val projectRepository: ProjectRepository
) : ViewModel() {

    private val _tasksUiState = MutableStateFlow<UiState<List<Task>>>(UiState.Loading)
    val tasksUiState: StateFlow<UiState<List<Task>>> = _tasksUiState.asStateFlow()

    private val _taskDetailUiState = MutableStateFlow<UiState<Task?>>(UiState.Loading)
    val taskDetailUiState: StateFlow<UiState<Task?>> = _taskDetailUiState.asStateFlow()

    fun loadTasks(projectId: String) {
        viewModelScope.launch {
            taskRepository.getTasksByProject(projectId)
                .catch { e -> _tasksUiState.value = UiState.Error(e.message ?: "Unknown error") }
                .collect { tasks -> _tasksUiState.value = UiState.Success(tasks) }
        }
    }

    fun loadTaskDetail(taskId: String) {
        viewModelScope.launch {
            taskRepository.getTaskById(taskId)
                .catch { e -> _taskDetailUiState.value = UiState.Error(e.message ?: "Unknown error") }
                .collect { task -> _taskDetailUiState.value = UiState.Success(task) }
        }
    }

    fun createTask(request: CreateTaskRequest) {
        viewModelScope.launch {
            taskRepository.createTask(request)
        }
    }

    fun updateTaskStatus(taskId: String, status: TaskStatus) {
        viewModelScope.launch {
            val request = UpdateTaskStatusRequest(status = status)
            taskRepository.updateTaskStatus(taskId, request)
        }
    }

    fun markTaskDone(taskId: String) {
        updateTaskStatus(taskId, TaskStatus.DONE)
    }
}
```

## UI Components

### ProjectCard

Displays a project in the list:

```kotlin
@Composable
fun ProjectCard(
    project: Project,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            // Title and status badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                ProjectStatusBadge(status = project.status)
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Description
            if (project.description != null) {
                Text(
                    text = project.description,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(8.dp))
            }

            // Progress bar
            LinearProgressIndicator(
                progress = project.progress / 100f,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Task count and dates
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${project.taskCount} tasks",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                project.endDate?.let { endDate ->
                    Text(
                        text = "Due: ${formatDate(endDate)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (endDate < Clock.System.now()) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}
```

### ProjectList

Displays a list of projects with filtering:

```kotlin
@Composable
fun ProjectList(
    projects: List<Project>,
    onProjectClick: (Project) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(
            items = projects,
            key = { it.id }
        ) { project ->
            ProjectCard(
                project = project,
                onClick = { onProjectClick(project) }
            )
        }
    }
}
```

### ProjectsScreen

Main screen for viewing projects:

```kotlin
@Composable
fun ProjectsScreen(
    viewModel: ProjectsViewModel = hiltViewModel(),
    workspaceId: String,
    onProjectClick: (String) -> Unit,
    onAddProject: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(workspaceId) {
        viewModel.loadProjects(workspaceId)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Projects") },
                actions = {
                    IconButton(onClick = { viewModel.syncProjects() }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Sync")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddProject) {
                Icon(Icons.Default.Add, contentDescription = "Add Project")
            }
        }
    ) { padding ->
        when (val state = uiState) {
            is UiState.Loading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Success -> {
                ProjectList(
                    projects = state.data,
                    onProjectClick = { project -> onProjectClick(project.id) },
                    modifier = Modifier.padding(padding)
                )
            }
            is UiState.Error -> {
                ErrorMessage(
                    message = state.message,
                    onRetry = { viewModel.loadProjects(workspaceId) },
                    modifier = Modifier.padding(padding)
                )
            }
        }
    }
}
```

## Workflows

### Create Project Workflow

```
User → Tap FAB → Show Create Dialog → Enter Details → Tap Create
   ↓
ViewModel.createProject(request)
   ↓
ProjectRepository.createProject(request)
   ├─ Online → API call → Save to Room → Success
   └─ Offline → Queue to outbox → Show "Queued for sync"
   ↓
UI updates via Flow (new project appears in list)
```

**Code Example:**

```kotlin
fun onCreateProject(name: String, description: String) {
    viewModelScope.launch {
        val request = CreateProjectRequest(
            workspaceId = currentWorkspaceId,
            title = name,
            description = description,
            status = ProjectStatus.PLANNING,
            priority = Priority.MEDIUM
        )

        when (val result = projectRepository.createProject(request)) {
            is ApiResult.Success -> {
                showMessage("Project created successfully")
            }
            is ApiResult.NetworkError -> {
                showMessage("Project queued for sync (offline)")
            }
            is ApiResult.Error -> {
                showMessage("Failed: ${result.message}")
            }
        }
    }
}
```

### Update Project Workflow (Optimistic UI)

```
User → Edit Project → Change Status → Tap Save
   ↓
Repository updates Room immediately (optimistic)
   ↓
UI updates instantly via Flow
   ↓
API call in background
   ├─ Success → Update Room with server response
   ├─ Failure → Rollback + Queue to outbox
   └─ Offline → Keep optimistic + Queue to outbox
```

### Archive Project Workflow

```
User → Long Press Project → Tap "Archive"
   ↓
ViewModel.archiveProject(projectId)
   ↓
Repository calls archiveProject API
   ↓
Server changes status to ARCHIVED
   ↓
Update Room with server response
   ↓
UI filters out archived projects (or moves to "Archived" tab)
```

## Task Hierarchy

### Subtask Support

Tasks can have parent-child relationships for complex work breakdown:

**Create Subtask:**

```kotlin
fun createSubtask(parentTask: Task, title: String) {
    viewModelScope.launch {
        val request = CreateTaskRequest(
            projectId = parentTask.projectId,
            parentTaskId = parentTask.id, // Link to parent
            title = title,
            description = "Subtask of '${parentTask.title}'",
            status = TaskStatus.TODO,
            priority = parentTask.priority,
            assigneeId = parentTask.assigneeId
        )

        taskRepository.createTask(request)
    }
}
```

**Display Subtasks:**

```kotlin
@Composable
fun TaskWithSubtasks(
    task: Task,
    subtasks: List<Task>,
    onTaskClick: (Task) -> Unit
) {
    Column {
        // Parent task
        TaskCard(
            task = task,
            onClick = { onTaskClick(task) }
        )

        // Subtasks (indented)
        if (subtasks.isNotEmpty()) {
            Column(modifier = Modifier.padding(start = 32.dp)) {
                subtasks.forEach { subtask ->
                    TaskCard(
                        task = subtask,
                        onClick = { onTaskClick(subtask) }
                    )
                }
            }
        }
    }
}
```

### Task Dependencies

Tasks can depend on other tasks (blocking relationships):

**Set Dependency:**

```kotlin
fun setTaskDependency(taskId: String, dependsOnTaskId: String) {
    viewModelScope.launch {
        val task = taskRepository.getTaskById(taskId).first() ?: return@launch
        val updatedDependencies = task.dependsOn + dependsOnTaskId

        val request = UpdateTaskRequest(
            dependsOn = updatedDependencies
        )

        taskRepository.updateTask(taskId, request)
    }
}
```

**Check if Task is Blocked:**

```kotlin
suspend fun isTaskBlocked(task: Task): Boolean {
    if (task.dependsOn.isEmpty()) return false

    // Check if all dependencies are DONE
    return task.dependsOn.any { dependencyId ->
        val dependency = taskRepository.getTaskById(dependencyId).first()
        dependency?.status != TaskStatus.DONE
    }
}
```

## Progress Calculation

Project progress is calculated based on task completion:

**Formula:**

```
progress = (completed_tasks / total_tasks) * 100
```

**Implementation:**

```kotlin
suspend fun calculateProjectProgress(projectId: String): Int {
    val tasks = taskRepository.getTasksByProject(projectId).first()

    if (tasks.isEmpty()) return 0

    val completedTasks = tasks.count { it.status == TaskStatus.DONE }
    val totalTasks = tasks.size

    return ((completedTasks.toFloat() / totalTasks) * 100).toInt()
}
```

**Auto-Update on Task Completion:**

```kotlin
fun markTaskDone(taskId: String) {
    viewModelScope.launch {
        // Update task status
        taskRepository.updateTaskStatus(
            taskId = taskId,
            request = UpdateTaskStatusRequest(status = TaskStatus.DONE)
        )

        // Get task to find project
        val task = taskRepository.getTaskById(taskId).first() ?: return@launch

        // Recalculate project progress
        val newProgress = calculateProjectProgress(task.projectId)

        // Update project
        projectRepository.updateProject(
            projectId = task.projectId,
            request = UpdateProjectRequest(progress = newProgress)
        )
    }
}
```

## Code Examples

### Complete Create Project Flow

```kotlin
@Composable
fun CreateProjectDialog(
    workspaceId: String,
    onDismiss: () -> Unit,
    viewModel: ProjectsViewModel = hiltViewModel()
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf(Priority.MEDIUM) }
    var startDate by remember { mutableStateOf<Instant?>(null) }
    var endDate by remember { mutableStateOf<Instant?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Project") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Project Name") },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )

                // Priority dropdown
                PriorityDropdown(
                    selected = priority,
                    onSelect = { priority = it }
                )

                // Date pickers
                DateRangePicker(
                    startDate = startDate,
                    endDate = endDate,
                    onStartDateChange = { startDate = it },
                    onEndDateChange = { endDate = it }
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    viewModel.createProject(
                        CreateProjectRequest(
                            workspaceId = workspaceId,
                            title = name,
                            description = description.ifBlank { null },
                            status = ProjectStatus.PLANNING,
                            priority = priority,
                            startDate = startDate,
                            endDate = endDate
                        )
                    )
                    onDismiss()
                },
                enabled = name.isNotBlank()
            ) {
                Text("Create")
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

### Filter Projects by Status

```kotlin
@Composable
fun ProjectsScreenWithFilters(
    viewModel: ProjectsViewModel = hiltViewModel(),
    workspaceId: String
) {
    var selectedFilter by remember { mutableStateOf<ProjectStatus?>(null) }
    val uiState by viewModel.uiState.collectAsState()

    Column {
        // Filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedFilter == null,
                onClick = {
                    selectedFilter = null
                    viewModel.loadProjects(workspaceId)
                },
                label = { Text("All") }
            )

            ProjectStatus.values().forEach { status ->
                FilterChip(
                    selected = selectedFilter == status,
                    onClick = {
                        selectedFilter = status
                        viewModel.filterByStatus(status)
                    },
                    label = { Text(status.name.replace('_', ' ')) }
                )
            }
        }

        // Projects list
        when (val state = uiState) {
            is UiState.Success -> {
                ProjectList(
                    projects = state.data,
                    onProjectClick = { /* navigate */ }
                )
            }
            // ... handle Loading and Error states
        }
    }
}
```

### Voice Command Integration

```kotlin
// In VoiceCommandRouter.kt
suspend fun handleCreateProjectCommand(
    command: String,
    workspaceId: String,
    userId: String
): VoiceResponse {
    // Extract project name from "create project [name]"
    val projectName = command.removePrefix("create project").trim()

    if (projectName.isBlank()) {
        return VoiceResponse.Error("Please specify a project name")
    }

    val request = CreateProjectRequest(
        workspaceId = workspaceId,
        title = projectName,
        description = "Created via voice command",
        status = ProjectStatus.ACTIVE,
        priority = Priority.MEDIUM
    )

    return when (val result = projectRepository.createProject(request)) {
        is ApiResult.Success -> {
            VoiceResponse.Success("Project '$projectName' created successfully")
        }
        is ApiResult.NetworkError -> {
            VoiceResponse.Success("Project '$projectName' queued for creation when online")
        }
        is ApiResult.Error -> {
            VoiceResponse.Error("Failed to create project: ${result.message}")
        }
    }
}
```

## Summary

The Projects Module provides comprehensive project and task management with:

- **Offline-First Architecture** - Full functionality without network
- **Reactive UI** - Automatic updates via Kotlin Flow
- **Hierarchical Tasks** - Subtasks and dependencies
- **Progress Tracking** - Real-time calculation
- **Voice Integration** - Create and update via voice commands
- **Background Sync** - Automatic synchronization every 15 minutes

This module demonstrates modern Android development best practices with Clean Architecture, MVVM, Jetpack Compose, Room, and Hilt dependency injection.
