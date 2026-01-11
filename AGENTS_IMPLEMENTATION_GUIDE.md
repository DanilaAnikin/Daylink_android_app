# Agents Application - Android Implementation Guide

This document provides a comprehensive reference for implementing the Agents application on Android, consolidating analysis from the backend, frontend, agent-manager, and existing Android architecture.

---

## 1. EXECUTIVE SUMMARY

The Agents feature enables users to create, manage, and interact with AI-powered coding agents (like Claude Code) within dedicated sessions. Key capabilities include:

- **Session Management**: Create, list, update, and delete agent sessions
- **Real-time Chat**: Send messages to agents and receive streaming responses
- **Tool Execution Visualization**: Display tool calls (Bash, Edit, Write, etc.) with live progress and results
- **Agent Configuration**: Define agents with system prompts, repository settings, and workflow automation
- **Deployment Management**: Configure agent deployments with environments and provisioning options
- **Status Monitoring**: Real-time status updates via WebSocket with dual status tracking (infrastructure + assistant)

---

## 2. ARCHITECTURE OVERVIEW

### 2.1 System Diagram

```
+------------------+     +------------------+     +------------------+
|    Android App   |     |     Backend      |     |  Agent-Manager   |
|                  |     |   (FastAPI)      |     |    (Python)      |
+--------+---------+     +--------+---------+     +--------+---------+
         |                        |                        |
         | REST API               | NATS                   | NATS
         | WebSocket              |                        |
         v                        v                        v
+--------+---------+     +--------+---------+     +--------+---------+
|   Sessions API   |---->|  agents.provision |---->| Cloud-Manager   |
|   Messages API   |     |  agents.deprovision|    | (Kubernetes)    |
|   Agents API     |     |  agents.broadcast  |    +--------+---------+
|   Deployments API|     +--------+---------+              |
+------------------+              |                        |
                                  v                        v
                    +-------------+-------------+   +------+--------+
                    |   NATS JetStream         |   |   AgentPod    |
                    |   (Message Broker)        |   | (VM/Container)|
                    +---------------------------+   +------+--------+
                                                           |
                                                           v
                                                   +-------+-------+
                                                   |  Go Daemon    |
                                                   | (NATS Client) |
                                                   +-------+-------+
                                                           |
                                                           v
                                                   +-------+-------+
                                                   |  TypeScript   |
                                                   |    Agent      |
                                                   | (Claude SDK)  |
                                                   +---------------+
```

### 2.2 Data Flow: User Message to Agent Response

1. **User sends message** via Android app to Backend REST API
2. **Backend stores message** in `agent_session_messages` table
3. **Backend publishes** message to NATS subject `agents.messages.{session_id}.request`
4. **Go Daemon** receives message, forwards to TypeScript Agent
5. **TypeScript Agent** processes with Claude SDK, streams chunks back
6. **Daemon publishes chunks** to `agents.messages.{session_id}.chunk`
7. **Agent-Manager** receives chunks, broadcasts to `agents.broadcast.{workspace_id}`
8. **Android app** receives chunks via WebSocket, displays streaming content
9. **Agent sends complete message** to `agents.messages.{session_id}.complete`
10. **Agent-Manager** stores message, broadcasts final `MessageBroadcast`

### 2.3 Real-time Streaming Architecture

```
+-------------+     WebSocket     +-------------+     NATS Broadcast
|   Android   |<------------------|   Backend   |<------------------
|     App     |                   |   (FastAPI) |
+-------------+                   +-------------+
      |                                 |
      | Subscribe to:                   | Subscribe to:
      | /ws/agents/{workspace_id}       | agents.broadcast.{workspace_id}
      |                                 |
      v                                 v
+-------------+                   +-------------+
| ChunkBroadcast                  | Agent-Manager
| StatusBroadcast                 | (NATS -> WS)
| MessageBroadcast                +-------------+
+-------------+
```

---

## 3. API ENDPOINTS

Base URL: `/api/v1/applications/agents`

### 3.1 Sessions API

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/sessions` | List sessions with pagination and filters |
| `POST` | `/sessions` | Create new session |
| `GET` | `/sessions/{id}` | Get session detail with optional messages |
| `PATCH` | `/sessions/{id}` | Update session |
| `DELETE` | `/sessions/{id}` | Delete session (triggers deprovisioning) |
| `POST` | `/sessions/{id}/end` | End session (set active=false) |
| `POST` | `/sessions/{id}/retry` | Retry failed session |
| `PATCH` | `/sessions/{id}/persistent` | Toggle persistent flag |

**Query Parameters for List:**
- `space_id` (required): UUID of the space
- `show_all`: boolean - include inactive sessions
- `active`: boolean filter
- `platform_type`: string filter
- `page`: int (default 1)
- `limit`: int (default 20, max 100)

### 3.2 Messages API

| Method | Endpoint | Description |
|--------|----------|-------------|
| `POST` | `/sessions/{id}/messages` | Send message to session |
| `GET` | `/sessions/{id}/messages` | Get session messages (paginated) |

### 3.3 Artifacts API

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/sessions/{id}/artifacts` | List session artifacts |
| `POST` | `/sessions/{id}/artifacts` | Create artifact |
| `GET` | `/sessions/{id}/artifacts/{artifact_id}` | Get artifact detail |

### 3.4 Agents API

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/agents` | List agents in space |
| `POST` | `/agents` | Create new agent |
| `GET` | `/agents/{id}` | Get agent detail |
| `PATCH` | `/agents/{id}` | Update agent |
| `DELETE` | `/agents/{id}` | Delete agent |
| `GET` | `/agents/{id}/settings/general` | Get general settings |
| `PATCH` | `/agents/{id}/settings/general` | Update general settings |
| `GET` | `/agents/{id}/settings/system-prompt` | Get system prompt |
| `PATCH` | `/agents/{id}/settings/system-prompt` | Update system prompt |
| `GET` | `/agents/{id}/settings/workflow` | Get workflow config |
| `PATCH` | `/agents/{id}/settings/workflow` | Update workflow config |

### 3.5 Deployments API

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/deployments` | List deployments in space |
| `POST` | `/deployments` | Create deployment |
| `GET` | `/deployments/{id}` | Get deployment detail |
| `PATCH` | `/deployments/{id}` | Update deployment |
| `DELETE` | `/deployments/{id}` | Soft-delete deployment |
| `POST` | `/deployments/{id}/restore` | Restore deleted deployment |

### 3.6 Environments API

| Method | Endpoint | Description |
|--------|----------|-------------|
| `GET` | `/environments` | List all environments (global) |

---

## 4. DATA MODELS

### 4.1 Enums

