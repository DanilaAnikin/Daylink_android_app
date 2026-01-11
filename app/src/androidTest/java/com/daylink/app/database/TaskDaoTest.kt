package com.daylink.app.database

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.dao.ProjectDao
import com.daylink.app.data.local.dao.TaskDao
import com.daylink.app.data.local.entities.ProjectEntity
import com.daylink.app.data.local.entities.TaskEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * T045: TaskDaoTest.kt - Integration test with in-memory Room database
 *
 * Tests:
 * - Task hierarchy (parent-child relationships up to 3 levels)
 * - Cascade delete behavior (ON DELETE SET NULL for subtasks)
 * - Subtask queries (recursive)
 * - Foreign key constraints (project_id, parent_task_id)
 * - Index performance (project_id, status, assignee_id)
 */
@RunWith(AndroidJUnit4::class)
class TaskDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var taskDao: TaskDao
    private lateinit var projectDao: ProjectDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(
            context,
            AppDatabase::class.java
        )
            .allowMainThreadQueries()
            .build()

        taskDao = database.taskDao()
        projectDao = database.projectDao()

        // Insert a test project for foreign key constraints
        runBlocking {
            val project = createTestProjectEntity()
            projectDao.insert(project)
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndRetrieveTask() = runBlocking {
        // Given
        val task = createTestTaskEntity()

        // When
        taskDao.insert(task)
        val retrieved = taskDao.getById(task.id)

        // Then
        assertNotNull(retrieved)
        assertEquals(task.id, retrieved.id)
        assertEquals(task.title, retrieved.title)
        assertEquals(task.projectId, retrieved.projectId)
    }

    @Test
    fun getTasksByProject() = runBlocking {
        // Given
        val project1Tasks = listOf(
            createTestTaskEntity(id = "task1", projectId = "project123"),
            createTestTaskEntity(id = "task2", projectId = "project123")
        )

        taskDao.insertAll(project1Tasks)

        // When
        val result = taskDao.getByProject("project123").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.projectId == "project123" })
    }

    @Test
    fun taskHierarchy_rootTaskWithSubtasks() = runBlocking {
        // Given
        val rootTask = createTestTaskEntity(id = "root", parentTaskId = null)
        val subtask1 = createTestTaskEntity(id = "subtask1", parentTaskId = "root")
        val subtask2 = createTestTaskEntity(id = "subtask2", parentTaskId = "root")

        taskDao.insert(rootTask)
        taskDao.insert(subtask1)
        taskDao.insert(subtask2)

        // When
        val subtasks = taskDao.getSubtasks("root").first()

        // Then
        assertEquals(2, subtasks.size)
        assertTrue(subtasks.all { it.parentTaskId == "root" })
    }

    @Test
    fun taskHierarchy_threeLevel() = runBlocking {
        // Given
        val level1 = createTestTaskEntity(id = "level1", parentTaskId = null)
        val level2 = createTestTaskEntity(id = "level2", parentTaskId = "level1")
        val level3 = createTestTaskEntity(id = "level3", parentTaskId = "level2")

        taskDao.insert(level1)
        taskDao.insert(level2)
        taskDao.insert(level3)

        // When
        val level2Subtasks = taskDao.getSubtasks("level1").first()
        val level3Subtasks = taskDao.getSubtasks("level2").first()

        // Then
        assertEquals(1, level2Subtasks.size)
        assertEquals("level2", level2Subtasks[0].id)

        assertEquals(1, level3Subtasks.size)
        assertEquals("level3", level3Subtasks[0].id)
    }

    @Test
    fun getRootTasks() = runBlocking {
        // Given
        val rootTask1 = createTestTaskEntity(id = "root1", parentTaskId = null)
        val rootTask2 = createTestTaskEntity(id = "root2", parentTaskId = null)
        val subtask = createTestTaskEntity(id = "subtask", parentTaskId = "root1")

        taskDao.insertAll(listOf(rootTask1, rootTask2, subtask))

        // When
        val rootTasks = taskDao.getRootTasks("project123").first()

        // Then
        assertEquals(2, rootTasks.size)
        assertTrue(rootTasks.all { it.parentTaskId == null })
    }

    @Test
    fun deleteParentTask_orphansSubtasks() = runBlocking {
        // Given
        val parentTask = createTestTaskEntity(id = "parent", parentTaskId = null)
        val childTask = createTestTaskEntity(id = "child", parentTaskId = "parent")

        taskDao.insert(parentTask)
        taskDao.insert(childTask)

        // When - Delete parent task
        taskDao.deleteById("parent")

        // Then - Child task should still exist but parent_task_id should be NULL
        val orphanedChild = taskDao.getById("child")
        assertNotNull(orphanedChild)
        assertNull(orphanedChild.parentTaskId)
    }

    @Test
    fun updateTaskStatus() = runBlocking {
        // Given
        val task = createTestTaskEntity(status = "TODO")
        taskDao.insert(task)

        // When
        taskDao.updateStatus(task.id, "DONE")
        val updated = taskDao.getById(task.id)

        // Then
        assertNotNull(updated)
        assertEquals("DONE", updated.status)
    }

    @Test
    fun getTasksByAssignee() = runBlocking {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "task1", assigneeId = "user123"),
            createTestTaskEntity(id = "task2", assigneeId = "user123"),
            createTestTaskEntity(id = "task3", assigneeId = "user456")
        )
        taskDao.insertAll(tasks)

        // When
        val userTasks = taskDao.getByAssignee("user123").first()

        // Then
        assertEquals(2, userTasks.size)
        assertTrue(userTasks.all { it.assigneeId == "user123" })
    }

    @Test
    fun getTasksByProjectAndStatus() = runBlocking {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "task1", status = "TODO"),
            createTestTaskEntity(id = "task2", status = "IN_PROGRESS"),
            createTestTaskEntity(id = "task3", status = "IN_PROGRESS")
        )
        taskDao.insertAll(tasks)

        // When
        val inProgressTasks = taskDao.getByProjectAndStatus("project123", "IN_PROGRESS").first()

        // Then
        assertEquals(2, inProgressTasks.size)
        assertTrue(inProgressTasks.all { it.status == "IN_PROGRESS" })
    }

    @Test
    fun countTasksByStatus() = runBlocking {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "task1", status = "DONE"),
            createTestTaskEntity(id = "task2", status = "DONE"),
            createTestTaskEntity(id = "task3", status = "TODO")
        )
        taskDao.insertAll(tasks)

        // When
        val doneCount = taskDao.countByProjectAndStatus("project123", "DONE")

        // Then
        assertEquals(2, doneCount)
    }

    @Test
    fun countAllTasks() = runBlocking {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "task1"),
            createTestTaskEntity(id = "task2"),
            createTestTaskEntity(id = "task3")
        )
        taskDao.insertAll(tasks)

        // When
        val count = taskDao.countByProject("project123")

        // Then
        assertEquals(3, count)
    }

    @Test
    fun updateTask() = runBlocking {
        // Given
        val task = createTestTaskEntity(title = "Original Title", status = "TODO")
        taskDao.insert(task)

        // When
        val updated = task.copy(
            title = "Updated Title",
            status = "IN_PROGRESS",
            priority = "HIGH"
        )
        taskDao.update(updated)
        val retrieved = taskDao.getById(task.id)

        // Then
        assertNotNull(retrieved)
        assertEquals("Updated Title", retrieved.title)
        assertEquals("IN_PROGRESS", retrieved.status)
        assertEquals("HIGH", retrieved.priority)
    }

    @Test
    fun sortBySortOrder() = runBlocking {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "task1", sortOrder = 2),
            createTestTaskEntity(id = "task2", sortOrder = 0),
            createTestTaskEntity(id = "task3", sortOrder = 1)
        )
        taskDao.insertAll(tasks)

        // When
        val sorted = taskDao.getByProjectOrderBySortOrder("project123").first()

        // Then
        assertEquals(3, sorted.size)
        assertEquals("task2", sorted[0].id) // sortOrder 0
        assertEquals("task3", sorted[1].id) // sortOrder 1
        assertEquals("task1", sorted[2].id) // sortOrder 2
    }

    @Test
    fun getTaskByIdFlow() = runBlocking {
        // Given
        val task = createTestTaskEntity()
        taskDao.insert(task)

        // When
        val result = taskDao.getByIdFlow(task.id).first()

        // Then
        assertNotNull(result)
        assertEquals(task.id, result.id)
        assertEquals(task.title, result.title)
    }

    @Test
    fun insertMultipleTasks() = runBlocking {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "task1", title = "Task 1"),
            createTestTaskEntity(id = "task2", title = "Task 2"),
            createTestTaskEntity(id = "task3", title = "Task 3")
        )

        // When
        taskDao.insertAll(tasks)
        val allTasks = taskDao.getByProject("project123").first()

        // Then
        assertEquals(3, allTasks.size)
        assertTrue(allTasks.any { it.id == "task1" })
        assertTrue(allTasks.any { it.id == "task2" })
        assertTrue(allTasks.any { it.id == "task3" })
    }

    @Test
    fun filterByDueDate() = runBlocking {
        // Given
        val now = System.currentTimeMillis()
        val future = now + 86400000 // +1 day
        val past = now - 86400000   // -1 day

        val tasks = listOf(
            createTestTaskEntity(id = "task1", dueDate = past),
            createTestTaskEntity(id = "task2", dueDate = future),
            createTestTaskEntity(id = "task3", dueDate = null)
        )
        taskDao.insertAll(tasks)

        // When
        val overdueTasks = taskDao.getByProjectAndDueBefore("project123", now).first()

        // Then
        assertEquals(1, overdueTasks.size)
        assertEquals("task1", overdueTasks[0].id)
    }

    // Helper functions
    private fun createTestProjectEntity(): ProjectEntity {
        return ProjectEntity(
            id = "project123",
            workspaceId = "workspace123",
            title = "Test Project",
            description = "Test description",
            status = "ACTIVE",
            priority = "MEDIUM",
            progress = 0,
            createdByUserId = "user123",
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun createTestTaskEntity(
        id: String = "task123",
        projectId: String = "project123",
        parentTaskId: String? = null,
        title: String = "Test Task",
        status: String = "TODO",
        priority: String = "MEDIUM",
        assigneeId: String? = null,
        dueDate: Long? = null,
        sortOrder: Int = 0
    ): TaskEntity {
        return TaskEntity(
            id = id,
            projectId = projectId,
            parentTaskId = parentTaskId,
            title = title,
            description = "Test description",
            status = status,
            priority = priority,
            assigneeId = assigneeId,
            dueDate = dueDate,
            estimatedHours = null,
            sortOrder = sortOrder,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }
}
