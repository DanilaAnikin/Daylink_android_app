# Android Architecture Guide

## Table of Contents
1. [Overview](#overview)
2. [Architectural Patterns](#architectural-patterns)
3. [Layer Architecture](#layer-architecture)
4. [Dependency Injection](#dependency-injection)
5. [Offline-First Design](#offline-first-design)
6. [Reactive Programming](#reactive-programming)
7. [Module System](#module-system)
8. [Code Examples](#code-examples)

## Overview

The Daylink Android app follows **Clean Architecture** principles with a clear separation of concerns across three main layers: **Data**, **Domain**, and **UI (Presentation)**. The app uses the **MVVM (Model-View-ViewModel)** pattern for UI layer architecture and the **Repository pattern** for data access abstraction.

### Key Architectural Principles

1. **Separation of Concerns** - Each layer has a single, well-defined responsibility
2. **Dependency Inversion** - High-level modules depend on abstractions, not concrete implementations
3. **Testability** - All components are designed for easy unit and integration testing
4. **Offline-First** - Local data is the single source of truth, with server sync in the background
5. **Reactive** - UI updates automatically in response to data changes using Kotlin Flow
6. **Modular** - Features are organized as pluggable modules with clear boundaries

### Technology Stack

- **Language**: Kotlin 1.9+
- **UI Framework**: Jetpack Compose with Material3
- **Dependency Injection**: Hilt (Dagger)
- **Database**: Room with SQLite
- **Networking**: Retrofit + OkHttp, WebSocket
- **Asynchronous**: Coroutines + Flow
- **Architecture Components**: ViewModel, LiveData, WorkManager
- **Build System**: Gradle 8.7, Kotlin DSL

## Architectural Patterns

### MVVM (Model-View-ViewModel)

The app uses MVVM pattern for the UI layer, providing clear separation between UI logic and business logic:

```
┌─────────────┐
│    View     │ (Jetpack Compose)
│  (Screen)   │
└──────┬──────┘
       │ observes StateFlow
       │
┌──────▼──────────┐
│   ViewModel     │ (@HiltViewModel)
│                 │ - StateFlow<UiState>
│                 │ - User actions
└──────┬──────────┘
       │ calls
       │
┌──────▼──────────┐
│   Repository    │ (Interface)
│                 │ - Flow<Data>
│                 │ - suspend functions
└──────┬──────────┘
       │
┌──────▼──────────┐
│  Data Sources   │ (Room + Retrofit)
│  (Local/Remote) │
└─────────────────┘
```

**Key Characteristics:**

- **View (Composable)** - Displays UI and handles user input, subscribes to ViewModel state
- **ViewModel** - Manages UI state, processes user actions, coordinates with repositories
- **Model (Repository)** - Provides data to ViewModel, abstracts data sources

### Repository Pattern

Repositories serve as the single source of truth for data, coordinating between local (Room) and remote (Retrofit) data sources:

```kotlin
interface ProjectRepository {
    // Returns Flow for reactive updates from Room
    fun getProjectsByWorkspace(workspaceId: String): Flow<List<Project>>

    // Suspend function for one-time operations
    suspend fun createProject(request: CreateProjectRequest): ApiResult<Project>

    // Sync pulls latest data from server
    suspend fun syncProjects(workspaceId: String): ApiResult<Unit>
}
```

**Repository Responsibilities:**

1. **Data Coordination** - Decides whether to fetch from cache or network
2. **Offline Support** - Queues operations when offline, syncs when online
3. **Cache Management** - Updates Room database with server responses
4. **Conflict Resolution** - Resolves conflicts between local and server data (server wins)
5. **Error Handling** - Converts exceptions to `ApiResult<T>` for consistent error handling

### Clean Architecture Layers

The app follows Uncle Bob's Clean Architecture with three distinct layers:

```
┌─────────────────────────────────────────┐
│         UI Layer (Presentation)         │
│  • Screens (Composables)                │
│  • ViewModels (@HiltViewModel)          │
│  • UI Components                        │
│  • Theme & Design System                │
└─────────────┬───────────────────────────┘
              │
┌─────────────▼───────────────────────────┐
│        Domain Layer (Business)          │
│  • Domain Models (Project, Task, etc.)  │
│  • Use Cases (optional)                 │
│  • Business Rules                       │
└─────────────┬───────────────────────────┘
              │
┌─────────────▼───────────────────────────┐
│          Data Layer                     │
│  • Repositories (interfaces + impl)     │
│  • Data Sources (Room, Retrofit)        │
│  • Database (Entities, DAOs)            │
│  • Network (API services)               │
└─────────────────────────────────────────┘
```

**Dependencies Flow Inward:**
- UI layer depends on Domain and Data
- Domain layer is independent (pure business logic)
- Data layer implements Domain interfaces

## Layer Architecture

### UI Layer (Presentation)

Located in `ui/` package, responsible for displaying data and handling user interactions.

#### Components

**1. Screens (Composables)**
```kotlin
@Composable
fun ProjectsScreen(
    viewModel: ProjectsViewModel = hiltViewModel(),
    workspaceId: String
) {
    val uiState by viewModel.uiState.collectAsState()

    when (uiState) {
        is UiState.Loading -> LoadingIndicator()
        is UiState.Success -> ProjectList(uiState.data)
        is UiState.Error -> ErrorMessage(uiState.message)
    }
}
```

**2. ViewModels**
```kotlin
@HiltViewModel
class ProjectsViewModel @Inject constructor(
    private val projectRepository: ProjectRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<List<Project>>>(UiState.Loading)
    val uiState: StateFlow<UiState<List<Project>>> = _uiState.asStateFlow()

    fun loadProjects(workspaceId: String) {
        viewModelScope.launch {
            projectRepository.getProjectsByWorkspace(workspaceId)
                .catch { e -> _uiState.value = UiState.Error(e.message) }
                .collect { projects -> _uiState.value = UiState.Success(projects) }
        }
    }
}
```

**ViewModel Characteristics:**
- Annotated with `@HiltViewModel` for Hilt injection
- Uses `StateFlow` for reactive UI state
- Manages coroutines via `viewModelScope`
- No Android framework dependencies (easily testable)
- Survives configuration changes (screen rotation)

**3. UI Components**

Reusable Composable components organized by feature:

```
ui/components/
├── common/          # Shared across features
│   ├── LoadingIndicator.kt
│   ├── ErrorMessage.kt
│   └── EmptyState.kt
├── project/         # Project-specific
│   ├── ProjectCard.kt
│   ├── ProjectList.kt
│   └── ProjectDetailHeader.kt
└── chat/            # Chat-specific
    ├── MessageBubble.kt
    ├── UnreadBadge.kt
    └── MentionAutocomplete.kt
```

**4. Design System**

Material3-based design system with shadcn/ui inspiration:

```kotlin
// Theme configuration
@Composable
fun VoiceAssistantTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
```

### Domain Layer

Contains business logic and domain models independent of frameworks.

#### Domain Models

Pure Kotlin data classes representing business entities:

```kotlin
data class Project(
    val id: String,
    val workspaceId: String,
    val name: String,
    val description: String?,
    val status: ProjectStatus,
    val priority: Priority,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val createdBy: String
)

enum class ProjectStatus {
    PLANNING,
    ACTIVE,
    ON_HOLD,
    COMPLETED,
    ARCHIVED
}

enum class Priority {
    LOW,
    MEDIUM,
    HIGH,
    CRITICAL
}
```

**Domain Model Characteristics:**
- No Android dependencies (pure Kotlin)
- Immutable (val properties)
- Rich with business logic methods
- Mapped from/to database entities and network DTOs

### Data Layer

Manages data operations, combining local (Room) and remote (Retrofit) sources.

#### Structure

```
data/
├── local/              # Local data sources
│   ├── entities/      # Room entities
│   ├── dao/           # Data Access Objects
│   └── database/      # Database, Converters, Migrations
├── remote/            # Remote data sources
│   ├── api/           # Retrofit API services
│   └── models/        # API request/response DTOs
└── repository/        # Repository implementations
    ├── ProjectRepositoryImpl.kt
    ├── IssueRepositoryImpl.kt
    └── TaskRepositoryImpl.kt
```

#### Room Database

**Entities:**

```kotlin
@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "workspace_id") val workspaceId: String,
    val name: String,
    val description: String?,
    val status: String,  // Stored as String, converted to enum
    val priority: String,
    @ColumnInfo(name = "start_date") val startDate: Long?,
    @ColumnInfo(name = "end_date") val endDate: Long?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "created_by") val createdBy: String,
    @ColumnInfo(name = "is_synced") val isSynced: Boolean = false,
    @ColumnInfo(name = "server_updated_at") val serverUpdatedAt: Long?
)
```

**DAOs (Data Access Objects):**

```kotlin
@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE workspace_id = :workspaceId ORDER BY created_at DESC")
    fun observeProjectsByWorkspace(workspaceId: String): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    fun observeProjectById(projectId: String): Flow<ProjectEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity)

    @Update
    suspend fun updateProject(project: ProjectEntity)

    @Delete
    suspend fun deleteProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :projectId")
    suspend fun deleteProjectById(projectId: String)
}
```

**Database:**

```kotlin
@Database(
    entities = [
        ProjectEntity::class,
        TaskEntity::class,
        IssueEntity::class,
        CommentEntity::class,
        OutboxItem::class
    ],
    version = 12,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun projectDao(): ProjectDao
    abstract fun taskDao(): TaskDao
    abstract fun issueDao(): IssueDao
    abstract fun commentDao(): CommentDao
    abstract fun outboxDao(): OutboxDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "voice_assistant_database"
                )
                .addMigrations(*Migrations.ALL)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
```

#### Retrofit Networking

**API Service Interfaces:**

```kotlin
interface ProjectApiService {
    @GET("api/v1/workspaces/{workspaceId}/projects")
    suspend fun getProjects(
        @Path("workspaceId") workspaceId: String
    ): Response<List<ProjectDto>>

    @POST("api/v1/projects")
    suspend fun createProject(
        @Body request: CreateProjectRequest
    ): Response<ProjectDto>

    @PUT("api/v1/projects/{projectId}")
    suspend fun updateProject(
        @Path("projectId") projectId: String,
        @Body request: UpdateProjectRequest
    ): Response<ProjectDto>

    @DELETE("api/v1/projects/{projectId}")
    suspend fun deleteProject(
        @Path("projectId") projectId: String
    ): Response<Unit>
}
```

**API Request/Response Models:**

```kotlin
data class CreateProjectRequest(
    val workspaceId: String,
    val name: String,
    val description: String?,
    val status: String,
    val priority: String,
    val startDate: String?,
    val endDate: String?
)

data class ProjectDto(
    val id: String,
    val workspace_id: String,
    val name: String,
    val description: String?,
    val status: String,
    val priority: String,
    val start_date: String?,
    val end_date: String?,
    val created_at: String,
    val updated_at: String,
    val created_by: String
)
```

#### Repository Implementation

Repositories coordinate local and remote data sources:

```kotlin
class ProjectRepositoryImpl @Inject constructor(
    private val projectDao: ProjectDao,
    private val projectApi: ProjectApiService,
    private val outboxDao: OutboxDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ProjectRepository {

    override fun getProjectsByWorkspace(workspaceId: String): Flow<List<Project>> {
        return projectDao.observeProjectsByWorkspace(workspaceId)
            .map { entities -> entities.map { it.toDomainModel() } }
            .flowOn(ioDispatcher)
    }

    override suspend fun createProject(request: CreateProjectRequest): ApiResult<Project> {
        return withContext(ioDispatcher) {
            try {
                val response = projectApi.createProject(request)
                if (response.isSuccessful && response.body() != null) {
                    val projectDto = response.body()!!
                    val entity = projectDto.toEntity()
                    projectDao.insertProject(entity.copy(isSynced = true))
                    ApiResult.Success(entity.toDomainModel())
                } else {
                    // Queue to outbox for later sync
                    val outboxItem = OutboxItem(
                        id = UUID.randomUUID().toString(),
                        operation = "CREATE_PROJECT",
                        entityType = "PROJECT",
                        payload = Gson().toJson(request),
                        createdAt = System.currentTimeMillis()
                    )
                    outboxDao.insert(outboxItem)
                    ApiResult.Error("Failed to create project, queued for sync")
                }
            } catch (e: Exception) {
                ApiResult.Error(e.message ?: "Network error")
            }
        }
    }

    override suspend fun syncProjects(workspaceId: String): ApiResult<Unit> {
        return withContext(ioDispatcher) {
            try {
                val response = projectApi.getProjects(workspaceId)
                if (response.isSuccessful && response.body() != null) {
                    val projects = response.body()!!.map { it.toEntity().copy(isSynced = true) }
                    // Replace local projects with server data
                    projectDao.deleteProjectsByWorkspace(workspaceId)
                    projects.forEach { projectDao.insertProject(it) }
                    ApiResult.Success(Unit)
                } else {
                    ApiResult.Error("Sync failed: ${response.code()}")
                }
            } catch (e: Exception) {
                ApiResult.Error(e.message ?: "Network error during sync")
            }
        }
    }
}
```

## Dependency Injection

The app uses **Hilt** (Dagger wrapper) for dependency injection, providing compile-time safety and automatic lifecycle management.

### Hilt Modules

#### AppModule

Provides app-wide singleton dependencies:

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.get(context)
    }

    @Provides
    @Singleton
    fun provideApplicationScope(): CoroutineScope {
        return CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @Provides
    @Singleton
    fun provideGson(): Gson = Gson()
}
```

#### NetworkModule

Provides network dependencies with dynamic base URL:

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        dynamicBaseUrlInterceptor: DynamicBaseUrlInterceptor
    ): OkHttpClient {
        return OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(dynamicBaseUrlInterceptor)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient): Retrofit {
        return Retrofit.Builder()
            .baseUrl("http://placeholder.com/") // Replaced by interceptor
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideProjectApiService(retrofit: Retrofit): ProjectApiService {
        return retrofit.create(ProjectApiService::class.java)
    }
}
```

#### DatabaseModule

Provides database and DAO dependencies:

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    fun provideProjectDao(database: AppDatabase): ProjectDao {
        return database.projectDao()
    }

    @Provides
    fun provideTaskDao(database: AppDatabase): TaskDao {
        return database.taskDao()
    }

    @Provides
    fun provideIssueDao(database: AppDatabase): IssueDao {
        return database.issueDao()
    }
}
```

#### RepositoryModule

Binds repository interfaces to implementations:

```kotlin
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindProjectRepository(
        impl: ProjectRepositoryImpl
    ): ProjectRepository

    @Binds
    @Singleton
    abstract fun bindTaskRepository(
        impl: TaskRepositoryImpl
    ): TaskRepository

    @Binds
    @Singleton
    abstract fun bindIssueRepository(
        impl: IssueRepositoryImpl
    ): IssueRepository
}
```

### Injection Points

**ViewModels:**

```kotlin
@HiltViewModel
class ProjectsViewModel @Inject constructor(
    private val projectRepository: ProjectRepository
) : ViewModel() {
    // ViewModel implementation
}
```

**Activities:**

```kotlin
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var tokenStorage: SecureTokenStorage
    @Inject lateinit var authRepository: AuthRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Use injected dependencies
    }
}
```

**Composables:**

```kotlin
@Composable
fun ProjectsScreen(
    viewModel: ProjectsViewModel = hiltViewModel()
) {
    // ViewModel injected automatically
}
```

## Offline-First Design

The app is designed to work offline-first, with local data as the single source of truth.

### Principles

1. **Local First** - Read from Room database, display immediately
2. **Async Sync** - Sync with server in background (WorkManager)
3. **Optimistic Updates** - Apply changes locally, sync to server later
4. **Outbox Pattern** - Queue failed operations for retry
5. **Conflict Resolution** - Server wins on conflicts (last-write-wins)

### Data Flow

```
┌──────────────┐
│  User Action │
└──────┬───────┘
       │
       ▼
┌──────────────────────┐
│ Update Room Database │ (Optimistic)
└──────┬───────────────┘
       │
       ▼
┌──────────────────┐    Success     ┌────────────────┐
│  Try API Call    │ ─────────────► │  Mark Synced   │
└──────┬───────────┘                └────────────────┘
       │
       │ Failure
       ▼
┌──────────────────┐
│ Add to Outbox    │
└──────┬───────────┘
       │
       ▼
┌──────────────────────┐
│  ModuleSyncWorker    │ (Every 15 min)
│  Retries Outbox      │
└──────────────────────┘
```

### Sync Strategies

**Periodic Sync (WorkManager):**

```kotlin
class ModuleSyncWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            // Process outbox items
            val outboxItems = outboxDao.getAll()
            for (item in outboxItems) {
                when (item.operation) {
                    "CREATE_PROJECT" -> retryCreateProject(item)
                    "UPDATE_PROJECT" -> retryUpdateProject(item)
                    "DELETE_PROJECT" -> retryDeleteProject(item)
                }
            }

            // Sync latest data
            projectRepository.syncProjects(workspaceId)
            taskRepository.syncTasks(workspaceId)
            issueRepository.syncIssues(workspaceId)

            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
```

**Scheduling Sync:**

```kotlin
val syncWorkRequest = PeriodicWorkRequestBuilder<ModuleSyncWorker>(
    repeatInterval = 15,
    repeatIntervalTimeUnit = TimeUnit.MINUTES
)
.setConstraints(
    Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()
)
.build()

WorkManager.getInstance(context).enqueueUniquePeriodicWork(
    "module_sync",
    ExistingPeriodicWorkPolicy.KEEP,
    syncWorkRequest
)
```

### Outbox Pattern

Failed operations are queued for later retry:

```kotlin
@Entity(tableName = "outbox")
data class OutboxItem(
    @PrimaryKey val id: String,
    val operation: String,  // CREATE_PROJECT, UPDATE_TASK, etc.
    val entityType: String, // PROJECT, TASK, ISSUE
    val entityId: String?,  // For updates/deletes
    val payload: String,    // JSON of request
    val createdAt: Long,
    val retryCount: Int = 0,
    val lastRetryAt: Long? = null
)

@Dao
interface OutboxDao {
    @Query("SELECT * FROM outbox ORDER BY created_at ASC")
    suspend fun getAll(): List<OutboxItem>

    @Insert
    suspend fun insert(item: OutboxItem)

    @Delete
    suspend fun delete(item: OutboxItem)

    @Query("UPDATE outbox SET retry_count = retry_count + 1, last_retry_at = :timestamp WHERE id = :id")
    suspend fun incrementRetry(id: String, timestamp: Long)
}
```

## Reactive Programming

The app uses Kotlin Flow for reactive, asynchronous data streams.

### Flow in Repository

```kotlin
override fun getProjectsByWorkspace(workspaceId: String): Flow<List<Project>> {
    return projectDao.observeProjectsByWorkspace(workspaceId)
        .map { entities -> entities.map { it.toDomainModel() } }
        .flowOn(Dispatchers.IO)
}
```

### StateFlow in ViewModel

```kotlin
private val _uiState = MutableStateFlow<UiState<List<Project>>>(UiState.Loading)
val uiState: StateFlow<UiState<List<Project>>> = _uiState.asStateFlow()

fun loadProjects(workspaceId: String) {
    viewModelScope.launch {
        projectRepository.getProjectsByWorkspace(workspaceId)
            .catch { e -> _uiState.value = UiState.Error(e.message) }
            .collect { projects -> _uiState.value = UiState.Success(projects) }
    }
}
```

### Collecting in Composable

```kotlin
@Composable
fun ProjectsScreen(viewModel: ProjectsViewModel) {
    val uiState by viewModel.uiState.collectAsState()

    when (uiState) {
        is UiState.Loading -> LoadingIndicator()
        is UiState.Success -> ProjectList(uiState.data)
        is UiState.Error -> ErrorMessage(uiState.message)
    }
}
```

### UiState Sealed Class

```kotlin
sealed class UiState<out T> {
    object Loading : UiState<Nothing>()
    data class Success<T>(val data: T) : UiState<T>()
    data class Error(val message: String) : UiState<Nothing>()
}
```

## Module System

The app implements a plugin-based module system for extensibility.

### Module Interface

```kotlin
interface Module {
    val id: String
    val name: String
    val icon: ImageVector
    val route: String

    fun isEnabled(workspaceId: String): Boolean
    fun getNavigation(): @Composable () -> Unit
}
```

### Module Registry

```kotlin
@Singleton
class ModuleRegistry @Inject constructor(
    private val modules: Set<@JvmSuppressWildcards Module>
) {
    fun getEnabledModules(workspaceId: String): List<Module> {
        return modules.filter { it.isEnabled(workspaceId) }
    }

    fun getModuleById(id: String): Module? {
        return modules.find { it.id == id }
    }
}
```

### Module Implementation

```kotlin
@Singleton
class ProjectsModule @Inject constructor(
    private val settingsRepository: SettingsRepository
) : Module {
    override val id = "projects"
    override val name = "Projects"
    override val icon = Icons.Default.Folder
    override val route = "projects"

    override fun isEnabled(workspaceId: String): Boolean {
        return settingsRepository.isModuleEnabled(workspaceId, id)
    }

    override fun getNavigation(): @Composable () -> Unit = {
        ProjectsNavGraph()
    }
}
```

### Hilt Multibinding

```kotlin
@Module
@InstallIn(SingletonComponent::class)
abstract class ModulesModule {

    @Binds
    @IntoSet
    abstract fun bindProjectsModule(module: ProjectsModule): Module

    @Binds
    @IntoSet
    abstract fun bindIssuesModule(module: IssuesModule): Module
}
```

## Code Examples

### Complete Feature Implementation

Here's a complete example showing all architectural layers for the Projects feature:

**1. Domain Model:**

```kotlin
package com.daylink.app.domain.models

data class Project(
    val id: String,
    val workspaceId: String,
    val name: String,
    val description: String?,
    val status: ProjectStatus,
    val priority: Priority,
    val createdAt: Instant,
    val updatedAt: Instant
)
```

**2. Database Entity:**

```kotlin
package com.daylink.app.data.local.entities

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "workspace_id") val workspaceId: String,
    val name: String,
    val description: String?,
    val status: String,
    val priority: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "is_synced") val isSynced: Boolean = false
)