```kotlin
// Session actual status (infrastructure state)
enum class ActualStatus {
    PROVISIONING,   // VM/pod being created
    STARTING,       // Daemon starting
    WORKING,        // Agent actively processing
    ONLINE,         // Agent ready and idle
    OFFLINE,        // Agent not running
    RETRYING,       // Attempting to recover
    FAILED,         // Unrecoverable error
    DELETING,       // Being deprovisioned
    TERMINATED,     // Fully removed
    MANUAL          // Manual provisioning mode
}

// Session desired status (user intent)
enum class DesiredStatus {
    ONLINE,   // User wants session running
    WORKING,  // Session actively processing
    OFFLINE,  // User paused session
    DELETED,  // User wants session removed
    NONE      // No specific intent
}

// TypeScript agent assistant status
enum class AssistantStatus {
    INITIALIZING,  // Claude SDK loading
    READY,         // Ready for prompts
    PROCESSING,    // Processing message
    STREAMING,     // Streaming response
    IDLE,          // Waiting for input
    ERROR,         // Error state
    SHUTDOWN       // Shutting down
}

// Message roles (extended for tool display)
enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM,
    TOOL,
    TOOL_USE,       // Tool invocation
    TOOL_RESULT,    // Tool output
    THINKING        // Extended thinking content
}

// Platform types
enum class PlatformType {
    TELEGRAM,
    GITHUB,
    SLACK,
    WEB,
    TEST,
    WORKFLOW,
    DAEMON
}

// AI assistant types
enum class AIAssistantType {
    CLAUDE,
    CODEX
}

// Artifact types
enum class ArtifactType {
    MARKDOWN,
    TEXT,
    CODE
}

// Provisioner types
enum class ProvisionerType {
    AGENTPOD,  // Kubernetes-based
    MANUAL     // User provisions manually
}

// Chunk types for streaming
enum class ChunkType {
    TEXT,              // Text content
    TOOL_CALL,         // Tool invocation
    TOOL_RESULT,       // Tool output
    THINKING,          // Extended thinking
    TURN_START,        // New assistant turn
    TURN_END,          // Turn completed
    TOOL_PROGRESS,     // Tool elapsed time
    TOOL_INPUT_COMPLETE // Full tool input
}
```

### 4.2 Session Models

```kotlin
// Session list item
data class AgentSession(
    val id: String,                           // UUID
    val workspaceId: String,                  // UUID
    val spaceId: String,                      // UUID
    val createdBy: String,                    // UUID
    val createdByName: String?,
    val name: String?,
    val deploymentId: String?,                // UUID
    val deploymentName: String?,
    val projectId: String?,                   // UUID
    val projectTitle: String?,
    val workItemId: String?,                  // UUID
    val workItemTitle: String?,
    val requiresConfiguration: Boolean,
    val configId: String?,                    // UUID
    val parentBlockId: String?,               // UUID
    val platformType: PlatformType,
    val platformConversationId: String,
    val aiAssistantType: AIAssistantType,
    val assistantSessionId: String?,
    val cwd: String?,
    val active: Boolean,
    val metadata: Map<String, Any>?,
    val startedAt: String,                    // ISO 8601 timestamp
    val endedAt: String?,
    // Status fields
    val actualStatus: ActualStatus,
    val desiredStatus: DesiredStatus,
    val persistent: Boolean,
    val lastHeartbeatAt: String?,
    val retryCount: Int,
    val assistantStatus: AssistantStatus?,
    val lastAssistantHeartbeatAt: String?
)

// Session detail (includes messages and deployment info)
data class AgentSessionDetail(
    // ... all SessionResponse fields ...
    val config: SessionConfig?,
    val messages: List<AgentSessionMessage>?,
    val artifactCount: Int,
    val deployment: SessionDeploymentInfo?,
    // Manual provisioner fields
    val machineToken: String?,
    val apiUrl: String,
    val bootstrapCommand: String?,
    val sshCommand: String?
)

// Create session request
data class SessionCreateRequest(
    val spaceId: String,                      // UUID, required
    val name: String,                         // 1-255 chars, required
    val deploymentId: String,                 // UUID, required
    val projectId: String? = null,
    val workItemId: String? = null,
    val configId: String? = null,
    val parentBlockId: String? = null,
    val platformType: PlatformType = PlatformType.WEB,
    val platformConversationId: String? = null,
    val aiAssistantType: AIAssistantType = AIAssistantType.CLAUDE,
    val cwd: String? = null,                  // max 500 chars
    val metadata: Map<String, Any>? = null,
    val desiredStatus: DesiredStatus = DesiredStatus.ONLINE,
    val persistent: Boolean = false,
    val provisionerTypeOverride: String? = null
)

// Update session request
data class SessionUpdateRequest(
    val name: String? = null,
    val deploymentId: String? = null,
    val projectId: String? = null,
    val workItemId: String? = null,
    val configId: String? = null,
    val parentBlockId: String? = null,
    val cwd: String? = null,
    val metadata: Map<String, Any>? = null,
    val desiredStatus: DesiredStatus? = null,
    val persistent: Boolean? = null
)

// Session list response
data class SessionListResponse(
    val items: List<AgentSession>,
    val total: Int,
    val page: Int,
    val limit: Int,
    val hasMore: Boolean
)
```

### 4.3 Message Models

```kotlin
data class AgentSessionMessage(
    val id: String,                           // UUID
    val sessionId: String,                    // UUID
    val role: MessageRole,
    val content: String?,
    val toolCalls: List<ToolCall>?,
    val toolResults: List<ToolResult>?,
    val tokenCount: Int?,
    val model: String?,
    val finishReason: String?,
    val sequenceNumber: Int,
    val createdAt: String                     // ISO 8601 with microseconds
)

data class ToolCall(
    val id: String,
    val name: String,
    val input: Map<String, Any>,
    val result: String?
)

data class ToolResult(
    val toolUseId: String,                    // Links to ToolCall.id
    val content: String?
)

data class MessageCreateRequest(
    val role: MessageRole,
    val content: String?,                     // max 100,000 chars
    val toolCalls: List<Map<String, Any>>? = null,
    val toolResults: List<Map<String, Any>>? = null,
    val model: String? = null                 // max 100 chars
)
```

### 4.4 Agent Models

```kotlin
data class Agent(
    val id: String,                           // UUID (block ID)
    val workspaceId: String,
    val spaceId: String,
    val name: String,                         // First name, max 255
    val surname: String,                      // Last name, max 255
    val description: String?,                 // max 5000
    val systemPrompt: String?,                // Markdown, max 10000
    val workflowConfig: Map<String, Any>?,    // Deprecated
    val settings: AgentSettings?,
    val linkedUserId: String,                 // UUID
    val createdAt: String,
    val updatedAt: String,
    val createdById: String?,
    val updatedById: String?,
    val repository: AgentRepository?,
    val installPath: String?,
    val installCommand: String?,
    val runCommand: String?
)

data class AgentSettings(
    val repository: AgentRepository?,
    val commands: AgentCommands?,
    val workflow: AgentWorkflow?,
    val custom: Map<String, Any>?
)

data class AgentRepository(
    val enabled: Boolean,
    val provider: String,                     // "gitea" or "remote"
    val providerRepoId: Int?,
    val name: String,
    val httpUrl: String,
    val sshUrl: String?,
    val htmlUrl: String?,
    val orgName: String?,
    val branch: String,
    val defaultBranch: String?,
    val createdAt: String
)

data class AgentCommands(
    val installPath: String?,
    val installCommand: String?,
    val runCommand: String?
)

data class AgentWorkflow(
    val enabled: Boolean,
    val triggers: List<Any>,
    val actions: List<Any>
)

data class AgentCreateRequest(
    val spaceId: String,
    val name: String,
    val surname: String,
    val description: String? = null,
    val systemPrompt: String? = null,
    val workflowConfig: Map<String, Any>? = null
)

data class AgentListResponse(
    val agents: List<AgentListItem>,
    val total: Int,
    val limit: Int,
    val offset: Int
)

data class AgentListItem(
    val id: String,
    val name: String,
    val surname: String,
    val description: String?,
    val createdAt: String,
    val linkedUserId: String
)
```

