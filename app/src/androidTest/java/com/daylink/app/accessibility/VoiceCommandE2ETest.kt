package com.daylink.app.accessibility

import android.content.Intent
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.MainActivity
import com.daylink.app.audio.SmartTtsManager
import com.daylink.app.service.voice.VoiceCommandRouter
import com.daylink.app.data.repository.ProjectRepository
import com.daylink.app.data.repository.TaskRepository
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mock
import org.mockito.MockitoAnnotations
import org.mockito.kotlin.any
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * End-to-end tests for voice command workflows
 * Simulates voice input and verifies TTS responses are spoken
 *
 * Test Coverage:
 * - Voice command activation via Bluetooth button
 * - "what are my tasks" query with TTS response
 * - "create task" command with confirmation
 * - "project status" query with progress spoken
 * - "mark task done" command with success message
 * - Voice-only workflow (no screen interaction)
 */
@RunWith(AndroidJUnit4::class)
class VoiceCommandE2ETest {

    @Mock
    private lateinit var mockTtsManager: SmartTtsManager

    @Mock
    private lateinit var mockProjectRepository: ProjectRepository

    @Mock
    private lateinit var mockTaskRepository: TaskRepository

    private lateinit var voiceCommandRouter: VoiceCommandRouter

    @Before
    fun setup() {
        MockitoAnnotations.openMocks(this)

        // Initialize voice command router with mocked dependencies
        voiceCommandRouter = VoiceCommandRouter(
            projectRepository = mockProjectRepository,
            taskRepository = mockTaskRepository,
            speechFormatter = SpeechFormatter(),
            currentUserId = "test-user",
            currentWorkspaceId = "test-workspace"
        )
    }

    @Test
    fun testVoiceCommand_whatAreMyTasks_speaksResponse() {
        // Arrange
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        val scenario = ActivityScenario.launch<MainActivity>(intent)

        // Mock TTS manager to capture spoken text
        var spokenText: String? = null
        whenever(mockTtsManager.speak(any(), any())).thenAnswer { invocation ->
            spokenText = invocation.getArgument(0)
            null
        }

        // Act - Simulate Bluetooth button press
        scenario.onActivity { activity ->
            activity.simulateBluetoothMediaButton()
        }

        // Wait for voice activation
        Thread.sleep(1000)

        // Simulate voice input "what are my tasks"
        scenario.onActivity { activity ->
            activity.processSpeechInput("what are my tasks for today?")
        }

        // Wait for processing
        Thread.sleep(2000)

        // Assert - TTS speaks the task list
        verify(mockTtsManager).speak(any(), any())
        assertTrue(spokenText?.contains("You have") == true)

        scenario.close()
    }

    @Test
    fun testVoiceCommand_createTask_speaksConfirmation() {
        // Arrange
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        val scenario = ActivityScenario.launch<MainActivity>(intent)

        var spokenText: String? = null
        whenever(mockTtsManager.speak(any(), any())).thenAnswer { invocation ->
            spokenText = invocation.getArgument(0)
            null
        }

        // Act - Simulate voice command
        scenario.onActivity { activity ->
            activity.simulateBluetoothMediaButton()
        }

        Thread.sleep(1000)

        scenario.onActivity { activity ->
            activity.processSpeechInput("create task Buy groceries in Office Management")
        }

        Thread.sleep(2000)

        // Assert - TTS speaks confirmation
        verify(mockTtsManager).speak(any(), any())
        assertTrue(spokenText?.contains("Task created successfully") == true)
        assertTrue(spokenText?.contains("You're on a roll") == true) // Encouraging message

        scenario.close()
    }

