# Collaboration Features

## Table of Contents
1. [Overview](#overview)
2. [@Mention System](#mention-system)
3. [Comment Threading](#comment-threading)
4. [Image Attachments](#image-attachments)
5. [Workspace Membership](#workspace-membership)
6. [Real-Time Notifications](#real-time-notifications)
7. [User Avatars and Presence](#user-avatars-and-presence)
8. [Code Examples](#code-examples)

## Overview

The Collaboration Features enable team members to communicate effectively on projects, tasks, and issues. The system supports @mentions, threaded comments, image attachments, and real-time notifications for seamless teamwork.

### Key Features

- **@Mention System** - Tag team members in comments with autocomplete (e.g., @john)
- **Comment Threading** - Nested comments on issues, tasks, and projects
- **Image Attachments** - Upload screenshots and images with automatic compression
- **Workspace Membership** - Role-based access control (owner, admin, editor, viewer)
- **Real-Time Notifications** - Instant FCM notifications for mentions and replies
- **User Avatars** - Profile pictures and presence indicators
- **Offline Support** - Queue comments for sync when offline

## @Mention System

### Architecture

The @mention system parses text for @username patterns and creates linkable mentions with notifications:

```kotlin
// MentionParser.kt
object MentionParser {
    private val mentionPattern = Regex("@(\\w+)")

    /**
     * Parse mentions from text and return list of mentioned user IDs
     */
    fun parseMentions(text: String, workspaceMembers: List<User>): List<String> {
        return mentionPattern.findAll(text)
            .mapNotNull { match ->
                val username = match.groupValues[1]
                workspaceMembers.find {
                    it.name.equals(username, ignoreCase = true) ||
                    it.email.startsWith(username, ignoreCase = true)
                }?.id
            }
            .toList()
    }

    /**
     * Highlight mentions in text for display
     */
    fun buildAnnotatedString(text: String, mentions: List<User>): AnnotatedString {
        return buildAnnotatedString {
            var currentIndex = 0

            mentionPattern.findAll(text).forEach { match ->
                // Add text before mention
                append(text.substring(currentIndex, match.range.first))

                // Add mention with styling
                val username = match.groupValues[1]
                val user = mentions.find { it.name.equals(username, ignoreCase = true) }

                if (user != null) {
                    withStyle(
                        style = SpanStyle(
                            color = Color.Blue,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        pushStringAnnotation(tag = "USER_ID", annotation = user.id)
                        append(match.value)
                        pop()
                    }
                } else {
                    append(match.value)
                }

                currentIndex = match.range.last + 1
            }

            // Add remaining text
            append(text.substring(currentIndex))
        }
    }
}
```

### Autocomplete Component

```kotlin
// MentionAutocomplete.kt
@Composable
fun MentionAutocomplete(
    query: String,
    workspaceMembers: List<User>,
    onUserSelected: (User) -> Unit,
    modifier: Modifier = Modifier
) {
    val filteredUsers = remember(query, workspaceMembers) {
        if (query.isBlank()) {
            emptyList()
        } else {
            workspaceMembers.filter { user ->
                user.name.contains(query, ignoreCase = true) ||
                user.email.contains(query, ignoreCase = true)
            }.take(5) // Max 5 suggestions
        }
    }

    if (filteredUsers.isNotEmpty()) {
        Card(
            modifier = modifier,
            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
        ) {
            LazyColumn {
                items(filteredUsers) { user ->
                    ListItem(
                        headlineContent = { Text(user.name) },
                        supportingContent = { Text(user.email) },
                        leadingContent = {
                            UserAvatar(
                                avatarUrl = user.avatarUrl,
                                name = user.name,
                                size = 40.dp
                            )
                        },
                        modifier = Modifier.clickable {
                            onUserSelected(user)
                        }
                    )
                }
            }
        }
    }
}
```

### Comment Input with Mentions

```kotlin
@Composable
fun CommentInputWithMentions(
    workspaceMembers: List<User>,
    onSubmit: (String, List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    var commentText by remember { mutableStateOf("") }
    var showMentionAutocomplete by remember { mutableStateOf(false) }
    var mentionQuery by remember { mutableStateOf("") }
    var cursorPosition by remember { mutableStateOf(0) }

    Column(modifier = modifier) {
        // Text field
        OutlinedTextField(
            value = commentText,
            onValueChange = { newText ->
                commentText = newText

                // Detect @ for mention autocomplete
                val cursorPos = newText.length
                val textBeforeCursor = newText.substring(0, cursorPos)
                val lastAtIndex = textBeforeCursor.lastIndexOf('@')

                if (lastAtIndex != -1) {
                    val textAfterAt = textBeforeCursor.substring(lastAtIndex + 1)
                    if (!textAfterAt.contains(' ')) {
                        // Show autocomplete
                        showMentionAutocomplete = true
                        mentionQuery = textAfterAt
                    } else {
                        showMentionAutocomplete = false
                    }
                } else {
                    showMentionAutocomplete = false
                }
            },
            label = { Text("Add comment (use @ to mention)") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 5
        )

        // Autocomplete
        if (showMentionAutocomplete) {
            MentionAutocomplete(
                query = mentionQuery,
                workspaceMembers = workspaceMembers,
                onUserSelected = { user ->
                    // Replace @query with @username
                    val lastAtIndex = commentText.lastIndexOf('@')
                    if (lastAtIndex != -1) {
                        commentText = commentText.substring(0, lastAtIndex) + "@${user.name} "
                    }
                    showMentionAutocomplete = false
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Submit button
        Button(
            onClick = {
                val mentions = MentionParser.parseMentions(commentText, workspaceMembers)
                onSubmit(commentText, mentions)
                commentText = ""
            },
            enabled = commentText.isNotBlank()
        ) {
            Text("Post Comment")
        }
    }
}
```

## Comment Threading

### Data Model

```kotlin
data class Comment(
    val id: String,
    val issueId: String?,
    val projectId: String?,
    val userId: String,
    val content: String,
    val mentions: List<String>, // User IDs
    val attachments: List<String>, // Image URLs
    val createdAt: Instant,
    val updatedAt: Instant
)
```

### Comment Thread Component

```kotlin
@Composable
fun CommentThread(
    comments: List<Comment>,
    users: Map<String, User>,
    currentUserId: String,
    onReply: (Comment) -> Unit,
    onEdit: (Comment) -> Unit,
    onDelete: (Comment) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(modifier = modifier) {
        items(comments, key = { it.id }) { comment ->
            CommentItem(
                comment = comment,
                user = users[comment.userId],
                isOwnComment = comment.userId == currentUserId,
                onReply = { onReply(comment) },
                onEdit = { onEdit(comment) },
                onDelete = { onDelete(comment) }
            )
        }
    }
}

@Composable
fun CommentItem(
    comment: Comment,
    user: User?,
    isOwnComment: Boolean,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header: Avatar, name, timestamp
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UserAvatar(
                    avatarUrl = user?.avatarUrl,
                    name = user?.name ?: "Unknown",
                    size = 32.dp
                )

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user?.name ?: "Unknown User",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = formatRelativeTime(comment.createdAt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Options menu
                if (isOwnComment) {
                    IconButton(onClick = { /* show menu */ }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options")
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Comment content with highlighted mentions
            val annotatedText = MentionParser.buildAnnotatedString(
                text = comment.content,
                mentions = emptyList() // Would fetch mentioned users
            )

            ClickableText(
                text = annotatedText,
                style = MaterialTheme.typography.bodyMedium,
                onClick = { offset ->
                    annotatedText.getStringAnnotations(
                        tag = "USER_ID",
                        start = offset,
                        end = offset
                    ).firstOrNull()?.let { annotation ->
                        // Navigate to user profile
                    }
                }
            )

            // Image attachments
            if (comment.attachments.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                ImageAttachments(urls = comment.attachments)
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action buttons
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                TextButton(onClick = onReply) {
                    Icon(Icons.Default.Reply, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reply")
                }

                if (isOwnComment) {
                    TextButton(onClick = onEdit) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Edit")
                    }

                    TextButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Delete")
                    }
                }
            }
        }
    }
}
```

## Image Attachments

### Upload Flow

```kotlin
class CommentViewModel @Inject constructor(
    private val issueRepository: IssueRepository,
    private val context: Context
) : ViewModel() {

    fun uploadImageAttachment(issueId: String, imageUri: Uri) {
        viewModelScope.launch {
            try {
                // 1. Compress image to max 1MB
                val compressedFile = compressImage(imageUri)

                // 2. Create multipart request
                val requestFile = compressedFile.asRequestBody("image/jpeg".toMediaType())
                val multipartBody = MultipartBody.Part.createFormData(
                    "file",
                    compressedFile.name,
                    requestFile
                )

                // 3. Upload via repository
                when (val result = issueRepository.uploadAttachment(issueId, multipartBody)) {
                    is ApiResult.Success -> {
                        showMessage("Image uploaded successfully")
                        // Add URL to pending comment
                        addAttachmentUrl(result.data)
                    }
                    is ApiResult.Error -> {
                        showMessage("Upload failed: ${result.message}")
                    }
                    is ApiResult.NetworkError -> {
                        showMessage("Cannot upload while offline")
                    }
                }
            } catch (e: Exception) {
                showMessage("Error: ${e.message}")
            }
        }
    }

    private fun compressImage(uri: Uri): File {
        val bitmap = BitmapFactory.decodeStream(
            context.contentResolver.openInputStream(uri)
        )

        // Calculate scaled dimensions (max 1920x1920)
        val maxDimension = 1920
        val scale = minOf(
            maxDimension.toFloat() / bitmap.width,
            maxDimension.toFloat() / bitmap.height,
            1.0f
        )

        val scaledWidth = (bitmap.width * scale).toInt()
        val scaledHeight = (bitmap.height * scale).toInt()

        val scaledBitmap = Bitmap.createScaledBitmap(bitmap, scaledWidth, scaledHeight, true)

        // Compress to JPEG with 80% quality
        val outputFile = File(context.cacheDir, "compressed_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outputFile).use { out ->
            scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        }

        // Clean up
        bitmap.recycle()
        scaledBitmap.recycle()

        return outputFile
    }
}
```

### Image Picker Component

```kotlin
@Composable
fun ImagePickerButton(
    onImageSelected: (Uri) -> Unit,
    modifier: Modifier = Modifier
) {
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { onImageSelected(it) }
    }

    IconButton(
        onClick = { imagePickerLauncher.launch("image/*") },
        modifier = modifier
    ) {
        Icon(
            Icons.Default.AddPhotoAlternate,
            contentDescription = "Attach Image"
        )
    }
}
```

### Image Attachment Display

```kotlin
@Composable
fun ImageAttachments(
    urls: List<String>,
    modifier: Modifier = Modifier
) {
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(urls) { url ->
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(true)
                    .build(),
                contentDescription = "Attachment",
                modifier = Modifier
                    .size(120.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        // Open fullscreen image viewer
                    },
                contentScale = ContentScale.Crop
            )
        }
    }
}
```

## Workspace Membership

### Roles

```kotlin
enum class WorkspaceRole {
    OWNER,      // Full control, can delete workspace
    ADMIN,      // Manage members, settings
    EDITOR,     // Create/edit content
    VIEWER      // Read-only access
}

data class WorkspaceMember(
    val userId: String,
    val workspaceId: String,
    val role: WorkspaceRole,
    val joinedAt: Instant
)
```

### Permission Checks

```kotlin
fun canEditIssue(issue: Issue, currentUserId: String, userRole: WorkspaceRole): Boolean {
    return when (userRole) {
        WorkspaceRole.OWNER, WorkspaceRole.ADMIN -> true
        WorkspaceRole.EDITOR -> issue.reporterId == currentUserId || issue.assigneeId == currentUserId
        WorkspaceRole.VIEWER -> false
    }
}

fun canDeleteProject(currentUserId: String, userRole: WorkspaceRole): Boolean {
    return userRole == WorkspaceRole.OWNER || userRole == WorkspaceRole.ADMIN
}

fun canManageMembers(userRole: WorkspaceRole): Boolean {
    return userRole == WorkspaceRole.OWNER || userRole == WorkspaceRole.ADMIN
}
```

## Real-Time Notifications

### FCM Integration

```kotlin
// Notification when mentioned in comment
data class MentionNotification(
    val commentId: String,
    val issueId: String?,
    val projectId: String?,
    val mentionerId: String,
    val mentionerName: String,
    val commentPreview: String
)

// In FirebaseMessagingService
override fun onMessageReceived(message: RemoteMessage) {
    val data = message.data

    when (data["type"]) {
        "mention" -> {
            showMentionNotification(
                mentionerId = data["mentioner_id"] ?: return,
                mentionerName = data["mentioner_name"] ?: return,
                commentPreview = data["comment_preview"] ?: return,
                issueId = data["issue_id"],
                projectId = data["project_id"]
            )
        }
        "comment_reply" -> {
            showCommentReplyNotification(data)
        }
        // ... other notification types
    }
}

private fun showMentionNotification(
    mentionerId: String,
    mentionerName: String,
    commentPreview: String,
    issueId: String?,
    projectId: String?
) {
    val intent = Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        if (issueId != null) {
            putExtra("navigate_to", "issue/$issueId")
        } else if (projectId != null) {
            putExtra("navigate_to", "project/$projectId")
        }
    }

    val pendingIntent = PendingIntent.getActivity(
        this,
        0,
        intent,
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    val notification = NotificationCompat.Builder(this, "mentions")
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle("$mentionerName mentioned you")
        .setContentText(commentPreview)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    notificationManager.notify(System.currentTimeMillis().toInt(), notification)
}
```

## User Avatars and Presence

### Avatar Component

```kotlin
@Composable
fun UserAvatar(
    avatarUrl: String?,
    name: String,
    size: Dp = 40.dp,
    showPresence: Boolean = false,
    isOnline: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        if (avatarUrl != null) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(avatarUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = "Avatar for $name",
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            // Fallback: initials
            Box(
                modifier = Modifier
                    .size(size)
                    .background(
                        color = getColorForName(name),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = getInitials(name),
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Presence indicator
        if (showPresence) {
            Box(
                modifier = Modifier
                    .size(size / 4)
                    .align(Alignment.BottomEnd)
                    .background(
                        color = if (isOnline) Color.Green else Color.Gray,
                        shape = CircleShape
                    )
                    .border(
                        width = 2.dp,
                        color = MaterialTheme.colorScheme.surface,
                        shape = CircleShape
                    )
            )
        }
    }
}

private fun getInitials(name: String): String {
    return name.split(" ")
        .take(2)
        .map { it.firstOrNull()?.uppercaseChar() ?: "" }
        .joinToString("")
}

private fun getColorForName(name: String): Color {
    val colors = listOf(
        Color(0xFF1976D2), // Blue
        Color(0xFF388E3C), // Green
        Color(0xFFD32F2F), // Red
        Color(0xFFF57C00), // Orange
        Color(0xFF7B1FA2), // Purple
        Color(0xFF0097A7)  // Cyan
    )
    return colors[name.hashCode().absoluteValue % colors.size]
}
```

## Code Examples

### Complete Comment Flow

```kotlin
@Composable
fun IssueDetailScreen(
    issueId: String,
    viewModel: IssueDetailViewModel = hiltViewModel()
) {
    val issue by viewModel.issue.collectAsState()
    val comments by viewModel.comments.collectAsState()
    val workspaceMembers by viewModel.workspaceMembers.collectAsState()

    LaunchedEffect(issueId) {
        viewModel.loadIssue(issueId)
        viewModel.loadComments(issueId)
        viewModel.loadWorkspaceMembers()
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(issue?.title ?: "Loading...") })
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            // Issue details
            when (val state = issue) {
                is UiState.Success -> {
                    IssueDetailContent(issue = state.data)
                }
                else -> { /* Loading/Error states */ }
            }

            Divider()

            // Comments section
            Text(
                text = "Comments",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(16.dp)
            )

            when (val state = comments) {
                is UiState.Success -> {
                    CommentThread(
                        comments = state.data,
                        users = workspaceMembers.associate { it.id to it },
                        currentUserId = viewModel.currentUserId,
                        onReply = { /* Reply logic */ },
                        onEdit = { /* Edit logic */ },
                        onDelete = { /* Delete logic */ },
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> { /* Loading/Error states */ }
            }

            // Comment input
            CommentInputWithMentions(
                workspaceMembers = workspaceMembers,
                onSubmit = { text, mentions ->
                    viewModel.addComment(issueId, text, mentions)
                },
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}
```

## Summary

The Collaboration Features provide:

- **@Mention System** - Tag users with autocomplete and notifications
- **Comment Threading** - Nested discussions on issues and projects
- **Image Attachments** - Upload screenshots with compression
- **Role-Based Access** - Owner, admin, editor, viewer permissions
- **Real-Time Notifications** - FCM push notifications for mentions
- **User Presence** - Avatars and online status indicators
- **Offline Support** - Queue comments for sync when reconnected

These features enable effective team collaboration with modern Android patterns including Jetpack Compose, Kotlin Flow, and Material3 design.