### 4.5 Deployment Models

```kotlin
data class Deployment(
    val id: String,
    val workspaceId: String,
    val spaceId: String,
    val name: String,
    val agentId: String,
    val agentName: String?,
    val agentExists: Boolean,
    val provisionerType: String,
    val templateId: String?,
    val templateName: String?,
    val configId: String?,
    val configName: String?,
    val apikeyId: String?,
    val apikeyName: String?,
    val environmentId: String,
    val environment: Environment,
    val ownerId: String,
    val ownerName: String?,
    val ownerActive: Boolean,
    val createdBy: String,
    val createdAt: String,
    val updatedAt: String,
    val deletedAt: String?
)

data class Environment(
    val id: String,
    val name: String,
    val description: String?,
    val displayOrder: Int
)

data class DeploymentCreateRequest(
    val spaceId: String,
    val name: String,                         // 1-255 chars
    val agentId: String,
    val provisionerType: ProvisionerType = ProvisionerType.AGENTPOD,
    val templateId: String? = null,
    val configId: String? = null,
    val apikeyId: String? = null,
    val environmentId: String,
    val ownerId: String
)

data class DeploymentListResponse(
    val deployments: List<Deployment>,
    val total: Int,
    val limit: Int,
    val offset: Int
)
```

### 4.6 Artifact Models

```kotlin
data class Artifact(
    val id: String,
    val sessionId: String,
    val artifactType: ArtifactType,
    val filename: String,
    val content: Map<String, Any>,
    val metadata: Map<String, Any>?,
    val createdAt: String
)

data class ArtifactContent(
    val type: ArtifactType,
    val filename: String,
    val content: String,                      // max 1MB
    val metadata: Map<String, Any>?
)
```

---

## 5. REAL-TIME STREAMING

### 5.1 WebSocket Connection

**Endpoint**: `wss://{host}/ws/agents/{workspace_id}`

**Authentication**: Bearer token in connection URL or Authorization header

```kotlin
// WebSocket connection setup
val wsUrl = "$baseWsUrl/ws/agents/$workspaceId?token=$accessToken"

// Or with header authentication
val request = Request.Builder()
    .url("$baseWsUrl/ws/agents/$workspaceId")
    .addHeader("Authorization", "Bearer $accessToken")
    .build()
```

### 5.2 Broadcast Message Types

All broadcasts share a common structure:

```kotlin
sealed class AgentBroadcast {
    abstract val sessionId: String
    abstract val workspaceId: String
    abstract val timestamp: String
}

// Status broadcast - session lifecycle updates
data class StatusBroadcast(
    override val sessionId: String,
    override val workspaceId: String,
    override val timestamp: String,
    val actualStatus: ActualStatus,
    val desiredStatus: DesiredStatus,
    val assistantStatus: AssistantStatus,
    val taskDescription: String?,
    val progressPercent: Int?,
    val lastHeartbeatAt: String?,
    val lastAssistantHeartbeatAt: String?,
    val retryCount: Int
) : AgentBroadcast()

// Message broadcast - complete persisted message
data class MessageBroadcast(
    val type: String = "message",
    override val sessionId: String,
    override val workspaceId: String,
    override val timestamp: String,
    val messageId: String,
    val role: MessageRole,
    val content: String?,
    val toolCalls: List<ToolCall>?,
    val toolResults: List<ToolResult>?,
    val model: String?,
    val tokenCount: Int?
) : AgentBroadcast()

// Chunk broadcast - streaming content
data class ChunkBroadcast(
    val type: String = "chunk",
    override val sessionId: String,
    override val workspaceId: String,
    override val timestamp: String,
    val traceId: String?,
    val chunkType: ChunkType,
    val content: String?,
    val toolName: String?,
    val toolInput: Map<String, Any>?,
    val toolUseId: String?,
    val elapsedSeconds: Double?,
    val isFinal: Boolean
) : AgentBroadcast()
```

### 5.3 NATS Subjects Reference

| Subject Pattern | Direction | Description |
|-----------------|-----------|-------------|
| `agents.status.{session_id}` | Daemon -> Manager | CLI status reports |
| `agents.assistant.{session_id}.status` | Daemon -> Manager | Assistant status updates |
| `agents.assistant.{session_id}.heartbeat` | Daemon -> Manager | Assistant heartbeats |
| `agents.assistant.{session_id}.session_event` | Daemon -> Manager | Session lifecycle events |
| `agents.messages.{session_id}.chunk` | Daemon -> Manager | Streaming chunks |
| `agents.messages.{session_id}.complete` | Daemon -> Manager | Complete messages |
| `agents.broadcast.{workspace_id}` | Manager -> Frontends | All broadcast types |
| `agents.provision` | Backend -> Manager | Provisioning request |
| `agents.deprovision` | Backend -> Manager | Deprovisioning request |

### 5.4 Chunk Handling

```kotlin
class ChunkAccumulator {
    private val textContent = StringBuilder()
    private val toolCalls = mutableMapOf<String, ToolCallState>()

    fun processChunk(chunk: ChunkBroadcast) {
        when (chunk.chunkType) {
            ChunkType.TEXT -> {
                textContent.append(chunk.content ?: "")
            }
            ChunkType.TOOL_CALL -> {
                chunk.toolUseId?.let { id ->
                    toolCalls[id] = ToolCallState(
                        name = chunk.toolName ?: "",
                        input = chunk.toolInput ?: emptyMap(),
                        status = ToolStatus.RUNNING
                    )
                }
            }
            ChunkType.TOOL_RESULT -> {
                chunk.toolUseId?.let { id ->
                    toolCalls[id]?.let {
                        it.result = chunk.content
                        it.status = ToolStatus.COMPLETED
                    }
                }
            }
            ChunkType.TOOL_PROGRESS -> {
                chunk.toolUseId?.let { id ->
                    toolCalls[id]?.elapsedSeconds = chunk.elapsedSeconds
                }
            }
            ChunkType.THINKING -> {
                // Handle extended thinking content
            }
            ChunkType.TURN_START -> {
                // New assistant turn beginning
                clearAccumulatedContent()
            }
            ChunkType.TURN_END -> {
                // Turn completed, finalize display
            }
            ChunkType.TOOL_INPUT_COMPLETE -> {
                // Full tool input available
                chunk.toolUseId?.let { id ->
                    toolCalls[id]?.input = chunk.toolInput ?: emptyMap()
                }
            }
        }
    }

    fun getStreamingText(): String = textContent.toString()

    fun getToolCalls(): List<ToolCallState> = toolCalls.values.toList()

    fun clearAccumulatedContent() {
        textContent.clear()
        toolCalls.clear()
    }
}

data class ToolCallState(
    val name: String,
    var input: Map<String, Any>,
    var result: String? = null,
    var status: ToolStatus = ToolStatus.PENDING,
    var elapsedSeconds: Double? = null
)

enum class ToolStatus {
    PENDING, RUNNING, COMPLETED, ERROR
}
```