    @Test
    fun testVoiceCommand_projectStatus_speaksProgress() {
        // Arrange
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        val scenario = ActivityScenario.launch<MainActivity>(intent)

        var spokenText: String? = null
        whenever(mockTtsManager.speak(any(), any())).thenAnswer { invocation ->
            spokenText = invocation.getArgument(0)
            null
        }

        // Act - Simulate voice query
        scenario.onActivity { activity ->
            activity.simulateBluetoothMediaButton()
        }

        Thread.sleep(1000)

        scenario.onActivity { activity ->
            activity.processSpeechInput("what's the status of Marketing Website?")
        }

        Thread.sleep(2000)

        // Assert - TTS speaks project status
        verify(mockTtsManager).speak(any(), any())
        assertTrue(spokenText?.contains("% complete") == true)
        assertTrue(spokenText?.contains("tasks in progress") == true)

        scenario.close()
    }

    @Test
    fun testVoiceCommand_markTaskDone_speaksEncouragement() {
        // Arrange
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        val scenario = ActivityScenario.launch<MainActivity>(intent)

        var spokenText: String? = null
        whenever(mockTtsManager.speak(any(), any())).thenAnswer { invocation ->
            spokenText = invocation.getArgument(0)
            null
        }

        // Act - Simulate voice command
        scenario.onActivity { activity ->
            activity.simulateBluetoothMediaButton()
        }

        Thread.sleep(1000)

        scenario.onActivity { activity ->
            activity.processSpeechInput("mark 'Review budget' as done")
        }

        Thread.sleep(2000)

        // Assert - TTS speaks success with encouragement
        verify(mockTtsManager).speak(any(), any())
        assertTrue(spokenText?.contains("Task marked as done") == true)
        assertTrue(spokenText?.contains("Great job") == true)

        scenario.close()
    }

    @Test
    fun testVoiceCommand_ambiguous_speaksClarification() {
        // Arrange
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        val scenario = ActivityScenario.launch<MainActivity>(intent)

        var spokenText: String? = null
        whenever(mockTtsManager.speak(any(), any())).thenAnswer { invocation ->
            spokenText = invocation.getArgument(0)
            null
        }

        // Act - Simulate ambiguous command
        scenario.onActivity { activity ->
            activity.simulateBluetoothMediaButton()
        }

        Thread.sleep(1000)

        scenario.onActivity { activity ->
            activity.processSpeechInput("add task to project")
        }

        Thread.sleep(2000)

        // Assert - TTS asks for clarification
        verify(mockTtsManager).speak(any(), any())
        assertTrue(spokenText?.contains("Which project?") == true)
        assertTrue(spokenText?.contains("Say the project name") == true)

        scenario.close()
    }

    @Test
    fun testVoiceCommand_timeout_speaksTimeoutMessage() {
        // Arrange
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        val scenario = ActivityScenario.launch<MainActivity>(intent)

        var spokenText: String? = null
        whenever(mockTtsManager.speak(any(), any())).thenAnswer { invocation ->
            spokenText = invocation.getArgument(0)
            null
        }

        // Act - Trigger clarification prompt
        scenario.onActivity { activity ->
            activity.simulateBluetoothMediaButton()
        }

        Thread.sleep(1000)

        scenario.onActivity { activity ->
            activity.processSpeechInput("add task")
        }

        // Wait for 10 second timeout (per FR-038)
        Thread.sleep(11_000)

        // Assert - TTS speaks timeout message
        verify(mockTtsManager).speak(any(), any())
        assertTrue(spokenText?.contains("Voice command timed out") == true)

        scenario.close()
    }

    @Test
    fun testVoiceCommand_backgroundMode_noUiRequired() {
        // Arrange
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        val scenario = ActivityScenario.launch<MainActivity>(intent)

        // Set app to background (locked screen)
        scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)

        var spokenText: String? = null
        var uiOpened = false
        whenever(mockTtsManager.speak(any(), any())).thenAnswer { invocation ->
            spokenText = invocation.getArgument(0)
            null
        }

        // Act - Simulate voice command while in background
        scenario.onActivity { activity ->
            activity.simulateBluetoothMediaButton()
        }

