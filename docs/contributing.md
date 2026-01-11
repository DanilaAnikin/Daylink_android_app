# Contributing Guide

## Table of Contents
1. [Code Style](#code-style)
2. [Git Workflow](#git-workflow)
3. [Pull Request Process](#pull-request-process)
4. [Testing Requirements](#testing-requirements)
5. [Documentation Requirements](#documentation-requirements)
6. [Code Review Checklist](#code-review-checklist)
7. [Accessibility Guidelines](#accessibility-guidelines)

## Code Style

### Kotlin Conventions

Follow the [official Kotlin coding conventions](https://kotlinlang.org/docs/coding-conventions.html):

**Naming:**
```kotlin
// Classes: PascalCase
class ProjectRepository

// Functions: camelCase
fun loadProjects()

// Constants: UPPER_SNAKE_CASE
const val MAX_RETRIES = 3

// Private properties: camelCase with underscore prefix
private val _uiState = MutableStateFlow<UiState>(UiState.Loading)
```

**Formatting:**
- Indentation: 4 spaces (no tabs)
- Line length: 120 characters max
- Braces: K&R style (opening brace on same line)
- Trailing commas in multi-line declarations

```kotlin
// Good
data class Project(
    val id: String,
    val title: String,
    val description: String?, // Trailing comma
)

// Bad
data class Project(val id: String, val title: String, val description: String?) // Single line when too long
```

### Compose Conventions

**Parameter Ordering:**
1. Required parameters first
2. Optional parameters with defaults
3. Modifier parameter
4. Lambda parameters last

```kotlin
@Composable
fun ProjectCard(
    project: Project,              // Required
    onClick: () -> Unit,           // Required
    showDetails: Boolean = true,   // Optional with default
    modifier: Modifier = Modifier, // Modifier
    onLongClick: (() -> Unit)? = null // Optional lambda
) {
    // ...
}
```

**State Management:**
```kotlin
// Remember state
var text by remember { mutableStateOf("") }

// Collect Flow/StateFlow
val uiState by viewModel.uiState.collectAsState()

// LaunchedEffect for side effects
LaunchedEffect(key1 = userId) {
    viewModel.loadData(userId)
}
```

### File Organization

**Package Structure:**
```
com.daylink.app/
├── data/
│   ├── local/        # Room entities, DAOs
│   ├── remote/       # Retrofit APIs, DTOs
│   └── repository/   # Repository implementations
├── domain/
│   └── models/       # Domain models, enums
├── ui/
│   ├── screens/      # Full screens
│   ├── components/   # Reusable components
│   ├── viewmodels/   # ViewModels
│   └── theme/        # Theme, colors, typography
├── service/          # Background services, workers
└── util/             # Utilities, helpers
```

**File Naming:**
- Screens: `ProjectsScreen.kt`
- ViewModels: `ProjectsViewModel.kt`
- Repositories: `ProjectRepository.kt`, `ProjectRepositoryImpl.kt`
- DAOs: `ProjectDao.kt`
- Entities: `ProjectEntity.kt`

## Git Workflow

### Branch Naming

```
feature/017-add-offline-sync
bugfix/fix-crash-on-logout
hotfix/security-token-validation
docs/update-architecture-guide
```

### Commit Messages

Follow [Conventional Commits](https://www.conventionalcommits.org/):

**Format:**
```
<type>(<scope>): <subject>

<body>

<footer>
```

**Types:**
- `feat`: New feature
- `fix`: Bug fix
- `docs`: Documentation changes
- `style`: Code formatting (no logic changes)
- `refactor`: Code refactoring
- `test`: Adding/updating tests
- `chore`: Build process, dependencies

**Examples:**
```
feat(projects): add offline-first project creation

- Implement outbox pattern for offline operations
- Add ModuleSyncWorker for periodic sync
- Update ProjectRepository with offline support

Closes #123
```

```
fix(sync): prevent orphaned tasks when project deleted

When a project is deleted on the server, associated tasks are now
archived instead of deleted to preserve user data.

Fixes #456
```

### Branch Workflow

1. **Create Feature Branch**
   ```bash
   git checkout -b feature/017-add-feature
   ```

2. **Make Changes**
   - Write code following style guide
   - Add tests for new functionality
   - Update documentation

3. **Commit Changes**
   ```bash
   git add .
   git commit -m "feat(feature): add new feature"
   ```

4. **Keep Branch Updated**
   ```bash
   git fetch origin
   git rebase origin/main
   ```

5. **Push to Remote**
   ```bash
   git push origin feature/017-add-feature
   ```

## Pull Request Process

### Creating a PR

1. **Title:** Use conventional commit format
   ```
   feat(projects): add offline sync support
   ```

2. **Description Template:**
   ```markdown
   ## Summary
   Brief description of changes

   ## Changes Made
   - Added outbox pattern for offline operations
   - Implemented ModuleSyncWorker
   - Updated ProjectRepository

   ## Testing
   - [ ] Unit tests added/updated
   - [ ] Integration tests pass
   - [ ] Manual testing completed

   ## Screenshots
   (if UI changes)

   ## Related Issues
   Closes #123
   ```

3. **Checklist Before Submitting:**
   - [ ] Code follows style guide
   - [ ] All tests pass (`./gradlew test`)
   - [ ] New tests added for new features
   - [ ] Documentation updated
   - [ ] No lint warnings (`./gradlew lint`)
   - [ ] Accessibility requirements met

### PR Review Process

**Reviewer Checklist:**
- [ ] Code quality and style
- [ ] Test coverage adequate
- [ ] Documentation complete
- [ ] No performance regressions
- [ ] Accessibility compliance
- [ ] Security considerations addressed

**Addressing Feedback:**
```bash
# Make requested changes
git add .
git commit -m "refactor: address PR feedback"
git push origin feature/017-add-feature
```

### Merging

- **Squash and Merge:** Combine all commits into one (preferred for feature branches)
- **Rebase and Merge:** Keep individual commits (for well-organized commit history)
- **Merge Commit:** Create merge commit (for long-running branches)

## Testing Requirements

### Mandatory Tests

Every new feature MUST include:

1. **Unit Tests** - Test business logic in isolation
2. **Integration Tests** - Test component interactions
3. **UI Tests** - Test user flows (for UI changes)

### Test Coverage Requirements

- **Overall Coverage:** 85%+
- **ViewModels:** 95%+ (business logic critical)
- **Repositories:** 90%+ (data coordination critical)
- **UI Components:** 80%+

### Writing Tests

**Unit Test Example:**
```kotlin
@Test
fun `createProject with valid data returns success`() = runTest {
    // Given
    val request = CreateProjectRequest(/*...*/)
    whenever(projectsApi.createProject(request)).thenReturn(projectDto)

    // When
    val result = repository.createProject(request)

    // Then
    assertIs<ApiResult.Success>(result)
    verify(projectDao).insert(any())
}
```

**UI Test Example:**
```kotlin
@Test
fun `ProjectCard displays all project information`() {
    composeTestRule.setContent {
        ProjectCard(project = testProject, onClick = {})
    }

    composeTestRule.onNodeWithText("Test Project").assertIsDisplayed()
    composeTestRule.onNodeWithText("ACTIVE").assertIsDisplayed()
}
```

### Running Tests

```bash
# All unit tests
./gradlew testDebugUnitTest

# Specific test class
./gradlew testDebugUnitTest --tests "ProjectsViewModelTest"

# Instrumented tests (requires device/emulator)
./gradlew connectedAndroidTest

# With coverage
./gradlew testDebugUnitTest jacocoTestReport
```

## Documentation Requirements

### Code Documentation

**KDoc for Public APIs:**
```kotlin
/**
 * Creates a new project with the given request.
 *
 * Implements offline-first pattern:
 * - If online: Calls API, saves to Room on success, queues to outbox on failure
 * - If offline: Queues to outbox immediately
 *
 * @param request The project creation request
 * @return ApiResult.Success with created project, or ApiResult.Error/NetworkError
 */
suspend fun createProject(request: CreateProjectRequest): ApiResult<Project>
```

**Inline Comments for Complex Logic:**
```kotlin
// Calculate Levenshtein distance for fuzzy matching
// Uses dynamic programming with O(m*n) complexity
private fun levenshteinDistance(s1: String, s2: String): Int {
    // ...
}
```

### README Updates

Update README when adding:
- New features
- New configuration options
- New dependencies
- Breaking changes

### Architecture Documentation

Update architecture docs when:
- Adding new architectural patterns
- Introducing new libraries
- Changing data flow
- Modifying module structure

## Code Review Checklist

### Functionality
- [ ] Code works as intended
- [ ] Edge cases handled
- [ ] Error handling comprehensive
- [ ] No hardcoded values (use constants)

### Code Quality
- [ ] Follows Kotlin conventions
- [ ] DRY principle (no code duplication)
- [ ] SOLID principles followed
- [ ] Clean Architecture layers respected

### Testing
- [ ] Unit tests added/updated
- [ ] Integration tests pass
- [ ] UI tests for user-facing changes
- [ ] Coverage meets requirements (85%+)

### Performance
- [ ] No unnecessary object allocations
- [ ] Database queries optimized
- [ ] No blocking main thread
- [ ] Images compressed/cached properly

### Security
- [ ] No sensitive data logged
- [ ] User input validated
- [ ] SQL injection prevented (Room handles this)
- [ ] Secure storage used (EncryptedSharedPreferences, Keystore)

### Accessibility
- [ ] Content descriptions for images/icons
- [ ] Semantic labels for interactive elements
- [ ] Touch targets ≥48dp
- [ ] Color contrast meets WCAG 2.1 AA (4.5:1)
- [ ] Screen reader tested (TalkBack)

### Documentation
- [ ] KDoc for public APIs
- [ ] README updated if needed
- [ ] Architecture docs updated if needed
- [ ] Inline comments for complex logic

## Accessibility Guidelines

### WCAG 2.1 Level AA Compliance

**Content Descriptions:**
```kotlin
IconButton(
    onClick = { /* ... */ },
    modifier = Modifier.semantics {
        contentDescription = "Add new project"
    }
) {
    Icon(Icons.Default.Add, contentDescription = null) // null when parent has description
}
```

**Touch Target Size:**
```kotlin
// Minimum 48dp x 48dp
Button(
    onClick = { /* ... */ },
    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
) {
    Text("Click me")
}
```

**Color Contrast:**
- Normal text: 4.5:1 minimum
- Large text (18pt+): 3:1 minimum
- Use Material3 colors (designed for accessibility)

**Screen Reader Support:**
```kotlin
// Announce state changes
LaunchedEffect(isLoading) {
    if (!isLoading) {
        announceForAccessibility("Data loaded successfully")
    }
}
```

**Keyboard Navigation:**
```kotlin
// Ensure all interactive elements are keyboard accessible
TextField(
    value = text,
    onValueChange = { text = it },
    modifier = Modifier.focusable()
)
```

### Testing Accessibility

```bash
# Enable TalkBack on device
Settings → Accessibility → TalkBack → On

# Test checklist:
# - Can navigate entire screen with swipes
# - All elements announced correctly
# - Buttons clearly labeled
# - State changes announced
# - No unlabeled images
```

## Summary

Contributing to the Android app requires:

1. **Code Style** - Follow Kotlin conventions, 120 char lines, proper naming
2. **Git Workflow** - Feature branches, conventional commits, rebase before merge
3. **Testing** - 85%+ coverage, unit + integration + UI tests
4. **Documentation** - KDoc for public APIs, update README/docs for changes
5. **Code Review** - Functionality, quality, performance, security, accessibility
6. **Accessibility** - WCAG 2.1 AA compliance, TalkBack testing

Follow these guidelines to ensure high-quality, maintainable, and accessible code.