### 5.5 Message Ordering

Messages are ordered by `created_at` timestamp (ISO 8601 with microsecond precision):

```kotlin
// Compare timestamps lexicographically for correct ordering
messages.sortedBy { it.createdAt }

// Note: sequence_number is deprecated for ordering
// Timestamps have microsecond precision to guarantee uniqueness
```

---

## 6. SESSION LIFECYCLE

### 6.1 Session Creation Flow

```
1. User creates session via UI
   |
   v
2. Android sends POST /sessions
   |
   v
3. Backend validates request
   - Checks space permissions
   - Validates deployment exists
   - Generates session ID and conversation ID
   |
   v
4. Backend stores session (actual_status: "provisioning")
   |
   v
5. Backend publishes to agents.provision
   |
   v
6. Agent-Manager receives request
   - Generates machine_token
   - Prepares provisioning request
   |
   v
7. Agent-Manager publishes to cloud.provision.request
   |
   v
8. Cloud-Manager creates AgentPod
   - Allocates VM/container
   - Injects startup command
   |
   v
9. Cloud-Manager responds via cloud.provision.response
   |
   v
10. Agent-Manager updates session (actual_status: "starting")
    - Broadcasts StatusBroadcast to workspace
    |
    v
11. Go Daemon starts on AgentPod
    - Connects to NATS
    - Starts TypeScript agent
    |
    v
12. Agent sends session_event (event: "created")
    |
    v
13. Agent-Manager updates (assistant_status: "initializing")
    |
    v
14. Agent ready, sends heartbeat (assistant_status: "ready")
    |
    v
15. Session fully online (actual_status: "online", assistant_status: "ready")
```

### 6.2 Provisioning States

```
             +-------------+
             |   Created   |
             +------+------+
                    |
                    v
           +--------+--------+
           |  PROVISIONING   |  (VM/Pod being created)
           +--------+--------+
                    |
          +---------+---------+
          |                   |
          v                   v
    +-----+-----+       +-----+------+
    |  STARTING |       |   FAILED   |
    +-----+-----+       +------------+
          |                   ^
          v                   |
    +-----+-----+             |
    |   ONLINE  +-------------+
    +-----+-----+   (retry)
          |
          v
    +-----+-----+
    |  WORKING  |  (processing message)
    +-----+-----+
          |
          v
    +-----+-----+
    |  OFFLINE  |
    +-----+-----+
          |
          v
    +-----+-----+
    |  DELETING |
    +-----+-----+
          |
          v
    +-----+------+
    | TERMINATED |
    +------------+
```

### 6.3 Heartbeat Monitoring

- **Infrastructure heartbeat**: Every 30 seconds from Go daemon
- **Assistant heartbeat**: Every 30 seconds from TypeScript agent
- **Stale threshold**: 90 seconds without heartbeat
- **Retry behavior**: Up to 3 retries with exponential backoff

```kotlin
// Display heartbeat status
val heartbeatStale = lastHeartbeatAt?.let { timestamp ->
    val elapsed = Duration.between(
        Instant.parse(timestamp),
        Instant.now()
    )
    elapsed > Duration.ofSeconds(90)
} ?: true
```

### 6.4 Auto-cleanup Behavior

- **Non-persistent sessions**: Cleaned up after 1 hour of inactivity
- **Persistent sessions**: Never auto-cleaned
- **Failed sessions**: Retained for 24 hours for debugging
- **Cleanup triggers**: Session end, user delete, inactivity timeout

---

## 7. ANDROID IMPLEMENTATION GUIDE

### 7.1 Recommended Package Structure

```
com.daylink.app.feature.agents/
├── data/
│   ├── api/
│   │   ├── AgentsApi.kt           // Retrofit interface
│   │   └── AgentsApiModels.kt     // API DTOs
│   ├── db/
│   │   ├── entity/
│   │   │   ├── AgentSessionEntity.kt
│   │   │   ├── AgentEntity.kt
│   │   │   ├── DeploymentEntity.kt
│   │   │   └── MessageEntity.kt
│   │   └── dao/
│   │       ├── AgentSessionDao.kt
│   │       ├── AgentDao.kt
│   │       └── MessageDao.kt
│   ├── repository/
│   │   ├── AgentSessionRepository.kt
│   │   ├── AgentRepository.kt
│   │   └── DeploymentRepository.kt
│   └── websocket/
│       ├── AgentWebSocketManager.kt
│       └── BroadcastParser.kt
├── domain/
│   ├── model/
│   │   ├── AgentSession.kt
│   │   ├── Agent.kt
│   │   ├── Message.kt
│   │   └── Deployment.kt
│   ├── usecase/
│   │   ├── CreateSessionUseCase.kt
│   │   ├── SendMessageUseCase.kt
│   │   ├── LoadMessagesUseCase.kt
│   │   └── ObserveSessionStatusUseCase.kt
│   └── repository/
│       └── IAgentSessionRepository.kt
├── ui/
│   ├── sessions/
│   │   ├── SessionsScreen.kt
│   │   ├── SessionsViewModel.kt
│   │   └── components/
│   │       ├── SessionCard.kt
│   │       ├── SessionStatusBadge.kt
│   │       └── CreateSessionDialog.kt
│   ├── conversation/
│   │   ├── ConversationScreen.kt
│   │   ├── ConversationViewModel.kt
│   │   └── components/
│   │       ├── MessageBubble.kt
│   │       ├── StreamingMessage.kt
│   │       ├── ToolCard.kt
│   │       ├── ThinkingCard.kt
│   │       └── MessageInput.kt
│   ├── agents/
│   │   ├── AgentsScreen.kt
│   │   ├── AgentsViewModel.kt
│   │   ├── AgentDetailScreen.kt
│   │   └── components/
│   │       ├── AgentCard.kt
│   │       └── AgentSettingsForm.kt
│   └── deployments/
│       ├── DeploymentsScreen.kt
│       ├── DeploymentsViewModel.kt
│       └── components/
│           ├── DeploymentCard.kt
│           └── CreateDeploymentDialog.kt
└── di/
    └── AgentsModule.kt            // Hilt module
```

### 7.2 Retrofit API Interface

