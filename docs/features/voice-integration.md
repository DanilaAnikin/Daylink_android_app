# Voice Integration

## Table of Contents
1. [Overview](#overview)
2. [Voice Command Architecture](#voice-command-architecture)
3. [VoiceCommandRouter](#voicecommandrouter)
4. [Supported Commands](#supported-commands)
5. [Fuzzy Matching](#fuzzy-matching)
6. [Wake Word Detection](#wake-word-detection)
7. [Bluetooth Media Button Support](#bluetooth-media-button-support)
8. [TTS Response Formatting](#tts-response-formatting)
9. [Code Examples](#code-examples)

## Overview

The Voice Integration feature enables hands-free interaction with projects, tasks, and issues through natural language voice commands. It uses fuzzy matching for entity recognition, supports wake word detection, and provides formatted TTS responses.

### Key Features

- **Voice Commands** - Create projects, add tasks, report bugs via natural language
- **Fuzzy Matching** - Levenshtein distance algorithm (threshold: 3 edits) for entity recognition
- **Wake Word Detection** - Always-listening background service with customizable wake word
- **Bluetooth Support** - MediaSession integration for headset button control
- **TTS Formatting** - Natural language responses optimized for speech
- **Clarification Prompts** - Handle ambiguous commands gracefully
- **Offline Queueing** - Commands queued for execution when connection restored

## Voice Command Architecture

```
Voice Input (Speech Recognition)
   ↓
VoiceCommandRouter
   ↓
Parse Command & Extract Parameters
   ↓
VoiceFuzzyMatcher (for entity names)
   ├─ SingleMatch → Execute Command
   ├─ Ambiguous → Request Clarification
   └─ NotFound → Suggest Alternatives
   ↓
Repository Layer (create/update/query)
   ↓
SpeechFormatter (format response for TTS)
   ↓
TTS Output
```

### Components

**VoiceCommandRouter:**
- Parses voice commands
- Routes to appropriate handlers
- Coordinates fuzzy matching
- Returns formatted responses

**VoiceFuzzyMatcher:**
- Levenshtein distance calculation
- Entity matching (projects, tasks)
- Ambiguity detection

**SpeechFormatter:**
- Natural language response generation
- <30 second speech constraint
- Confirmation messages

## VoiceCommandRouter

### Implementation

```kotlin
@Singleton
class VoiceCommandRouter @Inject constructor(
    private val projectRepository: ProjectRepository,
    private val taskRepository: TaskRepository,
    private val issueRepository: IssueRepository
) {

    private val speechFormatter = SpeechFormatter()

    /**
     * Handles a voice command and returns a response.
     *
     * @param command The voice command text
     * @param workspaceId Current workspace ID
     * @param userId Current user ID
     * @return VoiceResponse indicating success, error, or clarification needed
     */
    suspend fun handleCommand(
        command: String,
        workspaceId: String,
        userId: String
    ): VoiceResponse {
        val normalizedCommand = command.lowercase().trim()

        return when {
            normalizedCommand.startsWith("create project") -> {
                handleCreateProject(normalizedCommand, workspaceId, userId)
            }

            normalizedCommand.contains("add task") -> {
                handleAddTask(normalizedCommand, workspaceId, userId)
            }

            normalizedCommand.contains("status of") -> {
                handleProjectStatus(normalizedCommand, workspaceId)
            }

            normalizedCommand.contains("mark") && normalizedCommand.contains("done") -> {
                handleMarkTaskDone(normalizedCommand, workspaceId)
            }

            normalizedCommand.contains("my tasks") -> {
                handleQueryMyTasks(workspaceId, userId)
            }

            normalizedCommand.startsWith("report bug") -> {
                handleReportBug(normalizedCommand, workspaceId, userId)
            }

            else -> {
                VoiceResponse.NotUnderstood(
                    "I didn't understand that command. Try saying 'create project', " +
                    "'add task to [project name]', or 'report bug: [description]'."
                )
            }
        }
    }
}
```

### Voice Response Types

```kotlin
sealed class VoiceResponse(val message: String) {
    class Success(message: String) : VoiceResponse(message)
    class Error(message: String) : VoiceResponse(message)
    class Clarification(message: String) : VoiceResponse(message)
    class NotFound(message: String) : VoiceResponse(message)
    class NotUnderstood(message: String) : VoiceResponse(message)
}
```

## Supported Commands

### Create Project

**Command Pattern:** `"create project [title]"`

**Example:** "create project Q4 launch"

```kotlin
private suspend fun handleCreateProject(
    command: String,
    workspaceId: String,
    userId: String
): VoiceResponse {
    // Extract project title after "create project"
    val title = command.removePrefix("create project").trim()

    if (title.isBlank()) {
        return VoiceResponse.Error(
            "Please specify a project name. Say 'create project' followed by the project name."
        )
    }

    return try {
        val request = CreateProjectRequest(
            workspaceId = workspaceId,
            title = title,
            description = "Created via voice command",
            status = ProjectStatus.ACTIVE,
            priority = Priority.MEDIUM
        )

        projectRepository.createProject(request)

        VoiceResponse.Success(speechFormatter.formatProjectCreationConfirmation(title))
    } catch (e: Exception) {
        VoiceResponse.Error("Failed to create project: ${e.message}")
    }
}
```

### Add Task to Project

**Command Pattern:** `"add task to [project name]"`

**Example:** "add task to Q4 launch"

**Features:**
- Fuzzy matches project name
- Handles ambiguous matches with clarification
- Creates task with default values

```kotlin
private suspend fun handleAddTask(
    command: String,
    workspaceId: String,
    userId: String
): VoiceResponse {
    val projectNamePattern = Regex("add task (?:to )?(.+)")
    val match = projectNamePattern.find(command) ?: return VoiceResponse.Error(
        "Please specify the project name. Say 'add task to [project name]'."
    )

    val projectNameInput = match.groupValues[1].trim()
    val projects = projectRepository.getProjectsByWorkspace(workspaceId).first()

    if (projects.isEmpty()) {
        return VoiceResponse.NotFound(
            "No projects found. Create a project first by saying 'create project [name]'."
        )
    }

    return when (val matchResult = VoiceFuzzyMatcher.matchProject(projectNameInput, projects)) {
        is MatchResult.SingleMatch -> {
            try {
                val taskTitle = "New task (voice)"
                val request = CreateTaskRequest(
                    projectId = matchResult.item.id,
                    title = taskTitle,
                    description = "Created via voice command",
                    status = TaskStatus.TODO,
                    priority = Priority.MEDIUM,
                    assigneeId = userId
                )

                taskRepository.createTask(request)

                VoiceResponse.Success(
                    speechFormatter.formatTaskCreationConfirmation(
                        taskTitle,
                        matchResult.item.title
                    )
                )
            } catch (e: Exception) {
                VoiceResponse.Error("Failed to create task: ${e.message}")
            }
        }

        is MatchResult.Ambiguous -> {
            val clarification = speechFormatter.formatProjectList(matchResult.items)
            VoiceResponse.Clarification(clarification)
        }

        is MatchResult.NotFound -> {
            VoiceResponse.NotFound(
                "Project '$projectNameInput' not found. Please check the project name and try again."
            )
        }
    }
}
```

### Query Project Status

**Command Pattern:** `"what's the status of [project name]"`

**Example:** "what's the status of Q4 launch"

```kotlin
private suspend fun handleProjectStatus(
    command: String,
    workspaceId: String
): VoiceResponse {
    val projectNamePattern = Regex("status of (.+)")
    val match = projectNamePattern.find(command) ?: return VoiceResponse.Error(
        "Please specify the project name."
    )

    val projectNameInput = match.groupValues[1].trim()
    val projects = projectRepository.getProjectsByWorkspace(workspaceId).first()

    return when (val matchResult = VoiceFuzzyMatcher.matchProject(projectNameInput, projects)) {
        is MatchResult.SingleMatch -> {
            val project = matchResult.item
            val statusMessage = "${project.title} is ${project.status.name.lowercase().replace('_', ' ')} " +
                    "with ${project.progress}% completion. " +
                    "${project.taskCount} tasks total."

            VoiceResponse.Success(statusMessage)
        }

        is MatchResult.Ambiguous -> {
            val projectNames = matchResult.items.take(3).joinToString(", ") { "'${it.title}'" }
            VoiceResponse.Clarification("Which project? You have: $projectNames.")
        }

        is MatchResult.NotFound -> {
            VoiceResponse.NotFound("Project '$projectNameInput' not found.")
        }
    }
}
```

### Mark Task Done

**Command Pattern:** `"mark [task name] as done"` or `"mark [task name] done"`

**Example:** "mark update documentation done"

```kotlin
private suspend fun handleMarkTaskDone(
    command: String,
    workspaceId: String
): VoiceResponse {
    val taskTitlePattern = Regex("mark[\\s'\"]*(.+?)[\\s'\"]*(?:as )?done", RegexOption.IGNORE_CASE)
    val match = taskTitlePattern.find(command) ?: return VoiceResponse.Error(
        "Please specify the task name. Say 'mark [task name] as done'."
    )

    val taskTitleInput = match.groupValues[1].trim()
    val projects = projectRepository.getProjectsByWorkspace(workspaceId).first()

    // Collect all tasks from all projects
    val allTasks = projects.flatMap { project ->
        taskRepository.getTasksByProject(project.id).first()
    }

    if (allTasks.isEmpty()) {
        return VoiceResponse.NotFound("No tasks found in your projects.")
    }

    return when (val matchResult = VoiceFuzzyMatcher.matchTask(taskTitleInput, allTasks)) {
        is MatchResult.SingleMatch -> {
            try {
                val request = UpdateTaskStatusRequest(status = TaskStatus.DONE)
                taskRepository.updateTaskStatus(matchResult.item.id, request)

                VoiceResponse.Success(
                    speechFormatter.formatTaskCompletionConfirmation(matchResult.item.title)
                )
            } catch (e: Exception) {
                VoiceResponse.Error("Failed to update task: ${e.message}")
            }
        }

        is MatchResult.Ambiguous -> {
            val taskNames = matchResult.items.take(3).joinToString(", ") { "'${it.title}'" }
            VoiceResponse.Clarification("Which task? You have: $taskNames. Say the full task name.")
        }

        is MatchResult.NotFound -> {
            VoiceResponse.NotFound("Task '$taskTitleInput' not found.")
        }
    }
}
```

### Report Bug

**Command Pattern:** `"report bug: [description]"` or `"report bug [description]"`

**Example:** "report bug: login button doesn't work on mobile"

```kotlin
private suspend fun handleReportBug(
    command: String,
    workspaceId: String,
    userId: String
): VoiceResponse {
    val description = command
        .removePrefix("report bug:")
        .removePrefix("report bug")
        .trim()

    if (description.isBlank()) {
        return VoiceResponse.Error(
            "Please provide a bug description. Say 'report bug' followed by a description."
        )
    }

    return try {
        val request = CreateIssueRequest(
            workspaceId = workspaceId,
            title = description.take(100), // First 100 chars as title
            description = description,
            severity = Severity.MEDIUM.name,
            impact = Impact.MEDIUM.name,
            queue = IssueQueue.BUGS.name
        )

        issueRepository.createIssue(request)

        VoiceResponse.Success(speechFormatter.formatBugReportConfirmation(description))
    } catch (e: Exception) {
        VoiceResponse.Error("Failed to submit bug report: ${e.message}")
    }
}
```

### Query My Tasks

**Command Pattern:** `"what are my tasks"`

**Features:**
- Filters tasks assigned to current user
- Returns only incomplete tasks
- Limits to today's tasks to keep response <30 seconds

```kotlin
private suspend fun handleQueryMyTasks(
    workspaceId: String,
    userId: String
): VoiceResponse {
    return try {
        val allTasks = mutableListOf<Task>()
        val projects = projectRepository.getProjectsByWorkspace(workspaceId).first()

        for (project in projects) {
            val tasks = taskRepository.getTasksByProject(project.id).first()
            val userTasks = tasks.filter {
                it.assigneeId == userId && it.status != TaskStatus.DONE
            }
            allTasks.addAll(userTasks)
        }

        // Filter for today's tasks (or overdue)
        val now = Clock.System.now()
        val todayTasks = allTasks.filter { task ->
            task.dueDate?.let { it <= now } ?: false
        }.sortedBy { it.priority }

        val response = speechFormatter.formatTaskList(todayTasks)
        VoiceResponse.Success(response)
    } catch (e: Exception) {
        VoiceResponse.Error("Failed to query tasks: ${e.message}")
    }
}
```

## Fuzzy Matching

### VoiceFuzzyMatcher

Uses Levenshtein distance algorithm to match voice input to entity names:

```kotlin
object VoiceFuzzyMatcher {

    private const val MATCH_THRESHOLD = 3 // Maximum edit distance for a match

    /**
     * Matches a voice input string to a project from the given list.
     */
    fun matchProject(input: String, projects: List<Project>): MatchResult<Project> {
        if (projects.isEmpty()) {
            return MatchResult.NotFound
        }

        val normalizedInput = normalizeForMatching(input)

        val matches = projects.map { project ->
            val normalizedTitle = normalizeForMatching(project.title)
            val distance = levenshteinDistance(normalizedInput, normalizedTitle)
            ProjectMatch(project, distance)
        }.filter { it.distance <= MATCH_THRESHOLD }
            .sortedBy { it.distance }

        return when {
            matches.isEmpty() -> MatchResult.NotFound
            matches.size == 1 -> MatchResult.SingleMatch(matches.first().project)
            matches.size > 1 && matches[0].distance < matches[1].distance -> {
                MatchResult.SingleMatch(matches.first().project)
            }
            else -> {
                MatchResult.Ambiguous(matches.map { it.project })
            }
        }
    }

    /**
     * Calculates Levenshtein distance between two strings.
     */
    private fun levenshteinDistance(s1: String, s2: String): Int {
        val m = s1.length
        val n = s2.length

        val dp = Array(m + 1) { IntArray(n + 1) }

        // Initialize base cases
        for (i in 0..m) dp[i][0] = i
        for (j in 0..n) dp[0][j] = j

        // Fill dp table
        for (i in 1..m) {
            for (j in 1..n) {
                val cost = if (s1[i - 1] == s2[j - 1]) 0 else 1

                dp[i][j] = minOf(
                    dp[i - 1][j] + 1,      // Deletion
                    dp[i][j - 1] + 1,       // Insertion
                    dp[i - 1][j - 1] + cost // Substitution
                )
            }
        }

        return dp[m][n]
    }

    private fun normalizeForMatching(input: String): String {
        return input.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), "")
            .trim()
            .replace(Regex("\\s+"), " ")
    }
}

sealed class MatchResult<out T> {
    data class SingleMatch<T>(val item: T) : MatchResult<T>()
    data class Ambiguous<T>(val items: List<T>) : MatchResult<T>()
    object NotFound : MatchResult<Nothing>()
}
```

### Example Matching

```
Input: "Q4 lanch" (typo)
Projects: ["Q4 Launch", "Q3 Launch", "Marketing Campaign"]

levenshteinDistance("q4 lanch", "q4 launch") = 1 (1 substitution)
levenshteinDistance("q4 lanch", "q3 launch") = 2 (2 substitutions)
levenshteinDistance("q4 lanch", "marketing campaign") = 15 (too far)

Result: SingleMatch("Q4 Launch")
```

## Wake Word Detection

### WakeWordService

Always-listening background service using Snowboy wake word detection:

```kotlin
class WakeWordService : Service() {

    private var wakeWordDetector: SnowboyDetect? = null
    private var audioRecord: AudioRecord? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(NOTIFICATION_ID, createNotification())
        startListening()
        return START_STICKY
    }

    private fun startListening() {
        val sampleRate = 16000
        val bufferSize = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        audioRecord = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            bufferSize
        )

        // Load Snowboy model
        wakeWordDetector = SnowboyDetect(
            getModelPath(),
            SENSITIVITY
        )

        audioRecord?.startRecording()

        // Listen for wake word in background thread
        thread {
            val audioData = ShortArray(bufferSize)

            while (isListening) {
                val read = audioRecord?.read(audioData, 0, bufferSize) ?: 0
                if (read > 0) {
                    val result = wakeWordDetector?.runDetection(audioData, read)
                    if (result == 1) {
                        onWakeWordDetected()
                    }
                }
            }
        }
    }

    private fun onWakeWordDetected() {
        // Play confirmation sound
        playBeep()

        // Start speech recognition
        startSpeechRecognition()
    }
}
```

## Bluetooth Media Button Support

### MediaButtonService

MediaSession integration for headset button control:

```kotlin
class MediaButtonService : Service() {

    private lateinit var mediaSession: MediaSessionCompat

    override fun onCreate() {
        super.onCreate()

        mediaSession = MediaSessionCompat(this, "VoiceAssistantSession").apply {
            setCallback(object : MediaSessionCompat.Callback() {
                override fun onMediaButtonEvent(mediaButtonEvent: Intent): Boolean {
                    val keyEvent = mediaButtonEvent.getParcelableExtra<KeyEvent>(
                        Intent.EXTRA_KEY_EVENT
                    )

                    if (keyEvent?.action == KeyEvent.ACTION_DOWN) {
                        when (keyEvent.keyCode) {
                            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                            KeyEvent.KEYCODE_HEADSETHOOK -> {
                                onHeadsetButtonPressed()
                                return true
                            }
                        }
                    }

                    return false
                }
            })

            isActive = true
        }
    }

    private fun onHeadsetButtonPressed() {
        // Start speech recognition
        val intent = Intent(this, SpeechRecognitionActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(intent)
    }
}
```

## TTS Response Formatting

### SpeechFormatter

Formats responses for natural speech output:

```kotlin
object SpeechFormatter {

    fun formatProjectCreationConfirmation(projectTitle: String): String {
        return "Created project '$projectTitle' successfully. The project is now active."
    }

    fun formatTaskCreationConfirmation(taskTitle: String, projectTitle: String): String {
        return "Added task '$taskTitle' to project '$projectTitle'. The task is assigned to you."
    }

    fun formatTaskCompletionConfirmation(taskTitle: String): String {
        return "Marked task '$taskTitle' as done. Great work!"
    }

    fun formatBugReportConfirmation(description: String): String {
        val shortDescription = description.take(50)
        return "Bug report submitted: $shortDescription. The issue will be triaged shortly."
    }

    fun formatTaskList(tasks: List<Task>): String {
        if (tasks.isEmpty()) {
            return "You have no tasks due today. Great job staying on top of things!"
        }

        val taskCount = tasks.size
        val summary = "You have $taskCount task${if (taskCount > 1) "s" else ""} due today. "

        // Limit to 5 tasks to keep response <30 seconds
        val taskList = tasks.take(5).joinToString(", ") { it.title }

        return summary + taskList + if (tasks.size > 5) {
            ", and ${tasks.size - 5} more."
        } else {
            "."
        }
    }

    fun formatProjectList(projects: List<Project>): String {
        val projectNames = projects.take(3).joinToString(", ") { "'${it.title}'" }
        return "Which project? You have: $projectNames. Please say the full project name."
    }
}
```

## Code Examples

### Complete Voice Command Flow

```kotlin
// In MainActivity or VoiceCommandActivity
class VoiceCommandActivity : ComponentActivity() {

    private lateinit var voiceCommandRouter: VoiceCommandRouter
    private lateinit var textToSpeech: TextToSpeech

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize TTS
        textToSpeech = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                textToSpeech.language = Locale.US
            }
        }

        // Start speech recognition
        startSpeechRecognition()
    }

    private fun startSpeechRecognition() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.US)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Say a command...")
        }

        speechRecognizerLauncher.launch(intent)
    }

    private val speechRecognizerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            val spokenText = result.data?.getStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS
            )?.firstOrNull()

            if (spokenText != null) {
                handleVoiceCommand(spokenText)
            }
        }
    }

    private fun handleVoiceCommand(command: String) {
        lifecycleScope.launch {
            val response = voiceCommandRouter.handleCommand(
                command = command,
                workspaceId = getCurrentWorkspaceId(),
                userId = getCurrentUserId()
            )

            // Speak the response
            speak(response.message)

            // Show visual feedback
            showToast(response.message)
        }
    }

    private fun speak(text: String) {
        textToSpeech.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
    }
}
```

## Summary

The Voice Integration provides:

- **Natural Language Commands** - Create, query, update projects/tasks/issues
- **Fuzzy Matching** - Levenshtein distance (threshold: 3) for entity recognition
- **Wake Word Detection** - Always-listening background service
- **Bluetooth Support** - MediaSession for headset button control
- **TTS Formatting** - Natural speech responses <30 seconds
- **Clarification Handling** - Graceful handling of ambiguous commands
- **Offline Queueing** - Commands queued when offline

This enables hands-free project management with robust error handling and natural user experience.