fun ProjectEntity.toDomainModel() = Project(
    id = id,
    workspaceId = workspaceId,
    name = name,
    description = description,
    status = ProjectStatus.valueOf(status),
    priority = Priority.valueOf(priority),
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt)
)
```

**3. DAO:**

```kotlin
package com.daylink.app.data.local.dao

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE workspace_id = :workspaceId")
    fun observeProjectsByWorkspace(workspaceId: String): Flow<List<ProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProject(project: ProjectEntity)
}
```

**4. API Service:**

```kotlin
package com.daylink.app.data.remote.api

interface ProjectApiService {
    @GET("api/v1/workspaces/{workspaceId}/projects")
    suspend fun getProjects(
        @Path("workspaceId") workspaceId: String
    ): Response<List<ProjectDto>>
}
```

**5. Repository:**

```kotlin
package com.daylink.app.data.repository

class ProjectRepositoryImpl @Inject constructor(
    private val projectDao: ProjectDao,
    private val projectApi: ProjectApiService
) : ProjectRepository {

    override fun getProjectsByWorkspace(workspaceId: String): Flow<List<Project>> {
        return projectDao.observeProjectsByWorkspace(workspaceId)
            .map { it.map { entity -> entity.toDomainModel() } }
    }
}
```

**6. ViewModel:**

```kotlin
package com.daylink.app.ui.viewmodels