```kotlin
interface AgentsApi {
    companion object {
        const val BASE_PATH = "api/v1/applications/agents"
    }

    // Sessions
    @GET("$BASE_PATH/sessions")
    suspend fun getSessions(
        @Query("space_id") spaceId: String,
        @Query("show_all") showAll: Boolean? = null,
        @Query("active") active: Boolean? = null,
        @Query("platform_type") platformType: String? = null,
        @Query("page") page: Int = 1,
        @Query("limit") limit: Int = 20
    ): Response<SessionListResponse>

    @POST("$BASE_PATH/sessions")
    suspend fun createSession(
        @Body request: SessionCreateRequest
    ): Response<SessionResponse>

    @GET("$BASE_PATH/sessions/{id}")
    suspend fun getSession(
        @Path("id") sessionId: String,
        @Query("include_messages") includeMessages: Boolean? = null,
        @Query("message_limit") messageLimit: Int? = null
    ): Response<SessionDetailResponse>

    @PATCH("$BASE_PATH/sessions/{id}")
    suspend fun updateSession(
        @Path("id") sessionId: String,
        @Body request: SessionUpdateRequest
    ): Response<SessionResponse>

    @DELETE("$BASE_PATH/sessions/{id}")
    suspend fun deleteSession(
        @Path("id") sessionId: String
    ): Response<Unit>

    @POST("$BASE_PATH/sessions/{id}/end")
    suspend fun endSession(
        @Path("id") sessionId: String
    ): Response<SessionResponse>

    @POST("$BASE_PATH/sessions/{id}/retry")
    suspend fun retrySession(
        @Path("id") sessionId: String
    ): Response<SessionResponse>

    @PATCH("$BASE_PATH/sessions/{id}/persistent")
    suspend fun togglePersistent(
        @Path("id") sessionId: String,
        @Query("persistent") persistent: Boolean
    ): Response<SessionResponse>

    // Messages
    @POST("$BASE_PATH/sessions/{id}/messages")
    suspend fun sendMessage(
        @Path("id") sessionId: String,
        @Body request: MessageCreateRequest
    ): Response<MessageResponse>

    @GET("$BASE_PATH/sessions/{id}/messages")
    suspend fun getMessages(
        @Path("id") sessionId: String,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): Response<List<MessageResponse>>

    // Agents
    @GET("$BASE_PATH/agents")
    suspend fun getAgents(
        @Query("space_id") spaceId: String,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): Response<AgentListResponse>

    @POST("$BASE_PATH/agents")
    suspend fun createAgent(
        @Body request: AgentCreateRequest
    ): Response<AgentResponse>

    @GET("$BASE_PATH/agents/{id}")
    suspend fun getAgent(
        @Path("id") agentId: String
    ): Response<AgentResponse>

    @PATCH("$BASE_PATH/agents/{id}")
    suspend fun updateAgent(
        @Path("id") agentId: String,
        @Body request: AgentUpdateRequest
    ): Response<AgentResponse>

    @DELETE("$BASE_PATH/agents/{id}")
    suspend fun deleteAgent(
        @Path("id") agentId: String
    ): Response<Unit>

    // Deployments
    @GET("$BASE_PATH/deployments")
    suspend fun getDeployments(
        @Query("space_id") spaceId: String,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0,
        @Query("include_deleted") includeDeleted: Boolean = false
    ): Response<DeploymentListResponse>

    @POST("$BASE_PATH/deployments")
    suspend fun createDeployment(
        @Body request: DeploymentCreateRequest
    ): Response<DeploymentResponse>

    @GET("$BASE_PATH/deployments/{id}")
    suspend fun getDeployment(
        @Path("id") deploymentId: String
    ): Response<DeploymentResponse>

    @PATCH("$BASE_PATH/deployments/{id}")
    suspend fun updateDeployment(
        @Path("id") deploymentId: String,
        @Body request: DeploymentUpdateRequest
    ): Response<DeploymentResponse>

    @DELETE("$BASE_PATH/deployments/{id}")
    suspend fun deleteDeployment(
        @Path("id") deploymentId: String
    ): Response<Unit>

    @POST("$BASE_PATH/deployments/{id}/restore")
    suspend fun restoreDeployment(
        @Path("id") deploymentId: String
    ): Response<DeploymentResponse>

    // Environments
    @GET("$BASE_PATH/environments")
    suspend fun getEnvironments(): Response<EnvironmentListResponse>
}
```

### 7.3 Room Database Entities

```kotlin
@Entity(tableName = "agent_sessions")
data class AgentSessionEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "workspace_id")
    val workspaceId: String,

    @ColumnInfo(name = "space_id")
    val spaceId: String,

    @ColumnInfo(name = "name")
    val name: String?,

    @ColumnInfo(name = "deployment_id")
    val deploymentId: String?,

    @ColumnInfo(name = "deployment_name")
    val deploymentName: String?,

    @ColumnInfo(name = "actual_status")
    val actualStatus: String,

    @ColumnInfo(name = "desired_status")
    val desiredStatus: String,

    @ColumnInfo(name = "assistant_status")
    val assistantStatus: String?,

    @ColumnInfo(name = "active")
    val active: Boolean,

    @ColumnInfo(name = "persistent")
    val persistent: Boolean,

    @ColumnInfo(name = "started_at")
    val startedAt: String,

    @ColumnInfo(name = "ended_at")
    val endedAt: String?,

    @ColumnInfo(name = "last_heartbeat_at")
    val lastHeartbeatAt: String?,

    @ColumnInfo(name = "created_by")
    val createdBy: String,

    @ColumnInfo(name = "created_by_name")
    val createdByName: String?,

    @ColumnInfo(name = "updated_at")
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "agent_session_messages",
    foreignKeys = [
        ForeignKey(
            entity = AgentSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["session_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("session_id")]
)
data class AgentSessionMessageEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,

    @ColumnInfo(name = "session_id")
    val sessionId: String,

    @ColumnInfo(name = "role")
    val role: String,

    @ColumnInfo(name = "content")
    val content: String?,

    @ColumnInfo(name = "tool_calls")
    val toolCalls: String?,  // JSON serialized

    @ColumnInfo(name = "tool_results")
    val toolResults: String?,  // JSON serialized

    @ColumnInfo(name = "token_count")
    val tokenCount: Int?,

    @ColumnInfo(name = "model")
    val model: String?,

    @ColumnInfo(name = "sequence_number")
    val sequenceNumber: Int,

    @ColumnInfo(name = "created_at")
    val createdAt: String,  // ISO 8601 with microseconds

    @ColumnInfo(name = "synced")
    val synced: Boolean = false
)
```

### 7.4 Room DAOs

```kotlin
@Dao
interface AgentSessionDao {
    @Query("SELECT * FROM agent_sessions WHERE space_id = :spaceId ORDER BY started_at DESC")
    fun getSessionsBySpace(spaceId: String): Flow<List<AgentSessionEntity>>

    @Query("SELECT * FROM agent_sessions WHERE id = :sessionId")
    fun getSession(sessionId: String): Flow<AgentSessionEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: AgentSessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(sessions: List<AgentSessionEntity>)

    @Update
    suspend fun updateSession(session: AgentSessionEntity)

    @Query("UPDATE agent_sessions SET actual_status = :status WHERE id = :sessionId")
    suspend fun updateActualStatus(sessionId: String, status: String)

    @Query("UPDATE agent_sessions SET assistant_status = :status WHERE id = :sessionId")
    suspend fun updateAssistantStatus(sessionId: String, status: String)

    @Query("DELETE FROM agent_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)
}

@Dao
interface AgentSessionMessageDao {
    @Query("""
        SELECT * FROM agent_session_messages
        WHERE session_id = :sessionId
        ORDER BY created_at ASC
    """)
    fun getMessagesBySession(sessionId: String): Flow<List<AgentSessionMessageEntity>>

    @Query("""
        SELECT * FROM agent_session_messages
        WHERE session_id = :sessionId
        ORDER BY created_at DESC
        LIMIT :limit OFFSET :offset
    """)
    suspend fun getMessagesPaginated(
        sessionId: String,
        limit: Int,
        offset: Int
    ): List<AgentSessionMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: AgentSessionMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<AgentSessionMessageEntity>)

    @Query("DELETE FROM agent_session_messages WHERE session_id = :sessionId")
    suspend fun deleteMessagesBySession(sessionId: String)

    @Query("SELECT COUNT(*) FROM agent_session_messages WHERE session_id = :sessionId")
    suspend fun getMessageCount(sessionId: String): Int
}
```

