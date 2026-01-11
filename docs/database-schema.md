# Database Schema Documentation

**Author**: Android Development Team
**Last Updated**: October 15, 2025
**Database Version**: 13
**ORM**: Room Persistence Library 2.6+

## Overview

The Android Daylink app uses Room (Android's official SQLite ORM) for local data persistence with offline-first architecture. The database supports multiple modules: legacy chat features, native collaboration (DMs/workspaces), and the new Projects & Issues modules (Feature 017).

**Key Characteristics**:
- **Database Name**: `voice_assistant.db`
- **Current Version**: 13
- **Migration Strategy**: Sequential migrations (1→2→...→13)
- **Fallback**: Destructive migration (clears data if migration fails)
- **Schema Export**: Enabled (`app/schemas/` directory)

---

## Table of Contents

1. [Entity Overview](#entity-overview)
2. [Projects Module](#projects-module)
3. [Issues Module](#issues-module)
4. [Chat & Collaboration Module](#chat--collaboration-module)
5. [Foreign Keys & Relationships](#foreign-keys--relationships)
6. [Indexes & Performance](#indexes--performance)
7. [Migration History](#migration-history)
8. [Type Converters](#type-converters)
9. [Best Practices](#best-practices)

---

## Entity Overview

### Database Entities Summary

| Module | Entity | Purpose | Version Added |
|--------|--------|---------|---------------|
| **Projects** | `ProjectEntity` | Project metadata | v11 |
| **Projects** | `TaskEntity` | Tasks within projects | v11 |
| **Projects** | `TaskDependency` | Task dependencies | v13 |
| **Projects** | `OutboxItem` | Offline sync queue | v12 |
| **Issues** | `IssueEntity` | Bug reports, support requests | v12 |
| **Issues** | `CommentEntity` | Comments on issues | v12 |
| **Chat** | `ChatMessage` (new) | Real-time messages | v8 |
| **Chat** | `DirectConversation` | 1-on-1 chats | v8 |
| **Chat** | `WorkspaceConversation` | Group chats | v8 |
| **Chat** | `WorkspaceMembership` | Workspace members | v8 |
| **Chat** | `MessageMention` | @mentions in messages | v8 |
| **Chat** | `UnreadStatus` | Unread message tracking | v8 |
| **Chat** | `OutboxMessage` | Message sync queue | v8 |
| **Chat** | `User` (new) | Cached user profiles | v8 |
| **Legacy** | `Message` | Old chat messages | v1 |
| **Legacy** | `ChatMessage` (old) | Chat history | v3 |
| **Legacy** | `User` (old) | Old user entity | v2 |
| **Legacy** | `UsageStatistics` | App usage tracking | v5 |
| **Legacy** | `Chat` | Chat metadata | v6 |

---

## Projects Module

### ProjectEntity

**Table**: `projects`
**Purpose**: Stores project metadata with offline-first caching
**Added**: Version 11 (MIGRATION_10_11)

#### Schema

```sql
CREATE TABLE IF NOT EXISTS `projects` (
  `id` TEXT NOT NULL PRIMARY KEY,              -- UUID from server
  `workspace_id` TEXT NOT NULL,                -- Foreign key to workspace_conversations
  `title` TEXT NOT NULL,                       -- Project name (max 255 chars)
  `description` TEXT,                          -- Markdown-supported description
  `status` TEXT NOT NULL,                      -- ACTIVE | ON_HOLD | COMPLETED | ARCHIVED
  `priority` TEXT NOT NULL,                    -- HIGH | MEDIUM | LOW
  `progress` INTEGER NOT NULL,                 -- 0-100, calculated from tasks
  `created_by_user_id` TEXT NOT NULL,          -- UUID of creator
  `created_at` INTEGER NOT NULL,               -- Unix timestamp (milliseconds)
  `updated_at` INTEGER NOT NULL,               -- Unix timestamp (milliseconds)
  `last_synced_at` INTEGER,                    -- Unix timestamp, null if never synced (T153)
  FOREIGN KEY(`workspace_id`) REFERENCES `workspace_conversations`(`id`) ON DELETE CASCADE
);
```

#### Indexes

```sql
CREATE INDEX `index_projects_workspace_id` ON `projects` (`workspace_id`);
CREATE INDEX `index_projects_status` ON `projects` (`status`);
CREATE INDEX `index_projects_priority` ON `projects` (`priority`);
CREATE INDEX `index_projects_updated_at` ON `projects` (`updated_at`);
```

#### Kotlin Entity

```kotlin
@Entity(
    tableName = "projects",
    foreignKeys = [ForeignKey(
        entity = WorkspaceConversation::class,
        parentColumns = ["id"],
        childColumns = ["workspace_id"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [
        Index("workspace_id"),
        Index("status"),
        Index("priority"),
        Index("updated_at")
    ]
)
data class ProjectEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "workspace_id") val workspaceId: String,
    val title: String,
    val description: String?,
    @ColumnInfo(name = "status") val status: ProjectStatus,
    @ColumnInfo(name = "priority") val priority: Priority,
    val progress: Int,
    @ColumnInfo(name = "created_by_user_id") val createdByUserId: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long? = null
)
```

#### Enum Types

```kotlin
enum class ProjectStatus {
    ACTIVE,      // Project currently in progress
    ON_HOLD,     // Temporarily paused
    COMPLETED,   // All tasks done
    ARCHIVED     // Archived for historical reference
}

enum class Priority {
    HIGH,        // Urgent, high priority
    MEDIUM,      // Normal priority
    LOW          // Low priority, can wait
}
```

---

### TaskEntity

**Table**: `tasks`
**Purpose**: Tasks within projects, supporting subtask hierarchy (max 3 levels)
**Added**: Version 11 (MIGRATION_10_11)

#### Schema

```sql
CREATE TABLE IF NOT EXISTS `tasks` (
  `id` TEXT NOT NULL PRIMARY KEY,
  `project_id` TEXT NOT NULL,
  `parent_task_id` TEXT,                       -- Nullable: root task or subtask
  `title` TEXT NOT NULL,
  `description` TEXT,
  `status` TEXT NOT NULL,                      -- TODO | IN_PROGRESS | DONE | ARCHIVED
  `priority` TEXT NOT NULL,
  `assignee_id` TEXT,                          -- Nullable: unassigned task
  `due_date` INTEGER,                          -- Unix timestamp, nullable
  `estimated_hours` REAL,                      -- Decimal hours (e.g., 2.5)
  `sort_order` INTEGER NOT NULL,               -- Drag-drop reordering
  `created_at` INTEGER NOT NULL,
  `updated_at` INTEGER NOT NULL,
  `last_synced_at` INTEGER,                    -- T153
  FOREIGN KEY(`project_id`) REFERENCES `projects`(`id`) ON DELETE CASCADE,
  FOREIGN KEY(`parent_task_id`) REFERENCES `tasks`(`id`) ON DELETE SET NULL
);
```

#### Indexes

```sql
CREATE INDEX `index_tasks_project_id` ON `tasks` (`project_id`);
CREATE INDEX `index_tasks_parent_task_id` ON `tasks` (`parent_task_id`);
CREATE INDEX `index_tasks_assignee_id` ON `tasks` (`assignee_id`);
CREATE INDEX `index_tasks_status` ON `tasks` (`status`);
CREATE INDEX `index_tasks_sort_order` ON `tasks` (`sort_order`);
CREATE INDEX `index_tasks_due_date` ON `tasks` (`due_date`);
```

#### Business Rules

- **Subtask Depth**: Maximum 3 levels (parent → subtask → sub-subtask)
- **Circular Dependencies**: Prevented by client-side validation before insertion
- **Progress Calculation**: `(DONE tasks / total tasks) * 100`
- **Orphan Handling**: When parent task deleted, subtasks become orphans (`parent_task_id` = NULL)

#### Kotlin Entity

```kotlin
@Entity(
    tableName = "tasks",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["parent_task_id"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [/* ... */]
)
data class TaskEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "project_id") val projectId: String,
    @ColumnInfo(name = "parent_task_id") val parentTaskId: String?,
    val title: String,
    val description: String?,
    @ColumnInfo(name = "status") val status: TaskStatus,
    @ColumnInfo(name = "priority") val priority: Priority,
    @ColumnInfo(name = "assignee_id") val assigneeId: String?,
    @ColumnInfo(name = "due_date") val dueDate: Long?,
    @ColumnInfo(name = "estimated_hours") val estimatedHours: Float?,
    @ColumnInfo(name = "sort_order") val sortOrder: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "last_synced_at") val lastSyncedAt: Long? = null
)
```

---

### TaskDependency

**Table**: `task_dependencies`
**Purpose**: Junction table for task dependencies ("Task A blocks Task B")
**Added**: Version 13 (MIGRATION_12_13)

#### Schema

```sql
CREATE TABLE IF NOT EXISTS `task_dependencies` (
  `id` TEXT NOT NULL PRIMARY KEY,
  `task_id` TEXT NOT NULL,                     -- Task that is blocked
  `depends_on_task_id` TEXT NOT NULL,          -- Task that blocks (must be completed first)
  `created_at` INTEGER NOT NULL,
  `reason` TEXT,                               -- Optional: why dependency exists
  FOREIGN KEY(`task_id`) REFERENCES `tasks`(`id`) ON DELETE CASCADE,
  FOREIGN KEY(`depends_on_task_id`) REFERENCES `tasks`(`id`) ON DELETE CASCADE
);

CREATE INDEX `index_task_dependencies_task_id` ON `task_dependencies` (`task_id`);
CREATE INDEX `index_task_dependencies_depends_on_task_id` ON `task_dependencies` (`depends_on_task_id`);
CREATE UNIQUE INDEX `index_task_dependencies_task_id_depends_on_task_id`
  ON `task_dependencies` (`task_id`, `depends_on_task_id`);
```

#### Validation Rules

- **Circular Dependencies**: Prevented by breadth-first search (BFS) before insertion
- **Self-Dependencies**: Not allowed (`task_id` ≠ `depends_on_task_id`)
- **Duplicate Dependencies**: Prevented by unique index on `(task_id, depends_on_task_id)`

#### Example Usage

```sql
-- Task B depends on Task A (A must be completed before B can start)
INSERT INTO task_dependencies (id, task_id, depends_on_task_id, created_at, reason)
VALUES ('dep-uuid', 'task-B-uuid', 'task-A-uuid', 1697462400000, 'API must be ready before UI work');
```

---

## Issues Module

### IssueEntity

**Table**: `issues`
**Purpose**: Bug reports, support requests, and change requests with triage workflow
**Added**: Version 12 (MIGRATION_11_12)

#### Schema

```sql
CREATE TABLE IF NOT EXISTS `issues` (
  `id` TEXT NOT NULL PRIMARY KEY,
  `workspace_id` TEXT NOT NULL,
  `title` TEXT NOT NULL,
  `description` TEXT,
  `status` TEXT NOT NULL,                      -- NEW | TRIAGED | ASSIGNED | RESOLVED | CLOSED
  `severity` TEXT NOT NULL,                    -- CRITICAL | HIGH | MEDIUM | LOW
  `impact` TEXT,                               -- HIGH | MEDIUM | LOW
  `queue` TEXT NOT NULL,                       -- BUGS | SUPPORT_REQUESTS | CHANGE_REQUESTS
  `assignee_id` TEXT,                          -- Nullable: unassigned
  `created_by_user_id` TEXT NOT NULL,
  `task_id` TEXT,                              -- Nullable: link to converted task
  `created_at` INTEGER NOT NULL,
  `updated_at` INTEGER NOT NULL,
  `last_synced_at` INTEGER,                    -- T153
  FOREIGN KEY(`workspace_id`) REFERENCES `workspace_conversations`(`id`) ON DELETE CASCADE
);
```

#### Indexes

```sql
CREATE INDEX `index_issues_workspace_id` ON `issues` (`workspace_id`);
CREATE INDEX `index_issues_status` ON `issues` (`status`);
CREATE INDEX `index_issues_severity` ON `issues` (`severity`);
CREATE INDEX `index_issues_impact` ON `issues` (`impact`);
CREATE INDEX `index_issues_queue` ON `issues` (`queue`);
CREATE INDEX `index_issues_assignee_id` ON `issues` (`assignee_id`);
CREATE INDEX `index_issues_created_at` ON `issues` (`created_at`);
```

#### Workflow Transitions

```
NEW → (assign severity/impact) → TRIAGED
TRIAGED → (assign to user) → ASSIGNED
ASSIGNED → (start work) → IN_PROGRESS
IN_PROGRESS → (fix complete) → RESOLVED
RESOLVED → (verify fix) → CLOSED
```

#### Enum Types

```kotlin
enum class IssueStatus {
    NEW,           // Just reported, needs triage
    TRIAGED,       // Severity/impact assigned, ready for assignment
    ASSIGNED,      // Assigned to developer
    IN_PROGRESS,   // Developer working on it
    RESOLVED,      // Fix complete, needs verification
    CLOSED         // Verified and closed
}

enum class Severity {
    CRITICAL,      // System down, data loss, security breach
    HIGH,          // Major feature broken, workaround exists
    MEDIUM,        // Minor feature broken, easy workaround
    LOW            // Cosmetic issue, enhancement
}

enum class Impact {
    HIGH,          // Affects >50% of users
    MEDIUM,        // Affects 10-50% of users
    LOW            // Affects <10% of users
}

enum class IssueQueue {
    BUGS,                 // Software defects
    SUPPORT_REQUESTS,     // User questions/help
    CHANGE_REQUESTS       // Feature requests
}
```

---

### CommentEntity

**Table**: `comments`
**Purpose**: Comments on issues (and potentially projects) with @mentions support
**Added**: Version 12 (MIGRATION_11_12)

#### Schema

```sql
CREATE TABLE IF NOT EXISTS `comments` (
  `id` TEXT NOT NULL PRIMARY KEY,
  `issue_id` TEXT,                             -- Polymorphic: can be issue or project
  `project_id` TEXT,                           -- Polymorphic: optional project link
  `user_id` INTEGER NOT NULL,                  -- Comment author
  `content` TEXT NOT NULL,                     -- Markdown-supported content
  `mentions` TEXT NOT NULL,                    -- JSON array of mentioned usernames
  `created_at` INTEGER NOT NULL,
  FOREIGN KEY(`issue_id`) REFERENCES `issues`(`id`) ON DELETE CASCADE
);

CREATE INDEX `index_comments_issue_id` ON `comments` (`issue_id`);
CREATE INDEX `index_comments_project_id` ON `comments` (`project_id`);
CREATE INDEX `index_comments_created_at` ON `comments` (`created_at`);
```

#### Mentions Processing

```kotlin
// Extract @mentions from comment content
val mentionRegex = Regex("@([\\w]+)")
val mentions = mentionRegex.findAll(commentContent)
    .map { it.groupValues[1] }
    .toList()

// Store as JSON array
val mentionsJson = Json.encodeToString(mentions)
commentEntity.copy(mentions = mentionsJson)
```

---

## Chat & Collaboration Module

### WorkspaceConversation

**Table**: `workspace_conversations`
**Purpose**: Group chat workspaces (team channels)
**Added**: Version 8 (MIGRATION_7_8)

#### Schema

```sql
CREATE TABLE IF NOT EXISTS `workspace_conversations` (
  `id` TEXT NOT NULL PRIMARY KEY,
  `name` TEXT NOT NULL,
  `created_at` INTEGER NOT NULL,
  `last_message_at` INTEGER,
  `last_message_preview` TEXT,
  `member_count` INTEGER NOT NULL,
  `my_role` TEXT NOT NULL,                     -- OWNER | ADMIN | MEMBER
  `is_archived` INTEGER NOT NULL DEFAULT 0
);

CREATE INDEX `index_workspace_conversations_last_message_at`
  ON `workspace_conversations` (`last_message_at`);
```

---

### DirectConversation

**Table**: `direct_conversations`
**Purpose**: 1-on-1 private chats between two users
**Added**: Version 8 (MIGRATION_7_8)

#### Schema

```sql
CREATE TABLE IF NOT EXISTS `direct_conversations` (
  `id` TEXT NOT NULL PRIMARY KEY,
  `participant1_id` INTEGER NOT NULL,
  `participant2_id` INTEGER NOT NULL,
  `last_message_at` INTEGER,
  `last_message_preview` TEXT,
  `created_at` INTEGER NOT NULL,
  `is_archived` INTEGER NOT NULL DEFAULT 0,
  FOREIGN KEY(`participant1_id`) REFERENCES `chat_users`(`id`) ON DELETE CASCADE,
  FOREIGN KEY(`participant2_id`) REFERENCES `chat_users`(`id`) ON DELETE CASCADE
);

CREATE INDEX `index_direct_conversations_participant1_id`
  ON `direct_conversations` (`participant1_id`);
CREATE INDEX `index_direct_conversations_participant2_id`
  ON `direct_conversations` (`participant2_id`);
```

---

## Foreign Keys & Relationships

### Projects Module Relationships

```
WorkspaceConversation (1) ──< (many) ProjectEntity
ProjectEntity (1) ──< (many) TaskEntity
TaskEntity (1) ──< (many) TaskEntity (subtasks, self-referential)
TaskEntity (many) ──< (many) TaskEntity (via TaskDependency junction table)
WorkspaceConversation (1) ──< (many) IssueEntity
IssueEntity (1) ──< (many) CommentEntity
```

### Chat Module Relationships

```
User (1) ──< (many) DirectConversation (as participant1 or participant2)
User (many) ──< (many) WorkspaceConversation (via WorkspaceMembership)
DirectConversation (1) ──< (many) ChatMessage
WorkspaceConversation (1) ──< (many) ChatMessage
ChatMessage (1) ──< (many) MessageMention
```

### ON DELETE Behaviors

| Relationship | ON DELETE Behavior | Rationale |
|--------------|-------------------|-----------|
| Project → Tasks | CASCADE | Delete tasks when project deleted |
| Task → Subtasks | SET NULL | Orphan subtasks when parent deleted |
| Task → TaskDependency | CASCADE | Delete dependencies when task deleted |
| Issue → Comments | CASCADE | Delete comments when issue deleted |
| Workspace → Projects | CASCADE | Delete projects when workspace deleted |
| DirectConversation → Messages | CASCADE (implicit) | Delete messages when conversation deleted |

---

## Indexes & Performance

### Primary Indexes (PKs)

All entities use `id` as primary key (TEXT for UUIDs from server, INTEGER AUTOINCREMENT for outbox).

### Secondary Indexes

**Purpose**: Optimize common queries

#### Projects Module

```sql
-- Filter projects by workspace (most common query)
CREATE INDEX `index_projects_workspace_id` ON `projects` (`workspace_id`);

-- Filter by status (Active/Archived)
CREATE INDEX `index_projects_status` ON `projects` (`status`);

-- Sort by priority
CREATE INDEX `index_projects_priority` ON `projects` (`priority`);

-- Sort by most recently updated
CREATE INDEX `index_projects_updated_at` ON `projects` (`updated_at`);
```

#### Tasks Module

```sql
-- Filter tasks by project (most common query)
CREATE INDEX `index_tasks_project_id` ON `tasks` (`project_id`);

-- Query subtasks
CREATE INDEX `index_tasks_parent_task_id` ON `tasks` (`parent_task_id`);

-- Filter by assignee ("My Tasks")
CREATE INDEX `index_tasks_assignee_id` ON `tasks` (`assignee_id`);

-- Filter by status
CREATE INDEX `index_tasks_status` ON `tasks` (`status`);

-- Drag-drop reordering
CREATE INDEX `index_tasks_sort_order` ON `tasks` (`sort_order`);

-- Sort by due date
CREATE INDEX `index_tasks_due_date` ON `tasks` (`due_date`);
```

#### Issues Module

```sql
-- Filter issues by workspace
CREATE INDEX `index_issues_workspace_id` ON `issues` (`workspace_id`);

-- Triage workflow filtering
CREATE INDEX `index_issues_status` ON `issues` (`status`);

-- Prioritization
CREATE INDEX `index_issues_severity` ON `issues` (`severity`);
CREATE INDEX `index_issues_impact` ON `issues` (`impact`);

-- Queue filtering (Bugs/Support/Change Requests)
CREATE INDEX `index_issues_queue` ON `issues` (`queue`);

-- Filter by assignee
CREATE INDEX `index_issues_assignee_id` ON `issues` (`assignee_id`);

-- Sort by newest first
CREATE INDEX `index_issues_created_at` ON `issues` (`created_at`);
```

### Composite Indexes

**Task Dependencies**: Unique constraint ensures no duplicate dependencies
```sql
CREATE UNIQUE INDEX `index_task_dependencies_task_id_depends_on_task_id`
  ON `task_dependencies` (`task_id`, `depends_on_task_id`);
```

---

## Migration History

### Version History

| Version | Description | Key Changes |
|---------|-------------|-------------|
| **1** | Initial | Basic messages table |
| **2** | User auth | Users table added |
| **3** | Chat history | Chat messages table |
| **4** | Performance | Chat message indexes |
| **5** | Analytics | Usage statistics table |
| **6** | Multi-chat | Chats table, chat_id in messages |
| **7** | No-op | Hash update |
| **8** | Native chat | DMs, workspaces, mentions, outbox |
| **9** | Read receipts | Delivered/read timestamps |
| **10** | Outbox queue | Conversation creation queue |
| **11** | Projects | Projects and tasks tables |
| **12** | Issues | Issues and comments tables |
| **13** | Dependencies | Task dependencies table (current) |

### Migration Strategy

**Sequential Migrations**: Each migration builds on the previous version. Room validates all migrations on startup.

```kotlin
Room.databaseBuilder(context, AppDatabase::class.java, "voice_assistant.db")
    .addMigrations(
        MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5,
        MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
        MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13
    )
    .fallbackToDestructiveMigration() // Clear data if migration path missing
    .build()
```

### Example Migration (11→12)

**File**: `data/local/database/Migrations.kt`

```kotlin
val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Create issues table
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS `issues` (
                `id` TEXT NOT NULL PRIMARY KEY,
                `workspace_id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `description` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `severity` TEXT NOT NULL,
                `impact` TEXT,
                `queue` TEXT NOT NULL,
                `assignee_id` INTEGER,
                `created_by_user_id` TEXT NOT NULL,
                `task_id` TEXT,
                `created_at` INTEGER NOT NULL,
                `updated_at` INTEGER NOT NULL,
                `last_synced_at` INTEGER
            )
        """)

        // Create indexes
        db.execSQL("CREATE INDEX `index_issues_workspace_id` ON `issues` (`workspace_id`)")
        db.execSQL("CREATE INDEX `index_issues_status` ON `issues` (`status`)")
        // ... more indexes
    }
}
```

---

## Type Converters

**File**: `data/local/database/Converters.kt`

Room doesn't natively support enums or collections. Type converters handle serialization/deserialization.

### Enum Converters

```kotlin
@TypeConverter
fun fromProjectStatus(value: ProjectStatus): String = value.name

@TypeConverter
fun toProjectStatus(value: String): ProjectStatus = ProjectStatus.valueOf(value)

@TypeConverter
fun fromTaskStatus(value: TaskStatus): String = value.name

@TypeConverter
fun toTaskStatus(value: String): TaskStatus = TaskStatus.valueOf(value)

// Similar for: IssueStatus, Priority, Severity, Impact, IssueQueue
```

### List<String> Converter

```kotlin
@TypeConverter
fun fromStringList(value: List<String>): String = Json.encodeToString(value)

@TypeConverter
fun toStringList(value: String): List<String> = Json.decodeFromString(value)
```

**Usage**: Stores `mentions` in `CommentEntity` as JSON array `["john", "alice"]`.

---

## Best Practices

### 1. Always Use Flows for Read Operations

```kotlin
// Good: Real-time updates from Room
@Query("SELECT * FROM projects WHERE workspace_id = :workspaceId")
fun getByWorkspace(workspaceId: String): Flow<List<ProjectEntity>>

// Bad: Single snapshot
@Query("SELECT * FROM projects WHERE workspace_id = :workspaceId")
fun getByWorkspace(workspaceId: String): List<ProjectEntity>
```

### 2. Use Suspend for Write Operations

```kotlin
@Insert(onConflict = OnConflictStrategy.REPLACE)
suspend fun insert(project: ProjectEntity)

@Update
suspend fun update(project: ProjectEntity)

@Delete
suspend fun delete(project: ProjectEntity)
```

### 3. Validate Foreign Keys Before Insertion

```kotlin
// Check if workspace exists before creating project
val workspaceExists = workspaceDao.getById(workspaceId) != null
if (!workspaceExists) {
    throw IllegalArgumentException("Workspace not found")
}
projectDao.insert(projectEntity)
```

### 4. Handle Circular Dependencies

```kotlin
// Before adding task dependency, check for cycles
fun hasCycle(taskId: String, dependsOnTaskId: String): Boolean {
    val visited = mutableSetOf<String>()
    val queue = LinkedList<String>()
    queue.add(dependsOnTaskId)

    while (queue.isNotEmpty()) {
        val current = queue.poll()
        if (current == taskId) return true // Cycle detected
        if (current in visited) continue

        visited.add(current)
        val dependencies = taskDependencyDao.getDependencies(current)
        queue.addAll(dependencies.map { it.dependsOnTaskId })
    }

    return false
}
```

### 5. Use Indexes for Common Queries

If you frequently filter by a field, add an index:

```kotlin
@Entity(
    indices = [
        Index("workspace_id"), // Filter by workspace
        Index("status"),       // Filter by status
        Index("assignee_id")   // Filter by assignee
    ]
)
```

### 6. Batch Operations for Performance

```kotlin
// Good: Single transaction for multiple inserts
@Transaction
suspend fun insertAll(projects: List<ProjectEntity>) {
    projectDao.insertAll(projects)
}

// Bad: Multiple transactions
projects.forEach { projectDao.insert(it) }
```

### 7. Keep Entities Simple, Use Domain Models

```kotlin
// Entity: Data class for Room
@Entity(tableName = "projects")
data class ProjectEntity(val id: String, val title: String, ...)

// Domain Model: Business logic and computed properties
data class Project(val id: String, val title: String, ...) {
    val isOverdue: Boolean get() = /* logic */
    val completionPercentage: Int get() = /* logic */
}

// Extension function for transformation
fun ProjectEntity.toDomain(): Project = Project(id, title, ...)
```

---

## DAOs (Data Access Objects)

### ProjectDao Example

**File**: `data/local/dao/ProjectDao.kt`

```kotlin
@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects WHERE workspace_id = :workspaceId ORDER BY updated_at DESC")
    fun getByWorkspace(workspaceId: String): Flow<List<ProjectEntity>>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    fun getByIdFlow(projectId: String): Flow<ProjectEntity?>

    @Query("SELECT * FROM projects WHERE id = :projectId")
    suspend fun getById(projectId: String): ProjectEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(project: ProjectEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(projects: List<ProjectEntity>)

    @Update
    suspend fun update(project: ProjectEntity)

    @Delete
    suspend fun delete(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE workspace_id = :workspaceId")
    suspend fun deleteByWorkspace(workspaceId: String)
}
```

---

## Related Documentation

- [API Integration](./api-integration.md) - How entities sync with backend
- [Offline Sync](./features/offline-sync.md) - Outbox pattern for offline support
- [Projects Module](./features/projects.md) - Business logic for projects
- [Issues Module](./features/issues.md) - Issue triage workflow
- [Architecture](./architecture.md) - Repository pattern and data flow

---

**Last Updated**: October 15, 2025
**Maintained By**: Android Development Team
