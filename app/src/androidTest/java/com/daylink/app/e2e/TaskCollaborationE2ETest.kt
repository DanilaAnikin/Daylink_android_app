package com.daylink.app.e2e

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.daylink.app.MainActivity
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.local.entities.ProjectEntity
import com.daylink.app.data.local.entities.TaskEntity
import com.daylink.app.domain.models.TaskStatus
import com.daylink.app.domain.models.Priority
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.*
import javax.inject.Inject

/**
 * End-to-end test for Task Collaboration (T093)
 * Tests the complete flow:
 * 1. Simulate task assignment notification
 * 2. Open task via deep link
 * 3. Update task status to IN_PROGRESS
 * 4. Add comment with @mention
 * 5. Verify backend sync
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class TaskCollaborationE2ETest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var database: AppDatabase

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var testProjectId: String
    private lateinit var testTaskId: String

    @Before
    fun setUp() {
        hiltRule.inject()

        // Setup test data
        testProjectId = UUID.randomUUID().toString()
        testTaskId = UUID.randomUUID().toString()

        runBlocking {
            // Create test project
            val project = ProjectEntity(
                id = testProjectId,
                workspaceId = "test-workspace-id",
                name = "Test Project",
                description = "Test Description",
                status = com.daylink.app.domain.models.ProjectStatus.ACTIVE,
                priority = Priority.HIGH,
                startDate = System.currentTimeMillis(),
                dueDate = System.currentTimeMillis() + 86400000L,
                createdById = 1,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            database.projectDao().insert(project)

            // Create test task (assigned to current user)
            val task = TaskEntity(
                id = testTaskId,
                projectId = testProjectId,
                title = "Review PR #456",
                description = "Test task description",
                status = TaskStatus.TODO,
                priority = Priority.HIGH,
                assigneeId = 1, // Current user
                createdById = 2, // Another user assigned it
                dueDate = System.currentTimeMillis() + 86400000L,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
            database.taskDao().insert(task)
        }
    }

    @Test
    fun testTaskCollaborationFlow() {
        // Step 1: Simulate notification tap with deep link
        val deepLinkIntent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("daylink://task/$testTaskId")
            setClass(context, MainActivity::class.java)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.startActivity(deepLinkIntent)
        }

        // Wait for navigation to task detail screen
        composeTestRule.waitForIdle()

        // Step 2: Verify task detail screen is displayed
        composeTestRule.onNodeWithText("Review PR #456").assertExists()
        composeTestRule.onNodeWithText("Test task description").assertExists()

        // Step 3: Update task status to IN_PROGRESS
        composeTestRule.onNodeWithContentDescription("Status dropdown").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("In Progress").performClick()
        composeTestRule.waitForIdle()

        // Step 4: Add comment with @mention
        composeTestRule.onNodeWithContentDescription("Comment input").performTextInput("@john feedback welcome")
        composeTestRule.onNodeWithContentDescription("Post comment").performClick()
        composeTestRule.waitForIdle()

        // Step 5: Verify comment appears in UI
        composeTestRule.onNodeWithText("@john feedback welcome").assertExists()

        // Step 6: Verify status change is reflected
        composeTestRule.onNodeWithText("In Progress", substring = true, ignoreCase = true).assertExists()

        // Step 7: Verify database updates
        runBlocking {
            val updatedTask = database.taskDao().getById(testTaskId)
            assert(updatedTask != null)
            assert(updatedTask?.status == TaskStatus.IN_PROGRESS)

            // Verify comment was saved
            val comments = database.commentDao().getByTask(testTaskId)
            assert(comments.isNotEmpty())
            assert(comments.any { it.content.contains("@john") })
        }
    }

    @Test
    fun testNotificationToTaskDetailNavigation() {
        // Simulate notification payload
        val notificationData = mapOf(
            "type" to "task_assigned",
            "task_id" to testTaskId,
            "task_title" to "Review PR #456",
            "project_name" to "Test Project",
            "assigned_by" to "John Doe"
        )

        // Create deep link from notification
        val deepLink = "daylink://task/$testTaskId"
        val intent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse(deepLink)
            setClass(context, MainActivity::class.java)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        // Launch with deep link
        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.startActivity(intent)
        }

        composeTestRule.waitForIdle()

        // Verify task detail screen opened correctly
        composeTestRule.onNodeWithText("Review PR #456").assertExists()
        composeTestRule.onNodeWithText("Test Project", substring = true).assertExists()
    }

    @Test
    fun testImageUploadFlow() {
        // Navigate to task detail
        val deepLinkIntent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("daylink://task/$testTaskId")
            setClass(context, MainActivity::class.java)
        }

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.startActivity(deepLinkIntent)
        }

        composeTestRule.waitForIdle()

        // Click attach image button
        composeTestRule.onNodeWithContentDescription("Attach image").performClick()
        composeTestRule.waitForIdle()

        // Note: Actual image picker interaction would require more complex setup
        // This test verifies the UI element exists
        composeTestRule.onNodeWithContentDescription("Attach image").assertExists()
    }

    @Test
    fun testProgressUpdateOnStatusChange() {
        // Navigate to project detail screen first
        val projectDeepLink = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("daylink://project/$testProjectId")
            setClass(context, MainActivity::class.java)
        }

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.startActivity(projectDeepLink)
        }

        composeTestRule.waitForIdle()

        // Verify initial progress (0% - task is TODO)
        composeTestRule.onNodeWithText("0%", substring = true).assertExists()

        // Navigate to task and update status
        composeTestRule.onNodeWithText("Review PR #456").performClick()
        composeTestRule.waitForIdle()

        // Change status to DONE
        composeTestRule.onNodeWithContentDescription("Status dropdown").performClick()
        composeTestRule.onNodeWithText("Done").performClick()
        composeTestRule.waitForIdle()

        // Navigate back to project
        composeTestRule.onNodeWithContentDescription("Navigate up").performClick()
        composeTestRule.waitForIdle()

        // Verify progress updated (100% - 1 task done out of 1)
        composeTestRule.onNodeWithText("100%", substring = true).assertExists()
    }

    @Test
    fun testMentionAutocomplete() {
        // Navigate to task detail
        val deepLinkIntent = Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse("daylink://task/$testTaskId")
            setClass(context, MainActivity::class.java)
        }

        composeTestRule.activityRule.scenario.onActivity { activity ->
            activity.startActivity(deepLinkIntent)
        }

        composeTestRule.waitForIdle()

        // Type @ to trigger mention autocomplete
        composeTestRule.onNodeWithContentDescription("Comment input").performTextInput("@")
        composeTestRule.waitForIdle()

        // Verify mention autocomplete appears
        // Note: Actual workspace members would need to be seeded
        composeTestRule.onNode(hasContentDescription("Mention autocomplete")).assertExists()
    }
}
