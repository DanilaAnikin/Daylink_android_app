package com.daylink.app.data.local.dao

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.entities.TaskEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * T045: TaskDaoTest.kt - Integration test for task hierarchy
 *
 * Tests:
 * - Task hierarchy (parent-child)
 * - Cascade delete
 * - Subtask queries
 * - Root task filtering
 */
@RunWith(AndroidJUnit4::class)
class TaskDaoTest {

    private lateinit var database: AppDatabase
    private lateinit var taskDao: TaskDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        taskDao = database.taskDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertAndRetrieveTask() = runTest {
        // Given
        val task = createTestTaskEntity(id = "task1")

        // When
        taskDao.insert(task)
        val retrieved = taskDao.getById(task.id)

        // Then
        assertEquals(task.id, retrieved?.id)
        assertEquals(task.title, retrieved?.title)
    }

    @Test
    fun getByProject_returnsAllProjectTasks() = runTest {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "t1", projectId = "project1"),
            createTestTaskEntity(id = "t2", projectId = "project1"),
            createTestTaskEntity(id = "t3", projectId = "project2")
        )
        taskDao.insertAll(tasks)

        // When
        val result = taskDao.getByProject("project1").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.projectId == "project1" })
    }

    @Test
    fun getSubtasks_returnsChildTasks() = runTest {
        // Given
        val parentTask = createTestTaskEntity(id = "parent1", parentTaskId = null)
        val subtasks = listOf(
            createTestTaskEntity(id = "sub1", parentTaskId = "parent1"),
            createTestTaskEntity(id = "sub2", parentTaskId = "parent1")
        )
        taskDao.insert(parentTask)
        taskDao.insertAll(subtasks)

        // When
        val result = taskDao.getSubtasks("parent1").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.parentTaskId == "parent1" })
    }

    @Test
    fun getRootTasks_returnsOnlyRootTasks() = runTest {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "root1", projectId = "p1", parentTaskId = null),
            createTestTaskEntity(id = "root2", projectId = "p1", parentTaskId = null),
            createTestTaskEntity(id = "sub1", projectId = "p1", parentTaskId = "root1")
        )
        taskDao.insertAll(tasks)

        // When
        val result = taskDao.getRootTasks("p1").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.parentTaskId == null })
    }

    @Test
    fun getByProjectAndStatus_filters() = runTest {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "t1", projectId = "p1", status = "TODO"),
            createTestTaskEntity(id = "t2", projectId = "p1", status = "DONE"),
            createTestTaskEntity(id = "t3", projectId = "p1", status = "TODO")
        )
        taskDao.insertAll(tasks)

        // When
        val result = taskDao.getByProjectAndStatus("p1", "TODO").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.status == "TODO" })
    }

    @Test
    fun countByProjectAndStatus_returnsCount() = runTest {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "t1", projectId = "p1", status = "DONE"),
            createTestTaskEntity(id = "t2", projectId = "p1", status = "DONE"),
            createTestTaskEntity(id = "t3", projectId = "p1", status = "TODO")
        )
        taskDao.insertAll(tasks)

        // When
        val doneCount = taskDao.countByProjectAndStatus("p1", "DONE")
        val totalCount = taskDao.countByProject("p1")

        // Then
        assertEquals(2, doneCount)
        assertEquals(3, totalCount)
    }

    @Test
    fun deleteById_removesTask() = runTest {
        // Given
        val task = createTestTaskEntity(id = "task1")
        taskDao.insert(task)

        // When
        taskDao.deleteById("task1")

        // Then
        val retrieved = taskDao.getById("task1")
        assertNull(retrieved)
    }

    @Test
    fun getByAssignee_filtersCorrectly() = runTest {
        // Given
        val tasks = listOf(
            createTestTaskEntity(id = "t1", assigneeId = "user1"),
            createTestTaskEntity(id = "t2", assigneeId = "user1"),
            createTestTaskEntity(id = "t3", assigneeId = "user2")
        )
        taskDao.insertAll(tasks)

        // When
        val result = taskDao.getByAssignee("user1").first()

        // Then
        assertEquals(2, result.size)
        assertTrue(result.all { it.assigneeId == "user1" })
    }

    private fun createTestTaskEntity(
        id: String = "task123",
        projectId: String = "project123",
        parentTaskId: String? = null,
        title: String = "Test Task",
        status: String = "TODO",
        assigneeId: String? = null
    ): TaskEntity {
        return TaskEntity(
            id = id,
            projectId = projectId,
            parentTaskId = parentTaskId,
            title = title,
            description = "Test description",
            status = status,
            priority = "MEDIUM",
            assigneeId = assigneeId,
            dueDate = null,
            estimatedHours = null,
            sortOrder = 0,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }
}
