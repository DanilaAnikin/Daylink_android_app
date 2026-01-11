# API Integration Documentation

**Author**: Android Development Team
**Last Updated**: October 15, 2025
**Version**: 2.0 (Feature 017 - Android Native Refactoring)

## Overview

The Android Daylink app integrates with a FastAPI backend server using Retrofit HTTP client. All API communication follows REST principles with JWT authentication, offline-first caching, and background synchronization.

## Table of Contents

1. [Architecture](#architecture)
2. [Authentication Flow](#authentication-flow)
3. [API Endpoints](#api-endpoints)
4. [Request/Response Models](#requestresponse-models)
5. [Error Handling](#error-handling)
6. [Offline Support](#offline-support)
7. [Code Examples](#code-examples)

---

## Architecture

### Technology Stack

- **HTTP Client**: Retrofit 2.9+
- **Serialization**: Kotlinx Serialization
- **Authentication**: JWT tokens via `AuthInterceptor`
- **Base URL Configuration**: Dynamic via `DynamicBaseUrlInterceptor`
- **Offline Caching**: Room database with Repository pattern

### Key Components

```
data/remote/
├── api/                    # Retrofit API interfaces
│   ├── ProjectsApi.kt     # 7 endpoints for projects
│   ├── TasksApi.kt        # 8 endpoints for tasks
│   └── IssuesApi.kt       # 10 endpoints for issues
├── models/                 # Request/response DTOs
│   ├── ProjectModels.kt
│   ├── TaskModels.kt
│   └── IssueModels.kt
└── interceptors/
    ├── AuthInterceptor.kt          # JWT token injection
    └── DynamicBaseUrlInterceptor.kt # Runtime URL configuration
```

### Retrofit Configuration

**File**: `network/RetrofitClient.kt`

```kotlin
object RetrofitClient {
    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(AuthInterceptor(secureTokenStorage))
        .addInterceptor(DynamicBaseUrlInterceptor(serverConfigRepository))
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl("http://placeholder.com/") // Overridden by DynamicBaseUrlInterceptor
        .client(okHttpClient)
        .addConverterFactory(Json.asConverterFactory("application/json".toMediaType()))
        .build()
}
```

---

## Authentication Flow

### JWT Token Management

All API requests (except authentication endpoints) require a valid JWT token:

1. **Token Storage**: Android Keystore-backed `SecureTokenStorage`
2. **Token Injection**: `AuthInterceptor` adds `Authorization: Bearer <token>` header
3. **Token Validation**: Backend validates signature and expiration
4. **Token Refresh**: Manual re-authentication when expired (7-day expiration)

### Authentication Endpoints

**Base Path**: `/api/v1/auth`

#### 1. Email Validation (Pre-Auth)
```http
POST /api/v1/auth/email
Content-Type: application/json

{
  "email": "user@example.com"
}

Response 200 OK:
{
  "exists": true,
  "require_password": false,  // true = password auth, false = OTP auth
  "message": "User exists. We'll send you an OTP."
}
```

#### 2. OTP Login
```http
POST /api/v1/auth/otp/request
Content-Type: application/json

{
  "email": "user@example.com"
}

Response 200 OK:
{
  "message": "OTP sent to email",
  "otp_expires_at": "2025-10-15T12:35:00Z"
}

POST /api/v1/auth/otp/verify
Content-Type: application/json

{
  "email": "user@example.com",
  "otp": "123456"
}

Response 200 OK:
{
  "access_token": "eyJhbGciOiJIUzI1NiIs...",
  "token_type": "bearer",
  "expires_at": "2025-10-22T12:30:00Z",
  "user": {
    "id": "uuid-here",
    "email": "user@example.com",
    "full_name": "John Doe"
  }
}
```

#### 3. Token Validation
```http
GET /api/v1/auth/validate
Authorization: Bearer <token>

Response 200 OK:
{
  "valid": true,
  "user": { ... }
}

Response 401 Unauthorized:
{
  "detail": "Invalid token or expired"
}
```

### Auth Flow Implementation

**File**: `data/repository/AuthRepositoryImpl.kt`

```kotlin
override suspend fun validateToken(token: String): ApiResult<Boolean> = safeApiCall {
    val response = authApi.validateToken()
    if (response.isSuccessful) {
        ApiResult.Success(true)
    } else {
        ApiResult.Error("Token invalid or expired")
    }
}
```

---

## API Endpoints

### Projects Module

**API Interface**: `data/remote/api/ProjectsApi.kt`
**Base Path**: `/api/v1/projects`

#### 1. Get Projects (Paginated)
```http
GET /api/v1/projects?workspace_id={id}&limit=50&cursor={cursor}&status={status}
Authorization: Bearer <token>

Query Parameters:
- workspace_id (required): UUID of workspace
- limit (optional): Items per page (default: 50, max: 100)
- cursor (optional): Pagination cursor (null for first page)
- status (optional): ACTIVE | ON_HOLD | COMPLETED | ARCHIVED
- priority (optional): HIGH | MEDIUM | LOW

Response 200 OK:
{
  "projects": [
    {
      "id": "project-uuid",
      "workspace_id": "workspace-uuid",
      "title": "Q4 Product Launch",
      "description": "Launch new features",
      "status": "ACTIVE",
      "priority": "HIGH",
      "progress": 75,
      "created_by_user_id": "user-uuid",
      "created_at": "2025-10-01T10:00:00Z",
      "updated_at": "2025-10-15T12:00:00Z"
    }
  ],
  "cursor": "next-page-token",
  "total": 42
}
```

#### 2. Get Single Project
```http
GET /api/v1/projects/{id}
Authorization: Bearer <token>

Response 200 OK:
{
  "id": "project-uuid",
  "workspace_id": "workspace-uuid",
  "title": "Q4 Product Launch",
  ...
}
```

#### 3. Create Project
```http
POST /api/v1/projects
Authorization: Bearer <token>
Content-Type: application/json

{
  "workspace_id": "workspace-uuid",
  "title": "New Project",
  "description": "Project description (markdown supported)",
  "status": "ACTIVE",
  "priority": "MEDIUM"
}

Response 201 Created:
{
  "id": "new-project-uuid",
  ...
}
```

#### 4. Update Project
```http
PUT /api/v1/projects/{id}
Authorization: Bearer <token>
Content-Type: application/json

{
  "title": "Updated Title",
  "status": "ON_HOLD",
  "progress": 50
}

Response 200 OK:
{
  "id": "project-uuid",
  ...
}
```

#### 5. Archive Project
```http
POST /api/v1/projects/{id}/archive
Authorization: Bearer <token>

Response 200 OK:
{
  "id": "project-uuid",
  "status": "ARCHIVED",
  ...
}
```

#### 6. Delete Project
```http
DELETE /api/v1/projects/{id}
Authorization: Bearer <token>

Response 204 No Content
```

#### 7. Get Project Statistics
```http
GET /api/v1/projects/{id}/stats
Authorization: Bearer <token>

Response 200 OK:
{
  "project_id": "project-uuid",
  "total_tasks": 10,
  "todo_tasks": 2,
  "in_progress_tasks": 3,
  "done_tasks": 5,
  "archived_tasks": 0,
  "progress": 80
}
```

### Tasks Module

**API Interface**: `data/remote/api/TasksApi.kt`
**Base Path**: `/api/v1/tasks`

#### 1. Get Tasks by Project
```http
GET /api/v1/tasks?project_id={id}&limit=50
Authorization: Bearer <token>

Response 200 OK:
{
  "tasks": [
    {
      "id": "task-uuid",
      "project_id": "project-uuid",
      "parent_task_id": null,
      "title": "Implement API endpoint",
      "description": "Build REST API for tasks",
      "status": "IN_PROGRESS",
      "priority": "HIGH",
      "assignee_id": "user-uuid",
      "due_date": "2025-10-20T00:00:00Z",
      "created_at": "2025-10-10T10:00:00Z",
      "updated_at": "2025-10-15T12:00:00Z"
    }
  ],
  "cursor": null,
  "total": 8
}
```

#### 2. Create Task
```http
POST /api/v1/tasks
Authorization: Bearer <token>
Content-Type: application/json

{
  "project_id": "project-uuid",
  "parent_task_id": null,
  "title": "New Task",
  "description": "Task details",
  "status": "TODO",
  "priority": "MEDIUM",
  "assignee_id": "user-uuid",
  "due_date": "2025-10-25T00:00:00Z"
}

Response 201 Created:
{
  "id": "new-task-uuid",
  ...
}
```

#### 3. Update Task Status
```http
PUT /api/v1/tasks/{id}/status
Authorization: Bearer <token>
Content-Type: application/json

{
  "status": "DONE"
}

Response 200 OK:
{
  "id": "task-uuid",
  "status": "DONE",
  ...
}
```

#### 4. Upload Image Attachment
```http
POST /api/v1/tasks/{id}/attachments
Authorization: Bearer <token>
Content-Type: multipart/form-data

Form Data:
- file: <image file> (max 5MB)

Response 201 Created:
{
  "id": "attachment-uuid",
  "task_id": "task-uuid",
  "url": "https://storage.example.com/attachments/file.jpg",
  "filename": "screenshot.jpg",
  "size": 1024000,
  "created_at": "2025-10-15T12:30:00Z"
}
```

### Issues Module

**API Interface**: `data/remote/api/IssuesApi.kt`
**Base Path**: `/api/v1/issues`

#### 1. Get Issues by Workspace
```http
GET /api/v1/issues?workspace_id={id}&queue={queue}&status={status}&severity={severity}
Authorization: Bearer <token>

Query Parameters:
- workspace_id (required): UUID of workspace
- queue (optional): BUGS | SUPPORT_REQUESTS | CHANGE_REQUESTS
- status (optional): NEW | TRIAGED | ASSIGNED | RESOLVED
- severity (optional): CRITICAL | HIGH | MEDIUM | LOW

Response 200 OK:
{
  "issues": [
    {
      "id": "issue-uuid",
      "workspace_id": "workspace-uuid",
      "title": "App crashes on login",
      "description": "When clicking login button...",
      "queue": "BUGS",
      "status": "NEW",
      "severity": "HIGH",
      "impact": "MEDIUM",
      "assignee_id": null,
      "task_id": null,
      "created_by_user_id": "user-uuid",
      "created_at": "2025-10-15T10:00:00Z",
      "updated_at": "2025-10-15T10:00:00Z"
    }
  ],
  "cursor": null,
  "total": 15
}
```

#### 2. Create Issue
```http
POST /api/v1/issues
Authorization: Bearer <token>
Content-Type: application/json

{
  "workspace_id": "workspace-uuid",
  "title": "Bug: Login error",
  "description": "Detailed description...",
  "queue": "BUGS",
  "severity": "MEDIUM",
  "impact": "LOW"
}

Response 201 Created:
{
  "id": "new-issue-uuid",
  "status": "NEW",
  ...
}
```

#### 3. Triage Issue
```http
PUT /api/v1/issues/{id}/triage
Authorization: Bearer <token>
Content-Type: application/json

{
  "severity": "HIGH",
  "impact": "HIGH",
  "assignee_id": "user-uuid"
}

Response 200 OK:
{
  "id": "issue-uuid",
  "status": "TRIAGED",
  "severity": "HIGH",
  "impact": "HIGH",
  "assignee_id": "user-uuid",
  ...
}
```

#### 4. Add Comment
```http
POST /api/v1/issues/{id}/comments
Authorization: Bearer <token>
Content-Type: application/json

{
  "content": "This looks like a configuration issue. @john can you check?",
  "mentions": ["john"]
}

Response 201 Created:
{
  "id": "comment-uuid",
  "issue_id": "issue-uuid",
  "content": "This looks like a configuration issue. @john can you check?",
  "mentions": ["john"],
  "created_by_user_id": "user-uuid",
  "created_at": "2025-10-15T12:00:00Z"
}
```

#### 5. Convert Issue to Task
```http
POST /api/v1/issues/{id}/convert-to-task
Authorization: Bearer <token>
Content-Type: application/json

{
  "project_id": "project-uuid"
}

Response 200 OK:
{
  "task_id": "new-task-uuid",
  "issue": {
    "id": "issue-uuid",
    "status": "RESOLVED",
    "task_id": "new-task-uuid",
    ...
  }
}
```

---

## Request/Response Models

### Data Transfer Objects (DTOs)

All API models use Kotlinx Serialization with `@Serializable` and `@SerialName` annotations.

**Location**: `data/remote/models/`

#### Project Models

```kotlin
@Serializable
data class CreateProjectRequest(
    @SerialName("workspace_id")
    val workspaceId: String,
    val title: String,
    val description: String? = null,
    val status: String = "ACTIVE",
    val priority: String = "MEDIUM"
)

@Serializable
data class ProjectResponse(
    val id: String,
    @SerialName("workspace_id")
    val workspaceId: String,
    val title: String,
    val description: String?,
    val status: String,
    val priority: String,
    val progress: Int,
    @SerialName("created_by_user_id")
    val createdByUserId: String,
    @SerialName("created_at")
    val createdAt: String,  // ISO 8601 timestamp
    @SerialName("updated_at")
    val updatedAt: String
)
```

#### Task Models

```kotlin
@Serializable
data class CreateTaskRequest(
    @SerialName("project_id")
    val projectId: String,
    @SerialName("parent_task_id")
    val parentTaskId: String? = null,
    val title: String,
    val description: String? = null,
    val status: String = "TODO",
    val priority: String = "MEDIUM",
    @SerialName("assignee_id")
    val assigneeId: String? = null,
    @SerialName("due_date")
    val dueDate: String? = null  // ISO 8601 date
)
```

### Model Transformations

Each model file includes extension functions for API ↔ domain ↔ entity transformations:

```kotlin
// API Response → Domain Model
fun ProjectResponse.toDomain(): Project = Project(
    id = id,
    workspaceId = workspaceId,
    title = title,
    status = ProjectStatus.valueOf(status),
    priority = Priority.valueOf(priority),
    createdAt = Instant.parse(createdAt),
    updatedAt = Instant.parse(updatedAt)
)

// API Response → Room Entity
fun ProjectResponse.toEntity(): ProjectEntity = ProjectEntity(
    id = id,
    workspaceId = workspaceId,
    title = title,
    createdAt = Instant.parse(createdAt).toEpochMilliseconds(),
    updatedAt = Instant.parse(updatedAt).toEpochMilliseconds()
)

// Domain Model → API Request
fun Project.toUpdateRequest(): UpdateProjectRequest = UpdateProjectRequest(
    title = title,
    status = status.name,
    priority = priority.name,
    progress = progress
)
```

---

## Error Handling

### HTTP Status Codes

| Code | Meaning | Handling |
|------|---------|----------|
| 200 OK | Success | Parse response body |
| 201 Created | Resource created | Parse new resource |
| 204 No Content | Delete successful | No response body |
| 400 Bad Request | Invalid input | Show validation errors |
| 401 Unauthorized | Invalid token | Redirect to auth |
| 403 Forbidden | Insufficient permissions | Show error message |
| 404 Not Found | Resource not found | Handle gracefully |
| 409 Conflict | Resource conflict | Apply conflict resolution |
| 500 Server Error | Server issue | Retry or queue offline |

### ApiResult Wrapper

**File**: `util/ApiResult.kt`

```kotlin
sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class Error(val message: String, val code: Int? = null) : ApiResult<Nothing>()
    data class NetworkError(val exception: Throwable) : ApiResult<Nothing>()
}

suspend fun <T> safeApiCall(apiCall: suspend () -> Response<T>): ApiResult<T> {
    return try {
        val response = apiCall()
        if (response.isSuccessful) {
            ApiResult.Success(response.body()!!)
        } else {
            ApiResult.Error(
                message = response.errorBody()?.string() ?: "Unknown error",
                code = response.code()
            )
        }
    } catch (e: IOException) {
        ApiResult.NetworkError(e)
    } catch (e: Exception) {
        ApiResult.Error(message = e.message ?: "Unexpected error")
    }
}
```

### Repository Error Handling

**File**: `data/repository/ProjectRepositoryImpl.kt`

```kotlin
override suspend fun createProject(request: CreateProjectRequest): ApiResult<Project> = safeApiCall {
    projectsApi.createProject(request)
}.map { it.toDomain() }
    .onSuccess { project ->
        // Save to local database on success
        projectDao.insert(project.toEntity())
    }
    .onError { error ->
        // Queue to outbox for offline sync
        if (error is ApiResult.NetworkError) {
            outboxDao.insert(OutboxItem(
                entityType = EntityType.PROJECT,
                operation = Operation.CREATE,
                payload = Json.encodeToString(request)
            ))
        }
    }
```

### User-Facing Error Messages

```kotlin
fun ApiResult.Error.toUserMessage(): String = when (code) {
    400 -> "Invalid input. Please check your data."
    401 -> "Your session has expired. Please log in again."
    403 -> "You don't have permission to perform this action."
    404 -> "The requested item could not be found."
    409 -> "This item has been modified by another device."
    500, 502, 503 -> "Server error. Please try again later."
    else -> message
}
```

---

## Offline Support

### Offline-First Architecture

The app follows an offline-first pattern:

1. **Read Operations**: Always from Room database (single source of truth)
2. **Write Operations**: Optimistic UI updates + background sync
3. **Network Connectivity**: Monitored via `NetworkMonitor`
4. **Sync Strategy**: Periodic WorkManager + pull-to-refresh

### Outbox Pattern

Failed API calls are queued in the `outbox` table for background sync:

```kotlin
@Entity(tableName = "outbox")
data class OutboxItem(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "entity_type")
    val entityType: EntityType,  // PROJECT, TASK, ISSUE, COMMENT

    @ColumnInfo(name = "operation")
    val operation: Operation,  // CREATE, UPDATE, DELETE

    val payload: String,  // JSON-serialized entity

    val status: OutboxStatus = OutboxStatus.PENDING,

    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis()
)
```

### Background Sync Worker

**File**: `service/sync/ModuleSyncWorker.kt`

```kotlin
class ModuleSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val outboxDao: OutboxDao,
    private val projectsApi: ProjectsApi,
    private val tasksApi: TasksApi,
    private val issuesApi: IssuesApi
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val pendingItems = outboxDao.getPendingItems()

        pendingItems.forEach { item ->
            val syncResult = syncItem(item)
            when (syncResult) {
                is SyncResult.Success -> outboxDao.delete(item)
                is SyncResult.Retry -> outboxDao.update(item.copy(retryCount = item.retryCount + 1))
                is SyncResult.Failed -> outboxDao.update(item.copy(status = OutboxStatus.FAILED))
            }
        }

        return Result.success()
    }

    private suspend fun syncItem(item: OutboxItem): SyncResult = when (item.entityType) {
        EntityType.PROJECT -> syncProject(item)
        EntityType.TASK -> syncTask(item)
        EntityType.ISSUE -> syncIssue(item)
        EntityType.COMMENT -> syncComment(item)
    }
}
```

### Conflict Resolution

**Strategy**: Server wins (server timestamp > local timestamp)

```kotlin
private suspend fun handleConflict(serverEntity: ProjectEntity, localEntity: ProjectEntity) {
    if (serverEntity.updatedAt > localEntity.updatedAt) {
        // Server wins: overwrite local data
        projectDao.update(serverEntity)
        showToast("Your changes to '${serverEntity.title}' were overwritten by a remote update")
    } else {
        // Local wins: retry sync
        // (Rare case - should not happen with proper sync)
    }
}
```

---

## Code Examples

### Complete Repository Implementation

```kotlin
class ProjectRepositoryImpl @Inject constructor(
    private val projectsApi: ProjectsApi,
    private val projectDao: ProjectDao,
    private val outboxDao: OutboxDao,
    private val networkMonitor: NetworkMonitor
) : ProjectRepository {

    override fun getProjectsByWorkspace(workspaceId: String): Flow<List<Project>> =
        projectDao.getByWorkspace(workspaceId)
            .map { entities -> entities.map { it.toDomain() } }

    override suspend fun createProject(request: CreateProjectRequest): ApiResult<Project> {
        return if (networkMonitor.isOnline.value) {
            // Online: Try API first
            safeApiCall { projectsApi.createProject(request) }
                .map { it.toDomain() }
                .onSuccess { project ->
                    projectDao.insert(project.toEntity())
                }
        } else {
            // Offline: Queue to outbox
            queueToOutbox(request, Operation.CREATE)
            ApiResult.Success(request.toDomain()) // Return optimistic result
        }
    }

    override suspend fun syncProjects(workspaceId: String) {
        val result = safeApiCall { projectsApi.getProjects(workspaceId) }
        when (result) {
            is ApiResult.Success -> {
                val entities = result.data.projects.map { it.toEntity() }
                projectDao.insertAll(entities)
            }
            is ApiResult.Error -> Log.e("ProjectRepo", "Sync failed: ${result.message}")
            is ApiResult.NetworkError -> Log.e("ProjectRepo", "Network error during sync")
        }
    }

    private suspend fun queueToOutbox(request: CreateProjectRequest, operation: Operation) {
        outboxDao.insert(OutboxItem(
            entityType = EntityType.PROJECT,
            operation = operation,
            payload = Json.encodeToString(CreateProjectRequest.serializer(), request)
        ))
    }
}
```

### ViewModel Usage

```kotlin
@HiltViewModel
class ProjectsViewModel @Inject constructor(
    private val repository: ProjectRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val workspaceId: String = savedStateHandle["workspaceId"]!!

    val projects: StateFlow<UiState<List<Project>>> = repository
        .getProjectsByWorkspace(workspaceId)
        .map<List<Project>, UiState<List<Project>>> { UiState.Success(it) }
        .catch { emit(UiState.Error(it.message ?: "Unknown error")) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UiState.Loading)

    fun createProject(title: String, description: String?) {
        viewModelScope.launch {
            val request = CreateProjectRequest(
                workspaceId = workspaceId,
                title = title,
                description = description
            )

            when (val result = repository.createProject(request)) {
                is ApiResult.Success -> {
                    _events.emit(ProjectEvent.ProjectCreated)
                }
                is ApiResult.Error -> {
                    _events.emit(ProjectEvent.Error(result.toUserMessage()))
                }
                is ApiResult.NetworkError -> {
                    _events.emit(ProjectEvent.OfflineQueued)
                }
            }
        }
    }
}
```

### Compose UI Integration

```kotlin
@Composable
fun ProjectsListScreen(viewModel: ProjectsViewModel = hiltViewModel()) {
    val projects by viewModel.projects.collectAsState()

    when (val state = projects) {
        is UiState.Loading -> {
            ProjectCardSkeleton()
        }
        is UiState.Success -> {
            LazyColumn {
                items(state.data) { project ->
                    ProjectCard(project = project)
                }
            }
        }
        is UiState.Error -> {
            ErrorState(
                message = state.message,
                onRetry = { viewModel.retryLoad() }
            )
        }
    }
}
```

---

## Testing

### Unit Testing with MockK

```kotlin
class ProjectRepositoryTest {
    @MockK lateinit var projectsApi: ProjectsApi
    @MockK lateinit var projectDao: ProjectDao
    @MockK lateinit var outboxDao: OutboxDao

    @Test
    fun `createProject saves to Room on API success`() = runTest {
        // Given
        val request = CreateProjectRequest(workspaceId = "ws-1", title = "Test")
        val response = ProjectResponse(id = "p-1", ...)
        coEvery { projectsApi.createProject(request) } returns Response.success(response)
        coEvery { projectDao.insert(any()) } returns Unit

        // When
        val result = repository.createProject(request)

        // Then
        assertTrue(result is ApiResult.Success)
        coVerify { projectDao.insert(any()) }
    }

    @Test
    fun `createProject queues to outbox on network error`() = runTest {
        // Given
        coEvery { projectsApi.createProject(any()) } throws IOException("Network error")
        coEvery { outboxDao.insert(any()) } returns 1L

        // When
        val result = repository.createProject(request)

        // Then
        assertTrue(result is ApiResult.NetworkError)
        coVerify { outboxDao.insert(match { it.operation == Operation.CREATE }) }
    }
}
```

---

## Best Practices

### 1. Always Use safeApiCall Wrapper
Ensures consistent error handling across all API calls.

### 2. Map API Models to Domain Models
Decouple API contracts from app logic.

### 3. Handle Offline Gracefully
Queue write operations, show cached data for reads.

### 4. Use Flow for Read Operations
Real-time updates from Room database.

### 5. Optimistic UI Updates
Update UI immediately, rollback on API failure.

### 6. Log All API Errors
Use `Log.e()` with consistent tags for debugging.

### 7. Validate Input Before API Calls
Reduce unnecessary network requests.

---

## Related Documentation

- [Database Schema](./database-schema.md) - Room entities and relationships
- [Offline Sync](./features/offline-sync.md) - Outbox pattern and WorkManager
- [Authentication](./features/authentication.md) - JWT token management
- [Testing Guide](./testing-guide.md) - API testing strategies

---

**Last Updated**: October 15, 2025
**Maintained By**: Android Development Team