### 7.5 ViewModel Pattern

```kotlin
@HiltViewModel
class ConversationViewModel @Inject constructor(
    private val agentSessionRepository: AgentSessionRepository,
    private val sendMessageUseCase: SendMessageUseCase,
    private val webSocketManager: AgentWebSocketManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val sessionId: String = savedStateHandle["sessionId"]!!

    // UI State
    private val _messages = MutableStateFlow<List<MessageUiModel>>(emptyList())
    val messages: StateFlow<List<MessageUiModel>> = _messages.asStateFlow()

    private val _streamingContent = MutableStateFlow<StreamingState?>(null)
    val streamingContent: StateFlow<StreamingState?> = _streamingContent.asStateFlow()

    private val _sessionStatus = MutableStateFlow<SessionStatus?>(null)
    val sessionStatus: StateFlow<SessionStatus?> = _sessionStatus.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isSending = MutableStateFlow(false)
    val isSending: StateFlow<Boolean> = _isSending.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    // Chunk accumulator for streaming
    private val chunkAccumulator = ChunkAccumulator()

    init {
        loadSession()
        observeMessages()
        observeWebSocket()
    }

    private fun loadSession() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val detail = agentSessionRepository.getSessionDetail(sessionId)
                _sessionStatus.value = SessionStatus(
                    actualStatus = detail.actualStatus,
                    assistantStatus = detail.assistantStatus,
                    lastHeartbeatAt = detail.lastHeartbeatAt
                )
            } catch (e: Exception) {
                _error.value = e.message
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun observeMessages() {
        viewModelScope.launch {
            agentSessionRepository.getMessages(sessionId)
                .collect { messages ->
                    _messages.value = messages.map { it.toUiModel() }
                }
        }
    }

    private fun observeWebSocket() {
        viewModelScope.launch {
            webSocketManager.broadcasts
                .filter { it.sessionId == sessionId }
                .collect { broadcast ->
                    when (broadcast) {
                        is StatusBroadcast -> handleStatusBroadcast(broadcast)
                        is ChunkBroadcast -> handleChunkBroadcast(broadcast)
                        is MessageBroadcast -> handleMessageBroadcast(broadcast)
                    }
                }
        }
    }

    private fun handleStatusBroadcast(broadcast: StatusBroadcast) {
        _sessionStatus.value = SessionStatus(
            actualStatus = broadcast.actualStatus,
            assistantStatus = broadcast.assistantStatus,
            lastHeartbeatAt = broadcast.lastHeartbeatAt
        )
    }

    private fun handleChunkBroadcast(broadcast: ChunkBroadcast) {
        chunkAccumulator.processChunk(broadcast)
        _streamingContent.value = StreamingState(
            text = chunkAccumulator.getStreamingText(),
            toolCalls = chunkAccumulator.getToolCalls(),
            isFinal = broadcast.isFinal
        )

        if (broadcast.isFinal) {
            chunkAccumulator.clearAccumulatedContent()
        }
    }

    private fun handleMessageBroadcast(broadcast: MessageBroadcast) {
        // Clear streaming state since final message arrived
        _streamingContent.value = null
        chunkAccumulator.clearAccumulatedContent()

        // Message will be picked up by observeMessages flow
    }

    fun sendMessage(content: String) {
        viewModelScope.launch {
            _isSending.value = true
            _error.value = null

            try {
                sendMessageUseCase(
                    sessionId = sessionId,
                    content = content,
                    role = MessageRole.USER
                )
            } catch (e: Exception) {
                _error.value = e.message
            } finally {
                _isSending.value = false
            }
        }
    }

    fun retrySession() {
        viewModelScope.launch {
            try {
                agentSessionRepository.retrySession(sessionId)
            } catch (e: Exception) {
                _error.value = e.message
            }
        }
    }

    fun clearError() {
        _error.value = null
    }
}

data class SessionStatus(
    val actualStatus: ActualStatus,
    val assistantStatus: AssistantStatus?,
    val lastHeartbeatAt: String?
)

data class StreamingState(
    val text: String,
    val toolCalls: List<ToolCallState>,
    val isFinal: Boolean
)
```

### 7.6 Compose UI Components