        Thread.sleep(1000)

        scenario.onActivity { activity ->
            activity.processSpeechInput("what are my tasks?")
            uiOpened = activity.isUIOpened()
        }

        Thread.sleep(2000)

        // Assert - Command processed without opening UI
        verify(mockTtsManager).speak(any(), any())
        assertTrue(spokenText?.contains("You have") == true)
        assertFalse(uiOpened) // UI should not open for query commands

        // Assert - Push notification shows result instead
        onView(withText("Task Query Result")).check(matches(isDisplayed()))

        scenario.close()
    }

    @Test
    fun testVoiceCommand_reportBug_createsIssue() {
        // Arrange
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        val scenario = ActivityScenario.launch<MainActivity>(intent)

        var spokenText: String? = null
        whenever(mockTtsManager.speak(any(), any())).thenAnswer { invocation ->
            spokenText = invocation.getArgument(0)
            null
        }

        // Act - Simulate bug report
        scenario.onActivity { activity ->
            activity.simulateBluetoothMediaButton()
        }

        Thread.sleep(1000)

        scenario.onActivity { activity ->
            activity.processSpeechInput("report bug: Login fails on Android 13 devices")
        }

        Thread.sleep(2000)

        // Assert - TTS confirms bug report
        verify(mockTtsManager).speak(any(), any())
        assertTrue(spokenText?.contains("Bug reported") == true)
        assertTrue(spokenText?.contains("Thank you") == true)

        scenario.close()
    }

    @Test
    fun testVoiceCommand_fuzzyMatching_findsSimilarProject() {
        // Arrange
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        val scenario = ActivityScenario.launch<MainActivity>(intent)

        var spokenText: String? = null
        whenever(mockTtsManager.speak(any(), any())).thenAnswer { invocation ->
            spokenText = invocation.getArgument(0)
            null
        }

        // Act - Say project name with typo
        scenario.onActivity { activity ->
            activity.simulateBluetoothMediaButton()
        }

        Thread.sleep(1000)

        scenario.onActivity { activity ->
            activity.processSpeechInput("what's the status of Marketng Website?") // Typo: "Marketng"
        }

        Thread.sleep(2000)

        // Assert - Fuzzy matching finds "Marketing Website"
        verify(mockTtsManager).speak(any(), any())
        assertTrue(
            spokenText?.contains("Did you mean") == true ||
            spokenText?.contains("Marketing Website is") == true
        )

        scenario.close()
    }

    @Test
    fun testVoiceCommand_conciseResponse_lessThan30Seconds() {
        // Arrange
        val intent = Intent(ApplicationProvider.getApplicationContext(), MainActivity::class.java)
        val scenario = ActivityScenario.launch<MainActivity>(intent)

        var spokenText: String? = null
        var speakStartTime: Long = 0
        var speakEndTime: Long = 0

        whenever(mockTtsManager.speak(any(), any())).thenAnswer { invocation ->
            spokenText = invocation.getArgument(0)
            speakStartTime = System.currentTimeMillis()

            // Simulate TTS duration (estimate ~150 words per minute)
            val wordCount = spokenText?.split(" ")?.size ?: 0
            val estimatedDurationMs = (wordCount / 150.0) * 60 * 1000
            Thread.sleep(estimatedDurationMs.toLong())

            speakEndTime = System.currentTimeMillis()
            null
        }

        // Act - Query tasks
        scenario.onActivity { activity ->
            activity.simulateBluetoothMediaButton()
        }

        Thread.sleep(1000)

        scenario.onActivity { activity ->
            activity.processSpeechInput("what are my tasks for today?")
        }

        Thread.sleep(3000)

        // Assert - Response spoken in less than 30 seconds (per acceptance scenario)
        val duration = speakEndTime - speakStartTime
        assertTrue(duration < 30_000, "Voice response took $duration ms, expected <30 seconds")

        scenario.close()
    }
}