@HiltViewModel
class ProjectsViewModel @Inject constructor(
    private val projectRepository: ProjectRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<List<Project>>>(UiState.Loading)
    val uiState = _uiState.asStateFlow()

    fun loadProjects(workspaceId: String) {
        viewModelScope.launch {
            projectRepository.getProjectsByWorkspace(workspaceId)
                .collect { _uiState.value = UiState.Success(it) }
        }
    }
}
```

**7. Screen:**

```kotlin
package com.daylink.app.ui.screens.projects

@Composable
fun ProjectsScreen(
    viewModel: ProjectsViewModel = hiltViewModel(),
    workspaceId: String
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(workspaceId) {
        viewModel.loadProjects(workspaceId)
    }

    when (val state = uiState) {
        is UiState.Loading -> LoadingIndicator()
        is UiState.Success -> ProjectList(projects = state.data)
        is UiState.Error -> ErrorMessage(message = state.message)
    }
}
```

## Summary

The Daylink Android app architecture provides:

1. **Clear Separation** - Three distinct layers (UI, Domain, Data)
2. **Testability** - All components easily mockable and testable
3. **Offline-First** - Works seamlessly offline with background sync
4. **Reactive** - Automatic UI updates via Kotlin Flow
5. **Modular** - Pluggable modules for extensibility
6. **Type-Safe DI** - Compile-time dependency injection with Hilt
7. **Modern Kotlin** - Coroutines, Flow, sealed classes, data classes
8. **Material3 UI** - Jetpack Compose with modern design system

This architecture ensures the app is maintainable, scalable, and follows Android best practices.