```kotlin
@Composable
fun ConversationScreen(
    viewModel: ConversationViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit
) {
    val messages by viewModel.messages.collectAsState()
    val streamingContent by viewModel.streamingContent.collectAsState()
    val sessionStatus by viewModel.sessionStatus.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isSending by viewModel.isSending.collectAsState()
    val error by viewModel.error.collectAsState()

    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Auto-scroll to bottom on new messages
    LaunchedEffect(messages.size, streamingContent) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Agent Session") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                },
                actions = {
                    sessionStatus?.let { status ->
                        SessionStatusBadge(status)
                    }
                }
            )
        },
        bottomBar = {
            MessageInputBar(
                value = inputText,
                onValueChange = { inputText = it },
                onSend = {
                    if (inputText.isNotBlank()) {
                        viewModel.sendMessage(inputText)
                        inputText = ""
                    }
                },
                enabled = !isSending && sessionStatus?.actualStatus == ActualStatus.ONLINE,
                isSending = isSending
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { message ->
                MessageItem(message = message)
            }

            // Show streaming content
            streamingContent?.let { streaming ->
                item {
                    StreamingMessageItem(streaming)
                }
            }
        }

        // Error snackbar
        error?.let { errorMessage ->
            Snackbar(
                action = {
                    TextButton(onClick = { viewModel.clearError() }) {
                        Text("Dismiss")
                    }
                }
            ) {
                Text(errorMessage)
            }
        }
    }
}

@Composable
fun MessageItem(message: MessageUiModel) {
    when (message.role) {
        MessageRole.USER -> UserMessageBubble(message)
        MessageRole.ASSISTANT -> AssistantMessageBubble(message)
        MessageRole.TOOL_USE -> ToolCard(message)
        MessageRole.THINKING -> ThinkingCard(message)
        MessageRole.SYSTEM -> SystemMessage(message)
        else -> {} // Skip tool_result as it's paired with tool_use
    }
}

@Composable
fun UserMessageBubble(message: MessageUiModel) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .background(
                            color = Color(0xFFFF9800),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "U",
                        fontSize = 10.sp,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = message.content ?: "",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
fun AssistantMessageBubble(message: MessageUiModel) {
    Column(modifier = Modifier.fillMaxWidth()) {
        MarkdownText(
            markdown = message.content ?: "",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun ToolCard(message: MessageUiModel) {
    val toolCall = message.toolCalls?.firstOrNull()
    val toolResult = message.pairedToolResult

    var expanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Tool header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.clickable { expanded = !expanded }
            ) {
                Icon(
                    imageVector = when (toolCall?.name) {
                        "Bash" -> Icons.Default.Terminal
                        "Edit", "Write" -> Icons.Default.Edit
                        "Read" -> Icons.Default.Description
                        "Grep" -> Icons.Default.Search
                        else -> Icons.Default.Build
                    },
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )

                Text(
                    text = toolCall?.name ?: "Tool",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )

                Spacer(Modifier.weight(1f))

                // Status indicator
                if (toolResult != null) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Completed",
                        tint = Color.Green,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                }

                Icon(
                    imageVector = if (expanded)
                        Icons.Default.ExpandLess
                    else
                        Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand"
                )
            }

            // Expandable content
            AnimatedVisibility(visible = expanded) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    // Input
                    toolCall?.input?.let { input ->
                        Text(
                            text = "Input:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = formatToolInput(input),
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }

                    // Output
                    toolResult?.content?.let { output ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Output:",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surface
                        ) {
                            Text(
                                text = output,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .horizontalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StreamingMessageItem(streaming: StreamingState) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Streaming text
        if (streaming.text.isNotEmpty()) {
            MarkdownText(
                markdown = streaming.text,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        // Active tool calls
        streaming.toolCalls.forEach { toolCall ->
            StreamingToolCard(toolCall)
        }
    }
}

@Composable
fun StreamingToolCard(toolCall: ToolCallState) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Spinner for running tools
            if (toolCall.status == ToolStatus.RUNNING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp
                )
            }

            Text(
                text = toolCall.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )

            // Elapsed time
            toolCall.elapsedSeconds?.let { elapsed ->
                Text(
                    text = "${elapsed.toInt()}s",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun SessionStatusBadge(status: SessionStatus) {
    val (color, text) = when (status.actualStatus) {
        ActualStatus.ONLINE -> Color.Green to "Online"
        ActualStatus.WORKING -> Color.Blue to "Working"
        ActualStatus.PROVISIONING -> Color.Yellow to "Starting"
        ActualStatus.STARTING -> Color.Yellow to "Starting"
        ActualStatus.OFFLINE -> Color.Gray to "Offline"
        ActualStatus.FAILED -> Color.Red to "Failed"
        ActualStatus.RETRYING -> Color.Orange to "Retrying"
        else -> Color.Gray to status.actualStatus.name
    }

    Surface(
        shape = RoundedCornerShape(4.dp),
        color = color.copy(alpha = 0.2f)
    ) {
        Text(
            text = text,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
```

### 7.7 WebSocket Integration

```kotlin
@Singleton
class AgentWebSocketManager @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val tokenStorage: SecureTokenStorage,
    private val serverConfig: ServerConfig,
    @ApplicationScope private val scope: CoroutineScope
) {
    private var webSocket: WebSocket? = null
    private val gson = Gson()

    private val _broadcasts = MutableSharedFlow<AgentBroadcast>(
        replay = 0,
        extraBufferCapacity = 100,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val broadcasts: SharedFlow<AgentBroadcast> = _broadcasts.asSharedFlow()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private var currentWorkspaceId: String? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempts = 0
    private val maxReconnectAttempts = 5

    fun connect(workspaceId: String) {
        if (currentWorkspaceId == workspaceId && webSocket != null) {
            return
        }

        disconnect()
        currentWorkspaceId = workspaceId

        val token = tokenStorage.getAccessToken() ?: run {
            _connectionState.value = ConnectionState.Error("No auth token")
            return
        }

        val url = "${serverConfig.wsBaseUrl}/ws/agents/$workspaceId?token=$token"
        val request = Request.Builder()
            .url(url)
            .build()

        _connectionState.value = ConnectionState.Connecting

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _connectionState.value = ConnectionState.Connected
                reconnectAttempts = 0
                Timber.d("Agent WebSocket connected for workspace $workspaceId")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch {
                    parseBroadcast(text)?.let { broadcast ->
                        _broadcasts.emit(broadcast)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Timber.e(t, "Agent WebSocket error")
                _connectionState.value = ConnectionState.Error(t.message ?: "Connection failed")
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Timber.d("Agent WebSocket closed: $code $reason")
                _connectionState.value = ConnectionState.Disconnected
                if (code != 1000) {
                    scheduleReconnect()
                }
            }
        })
    }

    private fun parseBroadcast(json: String): AgentBroadcast? {
        return try {
            val jsonObject = JsonParser.parseString(json).asJsonObject
            val type = jsonObject.get("type")?.asString

            when (type) {
                "chunk" -> gson.fromJson(json, ChunkBroadcast::class.java)
                "message" -> gson.fromJson(json, MessageBroadcast::class.java)
                else -> {
                    // Status broadcast doesn't have a "type" field
                    if (jsonObject.has("actual_status")) {
                        gson.fromJson(json, StatusBroadcast::class.java)
                    } else null
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to parse broadcast: $json")
            null
        }
    }

    private fun scheduleReconnect() {
        if (reconnectAttempts >= maxReconnectAttempts) {
            _connectionState.value = ConnectionState.Error("Max reconnect attempts reached")
            return
        }

        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val delay = (2.0.pow(reconnectAttempts) * 1000).toLong().coerceAtMost(30000)
            reconnectAttempts++

            Timber.d("Scheduling reconnect in ${delay}ms (attempt $reconnectAttempts)")
            delay(delay)

            currentWorkspaceId?.let { connect(it) }
        }
    }

    fun disconnect() {
        reconnectJob?.cancel()
        webSocket?.close(1000, "User disconnected")
        webSocket = null
        currentWorkspaceId = null
        _connectionState.value = ConnectionState.Disconnected
    }

    sealed class ConnectionState {
        object Disconnected : ConnectionState()
        object Connecting : ConnectionState()
        object Connected : ConnectionState()
        data class Error(val message: String) : ConnectionState()
    }
}
```

---

## 8. UI/UX REQUIREMENTS

### 8.1 Sessions List (Sidebar Equivalent)

**Components:**
- Session cards showing: name, deployment, status badge, last activity
- Status filters: All, Active, Failed
- Create session FAB
- Pull-to-refresh
- Swipe actions: Delete, Retry (for failed)

**Status Visual Indicators:**
| Status | Color | Icon |
|--------|-------|------|
| Online | Green | Check circle |
| Working | Blue | Loading spinner |
| Provisioning/Starting | Yellow | Hourglass |
| Failed | Red | Error icon |
| Offline | Gray | Circle outline |
| Retrying | Orange | Refresh |

### 8.2 Chat Conversation View

**Layout:**
- Messages in scrollable list with date separators
- User messages: Right-aligned, pill shape, orange avatar
- Assistant messages: Left-aligned, full width, markdown rendered
- Tool cards: Expandable dark surface cards
- Thinking: Collapsible purple-tinted section
- Message input bar fixed at bottom with send button

