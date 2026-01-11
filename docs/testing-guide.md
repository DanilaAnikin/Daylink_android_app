# Testing Guide

## Table of Contents
1. [Overview](#overview)
2. [Testing Strategy](#testing-strategy)
3. [Test Types](#test-types)
4. [Running Tests](#running-tests)
5. [Writing Tests](#writing-tests)
6. [Test Coverage](#test-coverage)
7. [Best Practices](#best-practices)
8. [Accessibility Testing](#accessibility-testing)
9. [Performance Testing](#performance-testing)
10. [Continuous Integration](#continuous-integration)

## Overview

The Daylink Android app maintains comprehensive test coverage across unit, integration, and end-to-end tests. Our testing philosophy emphasizes:

- **Test Pyramid** - More unit tests than integration tests, more integration tests than E2E tests
- **Fast Feedback** - Unit tests complete in <5 seconds, integration tests in <30 seconds
- **Reliability** - Tests are deterministic and don't flake
- **Maintainability** - Tests are easy to read, write, and update
- **Coverage** - Critical paths have 95%+ coverage, overall 85%+ coverage

### Testing Technology Stack

- **Unit Testing**: JUnit 4, Mockito, MockK
- **Coroutine Testing**: kotlinx-coroutines-test
- **Instrumented Testing**: AndroidX Test, Espresso
- **UI Testing**: Compose Testing, Semantics
- **Code Coverage**: JaCoCo
- **CI/CD**: GitHub Actions (planned)

## Testing Strategy

### Test Pyramid

The app follows the test pyramid pattern:

```
      ┌────────────┐
      │ E2E Tests  │ ~10% (User flows)
      │  (~20)     │
      ├────────────┤
     ┌┴────────────┴┐
     │ Integration   │ ~30% (Feature modules)
     │ Tests (~60)   │
     ├───────────────┤
    ┌┴───────────────┴┐
    │  Unit Tests      │ ~60% (Components, logic)
    │  (~120)          │
    └──────────────────┘
```

**Unit Tests (~120 tests):**
- ViewModels (business logic)
- Repositories (data coordination)
- Utilities (helpers, validators)
- Domain models (business rules)

**Integration Tests (~60 tests):**
- Database operations (Room)
- Network operations (Retrofit)
- Repository + Data source integration
- Service + Repository integration

**E2E Tests (~20 tests):**
- Complete user flows (login → create project → sync)
- Multi-screen navigation
- Offline → Online transitions
- Real-time collaboration

### Test Naming Convention

Tests follow the **Given-When-Then** pattern with descriptive names:

```kotlin
@Test
fun `loadProjects emits Loading then Success`() = runTest {
    // Given - Setup preconditions
    val workspaceId = "workspace123"
    val projects = listOf(createTestProject())
    whenever(repository.getProjects(workspaceId)).thenReturn(flowOf(projects))

    // When - Perform action
    viewModel.loadProjects(workspaceId)

    // Then - Verify outcome
    assertEquals(UiState.Success(projects), viewModel.uiState.value)
}
```

**Naming Template:**
```
`<method/feature> <condition> <expected behavior>`
```

Examples:
- `createProject with valid data returns success`
- `syncProjects when offline queues to outbox`
- `deleteTask with invalid ID returns error`

## Test Types

### Unit Tests

Unit tests verify individual components in isolation with mocked dependencies.

**Location:** `app/src/test/java/`

**Example: ViewModel Test**

```kotlin
@OptIn(ExperimentalCoroutinesApi::class)
class ProjectsViewModelTest {

    @get:Rule
    val instantExecutorRule = InstantTaskExecutorRule()

    private val testDispatcher = UnconfinedTestDispatcher()
    private val projectRepository: ProjectRepository = mock()
    private lateinit var viewModel: ProjectsViewModel

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        viewModel = ProjectsViewModel(projectRepository)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `loadProjects emits Loading then Success`() = runTest {
        // Given
        val workspaceId = "workspace123"
        val projects = listOf(createTestProject())
        whenever(projectRepository.getProjectsByWorkspace(workspaceId))
            .thenReturn(flowOf(projects))

        // When
        val states = mutableListOf<UiState<List<Project>>>()
        viewModel.uiState.value.let { states.add(it) }
        viewModel.loadProjects(workspaceId)
        advanceUntilIdle()
        viewModel.uiState.value.let { states.add(it) }

        // Then
        assertEquals(2, states.size)
        assertIs<UiState.Loading>(states[0])
        assertIs<UiState.Success>(states[1])
        verify(projectRepository).getProjectsByWorkspace(workspaceId)
    }
}
```

**Example: Repository Test**

```kotlin
class ProjectRepositoryTest {

    private val projectDao: ProjectDao = mock()
    private val projectApi: ProjectApiService = mock()
    private val outboxDao: OutboxDao = mock()
    private lateinit var repository: ProjectRepositoryImpl

    @Before
    fun setup() {
        repository = ProjectRepositoryImpl(projectDao, projectApi, outboxDao, Dispatchers.Unconfined)
    }

    @Test
    fun `getProjectsByWorkspace returns Flow from DAO`() = runTest {
        // Given
        val workspaceId = "workspace123"
        val entities = listOf(createProjectEntity())
        whenever(projectDao.observeProjectsByWorkspace(workspaceId))
            .thenReturn(flowOf(entities))

        // When
        val result = repository.getProjectsByWorkspace(workspaceId).first()

        // Then
        assertEquals(1, result.size)
        assertEquals("project1", result[0].id)
        verify(projectDao).observeProjectsByWorkspace(workspaceId)
    }

    @Test
    fun `createProject when API succeeds saves to database`() = runTest {
        // Given
        val request = CreateProjectRequest(/*...*/)
        val projectDto = ProjectDto(/*...*/)
        val response = Response.success(projectDto)
        whenever(projectApi.createProject(request)).thenReturn(response)

        // When
        val result = repository.createProject(request)

        // Then
        assertIs<ApiResult.Success>(result)
        verify(projectApi).createProject(request)
        verify(projectDao).insertProject(any())
    }

    @Test
    fun `createProject when API fails queues to outbox`() = runTest {
        // Given
        val request = CreateProjectRequest(/*...*/)
        whenever(projectApi.createProject(request))
            .thenThrow(IOException("Network error"))

        // When
        val result = repository.createProject(request)

        // Then
        assertIs<ApiResult.Error>(result)
        verify(outboxDao).insert(any())
    }
}
```

**Example: Utility Test**

```kotlin
class UrlValidatorTest {

    @Test
    fun `validate with valid HTTPS URL returns success`() {
        val result = UrlValidator.validate("https://example.com")
        assertTrue(result.isValid)
        assertNull(result.error)
    }

    @Test
    fun `validate with localhost returns error in production`() {
        val result = UrlValidator.validate("http://localhost:8000")
        assertFalse(result.isValid)
        assertEquals("Localhost not allowed", result.error)
    }

    @Test
    fun `validate with invalid scheme returns error`() {
        val result = UrlValidator.validate("ftp://example.com")
        assertFalse(result.isValid)
        assertEquals("Must use HTTP or HTTPS", result.error)
    }
}
```

### Integration Tests

Integration tests verify interactions between components (e.g., Repository + DAO + Database).

**Location:** `app/src/androidTest/java/`

**Example: Database Integration Test**

```kotlin
@RunWith(AndroidJUnit4::class)
class ProjectDatabaseTest {

    private lateinit var database: AppDatabase
    private lateinit var projectDao: ProjectDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        projectDao = database.projectDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun insertProject_thenRetrieve() = runBlocking {
        // Given
        val project = ProjectEntity(
            id = "project1",
            workspaceId = "workspace1",
            name = "Test Project",
            /*...*/
        )

        // When
        projectDao.insertProject(project)
        val retrieved = projectDao.observeProjectById("project1").first()

        // Then
        assertEquals("project1", retrieved?.id)
        assertEquals("Test Project", retrieved?.name)
    }

    @Test
    fun deleteProject_removesFromDatabase() = runBlocking {
        // Given
        val project = ProjectEntity(/*...*/)
        projectDao.insertProject(project)

        // When
        projectDao.deleteProjectById("project1")
        val retrieved = projectDao.observeProjectById("project1").first()

        // Then
        assertNull(retrieved)
    }
}
```

**Example: Network Integration Test**

```kotlin
@RunWith(AndroidJUnit4::class)
class ProjectApiIntegrationTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var projectApi: ProjectApiService

    @Before
    fun setup() {
        mockWebServer = MockWebServer()
        mockWebServer.start()

        val retrofit = Retrofit.Builder()
            .baseUrl(mockWebServer.url("/"))
            .addConverterFactory(GsonConverterFactory.create())
            .build()

        projectApi = retrofit.create(ProjectApiService::class.java)
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun getProjects_returns200WithProjects() = runBlocking {
        // Given
        val responseBody = """
            [{"id": "project1", "name": "Test Project", ...}]
        """.trimIndent()
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(responseBody)
        )

        // When
        val response = projectApi.getProjects("workspace1")

        // Then
        assertTrue(response.isSuccessful)
        assertEquals(1, response.body()?.size)
        assertEquals("project1", response.body()?.get(0)?.id)
    }
}
```

### End-to-End Tests

E2E tests verify complete user flows across multiple screens.

**Location:** `app/src/androidTest/java/com/daylink/app/e2e/`

**Example: Projects Module E2E Test**

```kotlin
@RunWith(AndroidJUnit4::class)
@HiltAndroidTest
class ProjectsModuleE2ETest {

    @get:Rule
    val hiltRule = HiltAndroidRule(this)

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setup() {
        hiltRule.inject()
    }

    @Test
    fun createProjectFlow_createsAndDisplaysProject() {
        // Given - Navigate to Projects screen
        composeTestRule.onNodeWithText("Projects").performClick()

        // When - Create new project
        composeTestRule.onNodeWithContentDescription("Add Project").performClick()
        composeTestRule.onNodeWithText("Project Name").performTextInput("E2E Test Project")
        composeTestRule.onNodeWithText("Description").performTextInput("Created by E2E test")
        composeTestRule.onNodeWithText("Create").performClick()

        // Then - Verify project appears in list
        composeTestRule.onNodeWithText("E2E Test Project").assertIsDisplayed()
        composeTestRule.onNodeWithText("Created by E2E test").assertIsDisplayed()
    }

    @Test
    fun offlineMode_queuesProjectCreation() {
        // Given - Disable network
        setNetworkEnabled(false)
        composeTestRule.onNodeWithText("Projects").performClick()

        // When - Create project offline
        composeTestRule.onNodeWithContentDescription("Add Project").performClick()
        composeTestRule.onNodeWithText("Project Name").performTextInput("Offline Project")
        composeTestRule.onNodeWithText("Create").performClick()

        // Then - Verify queued for sync
        composeTestRule.onNodeWithText("Queued for sync").assertIsDisplayed()

        // When - Re-enable network
        setNetworkEnabled(true)
        composeTestRule.onNodeWithText("Sync").performClick()

        // Then - Verify synced
        composeTestRule.onNodeWithText("Synced").assertIsDisplayed()
    }
}
```

### Compose UI Tests

UI tests verify Composable components in isolation.

**Example: Component Test**

```kotlin
class ProjectCardTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun projectCard_displaysAllInformation() {
        // Given
        val project = Project(
            id = "project1",
            name = "Test Project",
            description = "Test description",
            status = ProjectStatus.ACTIVE,
            priority = Priority.HIGH
        )

        // When
        composeTestRule.setContent {
            ProjectCard(project = project, onClick = {})
        }

        // Then
        composeTestRule.onNodeWithText("Test Project").assertIsDisplayed()
        composeTestRule.onNodeWithText("Test description").assertIsDisplayed()
        composeTestRule.onNodeWithText("ACTIVE").assertIsDisplayed()
        composeTestRule.onNodeWithText("HIGH").assertIsDisplayed()
    }

    @Test
    fun projectCard_onClick_invokesCallback() {
        // Given
        var clicked = false
        val project = Project(/*...*/)

        // When
        composeTestRule.setContent {
            ProjectCard(project = project, onClick = { clicked = true })
        }
        composeTestRule.onNodeWithText("Test Project").performClick()

        // Then
        assertTrue(clicked)
    }
}
```

## Running Tests

### Command Line

**Run all unit tests:**
```bash
./gradlew testDebugUnitTest
```

**Run specific test class:**
```bash
./gradlew testDebugUnitTest --tests "ProjectsViewModelTest"
```

**Run specific test method:**
```bash
./gradlew testDebugUnitTest --tests "ProjectsViewModelTest.loadProjects emits Loading then Success"
```

**Run all instrumented tests:**
```bash
./gradlew connectedAndroidTest
```

**Run specific instrumented test:**
```bash
./gradlew connectedAndroidTest --tests "ProjectDatabaseTest"
```

**Run tests with coverage:**
```bash
./gradlew testDebugUnitTest jacocoTestReport
open app/build/reports/jacoco/jacocoTestReport/html/index.html
```

### Android Studio

1. **Run all tests in a file:**
   - Right-click on test file → Run 'TestClassName'

2. **Run single test:**
   - Click the green arrow next to the test method
   - Or right-click → Run 'testMethodName'

3. **Run tests with coverage:**
   - Right-click → Run 'TestClassName' with Coverage
   - View coverage in Coverage tool window

4. **Debug tests:**
   - Click debug icon next to test
   - Set breakpoints as needed

### Continuous Testing

Enable auto-run tests on file changes:

```bash
./gradlew testDebugUnitTest --continuous
```

## Writing Tests

### Test Structure

All tests follow the **AAA pattern** (Arrange-Act-Assert):

```kotlin
@Test
fun `descriptive test name`() = runTest {
    // Arrange - Setup preconditions and mocks
    val input = createTestData()
    val expected = createExpectedOutput()
    whenever(mock.method(input)).thenReturn(expected)

    // Act - Execute the code under test
    val actual = systemUnderTest.performAction(input)

    // Assert - Verify the outcome
    assertEquals(expected, actual)
    verify(mock).method(input)
}
```

### Mocking Dependencies

**Mockito:**

```kotlin
// Create mock
val repository: ProjectRepository = mock()

// Stub method
whenever(repository.getProjects(workspaceId))
    .thenReturn(flowOf(projects))

// Verify interaction
verify(repository).getProjects(workspaceId)
verify(repository, times(2)).syncProjects(any())
verify(repository, never()).deleteProject(any())
```

**MockK (Kotlin-first):**

```kotlin
// Create mock
val repository = mockk<ProjectRepository>()

// Stub method
every { repository.getProjects(workspaceId) } returns flowOf(projects)

// Verify interaction
verify { repository.getProjects(workspaceId) }
verify(exactly = 2) { repository.syncProjects(any()) }
verify(exactly = 0) { repository.deleteProject(any()) }
```

### Testing Coroutines

**Use TestDispatcher:**

```kotlin
@OptIn(ExperimentalCoroutinesApi::class)
class MyTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `test suspending function`() = runTest {
        // Test code with coroutines
        viewModel.loadData()
        advanceUntilIdle()
        assertEquals(expected, viewModel.state.value)
    }
}
```

### Testing Flow

**Collect Flow values:**

```kotlin
@Test
fun `Flow emits expected values`() = runTest {
    // Collect all emissions
    val values = repository.getProjects("workspace1").take(3).toList()

    assertEquals(3, values.size)
    assertEquals(project1, values[0])
}

@Test
fun `Flow emits in order`() = runTest {
    val emissions = mutableListOf<List<Project>>()

    val job = launch {
        repository.getProjects("workspace1").collect {
            emissions.add(it)
        }
    }

    advanceUntilIdle()
    job.cancel()

    assertEquals(2, emissions.size)
}
```

### Testing StateFlow

```kotlin
@Test
fun `StateFlow updates UI state`() = runTest {
    // Initial state
    assertEquals(UiState.Loading, viewModel.uiState.value)

    // Trigger action
    viewModel.loadData()
    advanceUntilIdle()

    // Final state
    assertIs<UiState.Success>(viewModel.uiState.value)
}
```

### Testing Compose

**Find nodes by text:**

```kotlin
composeTestRule.onNodeWithText("Hello").assertIsDisplayed()
composeTestRule.onNodeWithText("Button").performClick()
```

**Find nodes by content description:**

```kotlin
composeTestRule.onNodeWithContentDescription("Add").performClick()
```

**Find nodes by tag:**

```kotlin
// In Composable
Text("Hello", modifier = Modifier.testTag("greeting"))

// In test
composeTestRule.onNodeWithTag("greeting").assertIsDisplayed()
```

**Perform actions:**

```kotlin
composeTestRule.onNodeWithText("Input").performTextInput("Hello")
composeTestRule.onNodeWithText("Checkbox").performClick()
composeTestRule.onNodeWithText("List").performScrollTo()
```

**Assertions:**

```kotlin
composeTestRule.onNodeWithText("Hello").assertIsDisplayed()
composeTestRule.onNodeWithText("Hello").assertIsNotDisplayed()
composeTestRule.onNodeWithText("Hello").assertExists()
composeTestRule.onNodeWithText("Hello").assertDoesNotExist()
```

## Test Coverage

### Coverage Goals

- **Overall Coverage**: 85%+
- **ViewModels**: 95%+ (business logic critical)
- **Repositories**: 90%+ (data coordination critical)
- **UI Components**: 80%+ (visual components)
- **Utilities**: 95%+ (pure functions, highly testable)

### Generating Coverage Reports

**JaCoCo Coverage:**

```bash
./gradlew testDebugUnitTest jacocoTestReport
```

**View report:**

```bash
open app/build/reports/jacoco/jacocoTestReport/html/index.html
```

**Coverage configuration (build.gradle.kts):**

```kotlin
android {
    buildTypes {
        debug {
            enableUnitTestCoverage = true
            enableAndroidTestCoverage = true
        }
    }
}

tasks.withType<Test> {
    configure<JacocoTaskExtension> {
        isIncludeNoLocationClasses = true
        excludes = listOf("jdk.internal.*")
    }
}
```

### Coverage Exclusions

Exclude generated code and trivial getters/setters:

```kotlin
jacoco {
    excludes = listOf(
        "**/R.class",
        "**/R$*.class",
        "**/BuildConfig.*",
        "**/Manifest*.*",
        "**/*Test*.*",
        "android/**/*.*",
        "**/*\$ViewInjector*.*",
        "**/*Dagger*.*",
        "**/*_Factory.*",
        "**/*_MembersInjector.*"
    )
}
```

## Best Practices

### General Principles

1. **Test Behavior, Not Implementation**
   ```kotlin
   // Bad - tests implementation
   verify(repository, times(1)).callPrivateMethod()

   // Good - tests behavior
   assertEquals(expected, viewModel.state.value)
   ```

2. **One Assertion Per Test (Guideline)**
   ```kotlin
   // Acceptable - related assertions
   @Test
   fun `project has correct properties`() {
       assertEquals("project1", project.id)
       assertEquals("Test", project.name)
   }

   // Better - focus on single concept
   @Test
   fun `project has correct ID`() {
       assertEquals("project1", project.id)
   }
   ```

3. **Use Descriptive Test Names**
   ```kotlin
   // Bad
   @Test fun test1() { }

   // Good
   @Test fun `createProject with valid data returns success`() { }
   ```

4. **Avoid Test Interdependence**
   ```kotlin
   // Bad - tests depend on execution order
   @Test fun test1() { sharedState = "value" }
   @Test fun test2() { assertEquals("value", sharedState) }

   // Good - each test is independent
   @Test fun test1() {
       val state = "value"
       assertEquals("value", state)
   }
   ```

5. **Clean Up Resources**
   ```kotlin
   @After
   fun tearDown() {
       database.close()
       Dispatchers.resetMain()
   }
   ```

### ViewModel Testing

```kotlin
// Always use TestDispatcher
private val testDispatcher = UnconfinedTestDispatcher()

@Before
fun setup() {
    Dispatchers.setMain(testDispatcher)
}

// Test state transitions
@Test
fun `action transitions from Loading to Success`() = runTest {
    val states = mutableListOf<UiState<Data>>()

    val job = launch {
        viewModel.uiState.collect { states.add(it) }
    }

    viewModel.loadData()
    advanceUntilIdle()
    job.cancel()

    assertEquals(UiState.Loading, states[0])
    assertIs<UiState.Success>(states[1])
}
```

### Repository Testing

```kotlin
// Mock all dependencies
private val dao: ProjectDao = mock()
private val api: ProjectApiService = mock()
private val outbox: OutboxDao = mock()

// Test offline behavior
@Test
fun `operation when offline queues to outbox`() = runTest {
    whenever(api.createProject(any())).thenThrow(IOException())

    repository.createProject(request)

    verify(outbox).insert(any())
}
```

### Compose Testing

```kotlin
// Use semantic properties
Text("Hello", modifier = Modifier.semantics {
    contentDescription = "Greeting message"
})

// Test interactions
composeTestRule.onNodeWithText("Button").performClick()
composeTestRule.onNodeWithText("Input").performTextInput("Hello")

// Verify state
composeTestRule.onNodeWithText("Success").assertIsDisplayed()
```

## Accessibility Testing

### Overview

Accessibility testing ensures the app is usable by everyone, including users with disabilities. The app must meet **WCAG 2.1 Level AA** compliance.

### Accessibility Test Types

**1. Semantic Testing**

Verify all UI elements have proper semantic properties:

```kotlin
@Test
fun `button has content description for screen readers`() {
    composeTestRule.setContent {
        IconButton(
            onClick = {},
            modifier = Modifier.semantics {
                contentDescription = "Add new project"
            }
        ) {
            Icon(Icons.Default.Add, contentDescription = null)
        }
    }

    composeTestRule.onNodeWithContentDescription("Add new project")
        .assertExists()
}
```

**2. Touch Target Size Testing**

Verify all clickable elements meet minimum touch target size (48dp × 48dp):

```kotlin
@Test
fun `button meets minimum touch target size`() {
    composeTestRule.setContent {
        Button(onClick = {}) {
            Text("Click me")
        }
    }

    composeTestRule.onNodeWithText("Click me")
        .assertHeightIsAtLeast(48.dp)
        .assertWidthIsAtLeast(48.dp)
}
```

**3. Color Contrast Testing**

Verify text has sufficient contrast ratio (4.5:1 for normal text, 3:1 for large text):

```kotlin
@Test
fun `text has sufficient color contrast`() {
    val backgroundColor = Color(0xFFFFFFFF) // White
    val textColor = Color(0xFF000000)       // Black

    val contrastRatio = calculateContrastRatio(backgroundColor, textColor)

    assertTrue(contrastRatio >= 4.5, "Contrast ratio $contrastRatio is too low")
}

fun calculateContrastRatio(bg: Color, fg: Color): Float {
    val bgLuminance = calculateRelativeLuminance(bg)
    val fgLuminance = calculateRelativeLuminance(fg)

    val lighter = maxOf(bgLuminance, fgLuminance)
    val darker = minOf(bgLuminance, fgLuminance)

    return (lighter + 0.05f) / (darker + 0.05f)
}
```

**4. Keyboard Navigation Testing**

Verify all interactive elements are keyboard accessible:

```kotlin
@Test
fun `screen supports keyboard navigation`() {
    composeTestRule.setContent {
        ProjectsScreen()
    }

    // Simulate Tab key navigation
    composeTestRule.onNodeWithText("Projects").performKeyPress(KeyEvent.KEYCODE_TAB)
    composeTestRule.onNodeWithText("Add Project").assertIsFocused()

    // Simulate Enter key
    composeTestRule.onNodeWithText("Add Project").performKeyPress(KeyEvent.KEYCODE_ENTER)
    composeTestRule.onNodeWithText("Create Project Dialog").assertIsDisplayed()
}
```

**5. Screen Reader Testing**

Test with TalkBack (manual testing required):

```
Manual Test Checklist:
□ Enable TalkBack in Android Settings
□ Navigate to Projects screen
□ Verify all elements are announced correctly
□ Verify proper reading order (top-to-bottom, left-to-right)
□ Verify custom actions are announced
□ Verify state changes are announced (loading, error, success)
□ Verify form validation errors are announced
```

**6. Dynamic Font Size Testing**

Verify layout doesn't break with large font sizes:

```kotlin
@Test
fun `layout supports large font sizes`() {
    composeTestRule.setContent {
        CompositionLocalProvider(
            LocalDensity provides Density(density = 1f, fontScale = 2.0f)
        ) {
            ProjectCard(project = testProject)
        }
    }

    // Verify text is still visible and not cut off
    composeTestRule.onNodeWithText("Project Title").assertIsDisplayed()

    // Verify layout doesn't overflow
    composeTestRule.onRoot().assertHeightIsAtLeast(100.dp)
}
```

### Accessibility Test Checklist

For each new screen, verify:

- [ ] All images have content descriptions
- [ ] All buttons have descriptive labels
- [ ] Touch targets are at least 48dp × 48dp
- [ ] Text has sufficient color contrast (4.5:1 minimum)
- [ ] Form inputs have associated labels
- [ ] Error messages are announced by screen readers
- [ ] Loading states are announced
- [ ] Focus order is logical
- [ ] Keyboard navigation works correctly
- [ ] Layout supports font scaling (up to 200%)

## Performance Testing

### Overview

Performance testing ensures the app meets the following benchmarks:

- **App startup time**: <3 seconds (cold start)
- **Screen transition**: <500ms (navigation)
- **List scroll**: 60 FPS (smooth scrolling)
- **Database query**: <100ms (Room queries)
- **API response**: <2 seconds (network calls)

### Performance Test Types

**1. Benchmark Tests**

Use AndroidX Benchmark library for micro-benchmarks:

```kotlin
@RunWith(AndroidJUnit4::class)
class ProjectDatabaseBenchmark {

    @get:Rule
    val benchmarkRule = BenchmarkRule()

    private lateinit var database: AppDatabase
    private lateinit var projectDao: ProjectDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        projectDao = database.projectDao()
    }

    @Test
    fun benchmarkInsertProject() {
        val project = createTestProjectEntity()

        benchmarkRule.measureRepeated {
            runBlocking {
                projectDao.insertProject(project)
            }
        }
    }

    @Test
    fun benchmarkQueryProjects() {
        // Setup - insert 100 projects
        runBlocking {
            repeat(100) { projectDao.insertProject(createTestProjectEntity(id = "project$it")) }
        }

        benchmarkRule.measureRepeated {
            runBlocking {
                projectDao.observeProjectsByWorkspace("workspace1").first()
            }
        }
    }
}
```

**2. Startup Performance Testing**

Measure app startup time:

```kotlin
@RunWith(AndroidJUnit4::class)
class StartupPerformanceTest {

    @Test
    fun measureColdStartupTime() {
        val startTime = System.currentTimeMillis()

        // Launch app
        val scenario = ActivityScenario.launch(MainActivity::class.java)

        // Wait for first frame
        scenario.onActivity {
            val endTime = System.currentTimeMillis()
            val startupTime = endTime - startTime

            assertTrue(startupTime < 3000, "Startup took ${startupTime}ms, expected <3000ms")
        }

        scenario.close()
    }
}
```

**3. List Scroll Performance Testing**

Verify smooth scrolling with large datasets:

```kotlin
@RunWith(AndroidJUnit4::class)
class ListScrollPerformanceTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `project list scrolls smoothly with 1000 items`() {
        // Given - 1000 projects
        val projects = List(1000) { createTestProject(id = "project$it") }

        composeTestRule.setContent {
            ProjectList(projects = projects)
        }

        // When - scroll to bottom
        val startTime = System.currentTimeMillis()
        composeTestRule.onNodeWithTag("ProjectList")
            .performScrollToIndex(999)
        val endTime = System.currentTimeMillis()

        // Then - verify reasonable scroll time
        val scrollTime = endTime - startTime
        assertTrue(scrollTime < 5000, "Scroll took ${scrollTime}ms")
    }
}
```

**4. Memory Leak Testing**

Use LeakCanary for memory leak detection:

```kotlin
// In debug build.gradle.kts
dependencies {
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.12")
}

// Automated leak detection in tests
@RunWith(AndroidJUnit4::class)
class MemoryLeakTest {

    @get:Rule
    val activityRule = ActivityScenarioRule(MainActivity::class.java)

    @Test
    fun `navigation does not leak activities`() {
        // Navigate through all screens
        repeat(10) {
            // Navigate to Projects
            // Navigate back
            // Navigate to Issues
            // Navigate back
        }

        // Force garbage collection
        Runtime.getRuntime().gc()
        Thread.sleep(1000)

        // Verify no leaked activities (LeakCanary will fail test if leaks found)
    }
}
```

**5. Network Performance Testing**

Measure API response times:

```kotlin
@Test
fun `sync projects completes within 2 seconds`() = runTest {
    val startTime = System.currentTimeMillis()

    val result = repository.syncProjects("workspace1")

    val endTime = System.currentTimeMillis()
    val duration = endTime - startTime

    assertTrue(result is ApiResult.Success)
    assertTrue(duration < 2000, "Sync took ${duration}ms, expected <2000ms")
}
```

**6. UI Rendering Performance**

Use Compose UI testing to measure frame rendering:

```kotlin
@Test
fun `project detail screen renders in under 500ms`() {
    val project = createTestProject()

    val startTime = System.currentTimeMillis()

    composeTestRule.setContent {
        ProjectDetailScreen(projectId = project.id)
    }

    // Wait for initial composition
    composeTestRule.waitForIdle()

    val endTime = System.currentTimeMillis()
    val renderTime = endTime - startTime

    assertTrue(renderTime < 500, "Rendering took ${renderTime}ms")
}
```

### Performance Test Checklist

For each new feature, verify:

- [ ] Database queries complete in <100ms
- [ ] API calls complete in <2 seconds
- [ ] Screen transitions are <500ms
- [ ] Lists scroll smoothly at 60 FPS
- [ ] No memory leaks detected
- [ ] Image loading doesn't block UI thread
- [ ] Background sync doesn't drain battery excessively

### Performance Profiling

Use Android Studio Profiler for manual performance analysis:

```
1. CPU Profiler - Identify slow methods
2. Memory Profiler - Detect memory leaks
3. Network Profiler - Analyze API calls
4. Energy Profiler - Monitor battery usage
```

## Continuous Integration

### GitHub Actions Configuration

**Example CI workflow (.github/workflows/android-tests.yml):**

```yaml
name: Android CI

on:
  push:
    branches: [ main, develop ]
  pull_request:
    branches: [ main, develop ]

jobs:
  test:
    runs-on: ubuntu-latest

    steps:
    - uses: actions/checkout@v3

    - name: Set up JDK 17
      uses: actions/setup-java@v3
      with:
        java-version: '17'
        distribution: 'temurin'

    - name: Grant execute permission for gradlew
      run: chmod +x gradlew

    - name: Run unit tests
      run: ./gradlew testDebugUnitTest

    - name: Generate coverage report
      run: ./gradlew jacocoTestReport

    - name: Upload coverage to Codecov
      uses: codecov/codecov-action@v3
      with:
        files: ./app/build/reports/jacoco/jacocoTestReport/jacocoTestReport.xml

    - name: Run instrumented tests
      uses: reactivecircus/android-emulator-runner@v2
      with:
        api-level: 31
        script: ./gradlew connectedAndroidTest

    - name: Archive test results
      uses: actions/upload-artifact@v3
      if: always()
      with:
        name: test-results
        path: app/build/test-results/
```

### Pre-commit Hooks

**Install pre-commit hook:**

```bash
# .git/hooks/pre-commit
#!/bin/bash
./gradlew testDebugUnitTest
if [ $? -ne 0 ]; then
    echo "Tests failed, commit aborted"
    exit 1
fi
```

### Test Quality Gates

Enforce minimum coverage and test success rate:

```kotlin
// build.gradle.kts
tasks.withType<JacocoReport> {
    doLast {
        val report = file("${buildDir}/reports/jacoco/jacocoTestReport/jacocoTestReport.xml")
        val metrics = parseJacocoXml(report)

        if (metrics.lineCoverage < 0.85) {
            throw GradleException("Code coverage ${metrics.lineCoverage} is below 85%")
        }
    }
}
```

## Summary

Comprehensive testing ensures the Daylink Android app maintains high quality, reliability, and accessibility. Follow these guidelines:

1. **Write tests first** - TDD for critical features
2. **Test behavior** - Focus on what, not how
3. **Fast feedback** - Unit tests run in <5 seconds
4. **High coverage** - Maintain 85%+ overall coverage
5. **Accessibility** - Meet WCAG 2.1 AA standards
6. **Performance** - Benchmark critical operations
7. **CI/CD** - Automate testing in pipelines

By following this testing guide, we ensure the app delivers a high-quality, accessible, and performant experience for all users.