**Message Types Display:**
| Role | Display |
|------|---------|
| user | Right-aligned pill with avatar |
| assistant | Full-width markdown content |
| tool_use | Collapsible tool card with input |
| tool_result | Paired inside tool_use card |
| thinking | Collapsible purple section |
| system | Centered muted text |

### 8.3 Streaming Message Display

- Typewriter effect for text content
- Tool cards appear as tool_call chunks arrive
- Progress indicator with elapsed time for running tools
- Green checkmark when tool_result arrives
- Auto-scroll to bottom (disable on manual scroll up)

### 8.4 Agent Settings

**Tabs/Sections:**
1. General: Name, surname, description
2. System Prompt: Markdown editor
3. Repository: Git config (Gitea or Remote)
4. Commands: Install path, install command, run command

### 8.5 Deployment Configuration

**Form Fields:**
- Name (required)
- Agent selector (required)
- Environment selector (required)
- Owner selector (required)
- Provisioner type: AgentPod or Manual
- Template, Config, API Key (for AgentPod)

---

## 9. TESTING CONSIDERATIONS

### 9.1 Test Accounts

| Account | Purpose |
|---------|---------|
| `accounts@daylink.ai` | Primary E2E testing |
| `test@daylink.ai` | Secondary testing |

### 9.2 Mock Data Patterns

```kotlin
object AgentTestData {
    val mockSession = AgentSession(
        id = "123e4567-e89b-12d3-a456-426614174000",
        workspaceId = "ws-123",
        spaceId = "space-456",
        name = "Test Session",
        actualStatus = ActualStatus.ONLINE,
        desiredStatus = DesiredStatus.ONLINE,
        assistantStatus = AssistantStatus.READY,
        // ... other fields
    )

    val mockMessages = listOf(
        AgentSessionMessage(
            id = "msg-1",
            sessionId = "session-1",
            role = MessageRole.USER,
            content = "Hello, can you help me?",
            createdAt = "2024-01-15T10:00:00.000000Z"
        ),
        AgentSessionMessage(
            id = "msg-2",
            sessionId = "session-1",
            role = MessageRole.ASSISTANT,
            content = "Of course! I'd be happy to help.",
            createdAt = "2024-01-15T10:00:01.123456Z"
        )
    )
}
```

### 9.3 API Endpoint Testing

```kotlin
@Test
fun `create session returns 201`() = runTest {
    val request = SessionCreateRequest(
        spaceId = "space-123",
        name = "Test Session",
        deploymentId = "deploy-456"
    )

    val response = api.createSession(request)

    assertThat(response.code()).isEqualTo(201)
    assertThat(response.body()?.name).isEqualTo("Test Session")
}

@Test
fun `send message triggers status change`() = runTest {
    val messageRequest = MessageCreateRequest(
        role = MessageRole.USER,
        content = "Run tests"
    )

    api.sendMessage(sessionId, messageRequest)

    // Observe status broadcast
    val status = webSocketManager.broadcasts
        .filterIsInstance<StatusBroadcast>()
        .first { it.sessionId == sessionId }

    assertThat(status.actualStatus).isEqualTo(ActualStatus.WORKING)
}
```

---

## 10. APPENDIX

### 10.1 Complete Enum Definitions

```kotlin
// All status values from backend
object AgentStatusValues {
    val ACTUAL_STATUSES = listOf(
        "provisioning", "starting", "working", "online",
        "offline", "retrying", "failed", "deleting",
        "terminated", "manual"
    )

    val DESIRED_STATUSES = listOf(
        "online", "working", "offline", "deleted", "none"
    )

    val ASSISTANT_STATUSES = listOf(
        "initializing", "ready", "processing",
        "streaming", "idle", "error", "shutdown"
    )

    val CHUNK_TYPES = listOf(
        "text", "tool_call", "tool_result", "thinking",
        "turn_start", "turn_end", "tool_progress",
        "tool_input_complete"
    )

    val MESSAGE_ROLES = listOf(
        "user", "assistant", "system", "tool",
        "tool_use", "tool_result", "thinking"
    )

    val PLATFORM_TYPES = listOf(
        "telegram", "github", "slack", "web",
        "test", "workflow", "daemon"
    )
}
```

### 10.2 NATS Message Formats

**Status Broadcast:**
```json
{
  "session_id": "uuid",
  "workspace_id": "uuid",
  "actual_status": "online",
  "desired_status": "online",
  "assistant_status": "ready",
  "task_description": null,
  "progress_percent": null,
  "last_heartbeat_at": "2024-01-15T10:00:00Z",
  "last_assistant_heartbeat_at": "2024-01-15T10:00:00Z",
  "retry_count": 0,
  "timestamp": "2024-01-15T10:00:05Z"
}
```

**Chunk Broadcast:**
```json
{
  "type": "chunk",
  "session_id": "uuid",
  "workspace_id": "uuid",
  "trace_id": "trace-123",
  "chunk_type": "text",
  "content": "Here's the answer...",
  "tool_name": null,
  "tool_input": null,
  "tool_use_id": null,
  "elapsed_seconds": null,
  "is_final": false,
  "timestamp": "2024-01-15T10:00:05.123456Z"
}
```

**Message Broadcast:**
```json
{
  "type": "message",
  "session_id": "uuid",
  "workspace_id": "uuid",
  "message_id": "uuid",
  "role": "assistant",
  "content": "Complete response text",
  "tool_calls": [
    {
      "id": "tool-123",
      "name": "Bash",
      "input": {"command": "ls -la"},
      "result": "file1.txt\nfile2.txt"
    }
  ],
  "tool_results": null,
  "model": "claude-3-opus-20240229",
  "token_count": 150,
  "timestamp": "2024-01-15T10:00:10Z"
}
```

### 10.3 Error Codes

| Code | Meaning | Action |
|------|---------|--------|
| 400 | Validation error | Show field errors |
| 401 | Unauthorized | Redirect to login |
| 403 | Forbidden | Show permission error |
| 404 | Not found | Navigate away |
| 409 | Conflict | Refresh and retry |
| 422 | Unprocessable | Show validation errors |
| 500 | Server error | Show retry option |

### 10.4 Validation Rules

| Field | Rule |
|-------|------|
| Session name | 1-255 chars, required |
| Session cwd | Max 500 chars |
| Message content | Max 100,000 chars |
| Agent name/surname | 1-255 chars, required |
| Agent description | Max 5,000 chars |
| System prompt | Max 10,000 chars |
| Artifact content | Max 1MB |

---

## Document History

| Version | Date | Changes |
|---------|------|---------|
| 1.0 | 2024-01-15 | Initial comprehensive guide |

---

**References:**
- Backend: `daylink/apps/backend/applications/agents/`
- Frontend: `daylink/apps/frontend/components/modules/agents/`
- Agent-Manager: `daylink/apps/agent-manager/src/`
- Specs: `specs/058-agent-manager/`, `specs/067-daylink-agent-integration/`, `specs/097-realtime-agent-streaming/`
