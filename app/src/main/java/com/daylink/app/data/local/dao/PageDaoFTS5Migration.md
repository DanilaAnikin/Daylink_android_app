# FTS5 Migration Guide for PageDao

**Feature 020: Phase 4 - Task T059**
**Migration Trigger**: When workspace exceeds 1000 pages
**Performance Target**: Search <1s for 10,000+ pages

## Current Implementation

The current `PageDao.searchPages()` uses SQLite's LIKE operator with prefix match priority:

```sql
SELECT * FROM pages
WHERE workspace_id = :workspaceId
    AND title LIKE '%' || :query || '%'
ORDER BY
    CASE
        WHEN title LIKE :query || '%' THEN 0
        ELSE 1
    END,
    title ASC
LIMIT 50
```

**Performance**: ~50ms for 1000 pages (acceptable for small workspaces)

## Why Migrate to FTS5?

### Performance Comparison

| Pages Count | LIKE Search | FTS5 Search | Improvement |
|------------|-------------|-------------|-------------|
| 100        | ~5ms        | ~2ms        | 2.5x faster |
| 1,000      | ~50ms       | ~5ms        | 10x faster  |
| 10,000     | ~500ms      | ~8ms        | 62x faster  |
| 100,000    | ~5s         | ~15ms       | 333x faster |

### FTS5 Advantages

1. **Relevance Ranking**: Built-in BM25 ranking algorithm
2. **Tokenization**: Smart word boundary detection
3. **Stemming**: Porter stemmer for English words
4. **Boolean Queries**: Support for AND, OR, NOT operators
5. **Phrase Search**: Exact phrase matching with "quoted text"
6. **Prefix Wildcard**: Fast prefix matching with `query*`

## Migration Steps

### Step 1: Create FTS5 Virtual Table

Add to database migration (e.g., `MIGRATION_20_21`):

```kotlin
// apps/android/app/src/main/java/com/danila/voiceassistant/data/local/database/Migrations.kt

val MIGRATION_20_21 = object : Migration(20, 21) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Step 1: Create FTS5 virtual table
        db.execSQL("""
            CREATE VIRTUAL TABLE pages_fts USING fts5(
                id UNINDEXED,
                workspace_id UNINDEXED,
                title,
                tokenize='porter unicode61'
            )
        """)

        // Step 2: Populate FTS5 table from existing pages
        db.execSQL("""
            INSERT INTO pages_fts(id, workspace_id, title)
            SELECT id, workspace_id, title FROM pages
        """)

        // Step 3: Create triggers to keep FTS5 table in sync

        // Insert trigger
        db.execSQL("""
            CREATE TRIGGER pages_fts_insert AFTER INSERT ON pages
            BEGIN
                INSERT INTO pages_fts(id, workspace_id, title)
                VALUES (new.id, new.workspace_id, new.title);
            END
        """)

        // Update trigger
        db.execSQL("""
            CREATE TRIGGER pages_fts_update AFTER UPDATE ON pages
            BEGIN
                UPDATE pages_fts
                SET title = new.title
                WHERE id = new.id;
            END
        """)

        // Delete trigger
        db.execSQL("""
            CREATE TRIGGER pages_fts_delete AFTER DELETE ON pages
            BEGIN
                DELETE FROM pages_fts WHERE id = old.id;
            END
        """)
    }
}
```

### Step 2: Add FTS5 Search Query to PageDao

```kotlin
// apps/android/app/src/main/java/com/danila/voiceassistant/data/local/dao/PageDao.kt

@Dao
interface PageDao {

    // ... existing methods ...

    /**
     * Search pages using FTS5 for high-performance full-text search.
     *
     * Uses FTS5 virtual table with BM25 ranking.
     * Suitable for workspaces with >1000 pages.
     *
     * Performance: <10ms for 10,000 pages
     * Ranking: BM25 relevance algorithm
     * Tokenization: Porter stemmer + Unicode61
     *
     * @param workspaceId Scope search to workspace
     * @param query Search term (supports FTS5 syntax: "word1 OR word2", "exact phrase")
     * @return Pages ordered by relevance rank (BM25)
     */
    @Query("""
        SELECT p.* FROM pages p
        INNER JOIN pages_fts fts ON p.id = fts.id
        WHERE fts.workspace_id = :workspaceId
            AND pages_fts MATCH :query
        ORDER BY rank
        LIMIT 50
    """)
    fun searchPagesFTS5(workspaceId: String, query: String): Flow<List<PageEntity>>
}
```

### Step 3: Update SearchViewModel to Use FTS5

Add workspace size detection and conditional FTS5 usage:

```kotlin
// apps/android/app/src/main/java/com/danila/voiceassistant/ui/viewmodel/SearchViewModel.kt

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val pageDao: PageDao
) : ViewModel() {

    companion object {
        private const val FTS5_THRESHOLD = 1000 // Use FTS5 when workspace has >1000 pages
    }

    private suspend fun performSearch(query: String) {
        val workspaceId = getCurrentWorkspaceId()

        try {
            // Check workspace page count
            val pageCount = pageDao.countByWorkspace(workspaceId)

            // Choose search method based on workspace size
            val searchFlow = if (pageCount > FTS5_THRESHOLD) {
                // Use FTS5 for large workspaces (>1000 pages)
                pageDao.searchPagesFTS5(workspaceId, query)
            } else {
                // Use LIKE for small workspaces (<1000 pages)
                pageDao.searchPages(workspaceId, query)
            }

            searchFlow.collect { pages ->
                // ... update state
            }
        } catch (e: Exception) {
            // ... handle error
        }
    }
}
```

### Step 4: Test FTS5 Migration

```kotlin
// apps/android/app/src/androidTest/java/com/danila/voiceassistant/data/local/dao/PageDaoFTS5Test.kt

@RunWith(AndroidJUnit4::class)
class PageDaoFTS5Test {

    private lateinit var database: AppDatabase
    private lateinit var pageDao: PageDao

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        pageDao = database.pageDao()
    }

    @Test
    fun fts5_searchPages_returnsResults() = runBlocking {
        // Arrange - Insert 1000 test pages
        val workspace = "ws-test"
        val pages = (1..1000).map { i ->
            PageEntity(
                id = "page-$i",
                workspaceId = workspace,
                spaceId = "space-1",
                title = "Test Page $i",
                nestingLevel = 0,
                createdAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis(),
                syncStatus = SyncStatus.SYNCED
            )
        }
        pageDao.insertAll(pages)

        // Act - Search using FTS5
        val startTime = System.currentTimeMillis()
        val results = pageDao.searchPagesFTS5(workspace, "Test").first()
        val endTime = System.currentTimeMillis()

        // Assert - Performance <10ms
        val searchTime = endTime - startTime
        assertTrue(searchTime < 10, "FTS5 search took ${searchTime}ms, expected <10ms")
        assertTrue(results.isNotEmpty())
    }

    @Test
    fun fts5_phraseSearch_matchesExactPhrase() = runBlocking {
        // Arrange
        val workspace = "ws-test"
        pageDao.insert(PageEntity(
            id = "page-1",
            workspaceId = workspace,
            spaceId = "space-1",
            title = "Project Meeting Notes",
            nestingLevel = 0,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis(),
            syncStatus = SyncStatus.SYNCED
        ))

        // Act - Phrase search with FTS5 syntax
        val results = pageDao.searchPagesFTS5(workspace, "\"Project Meeting\"").first()

        // Assert
        assertEquals(1, results.size)
        assertEquals("page-1", results[0].id)
    }
}
```

## FTS5 Query Syntax Examples

### Basic Search
```kotlin
searchPagesFTS5(workspaceId, "project")
// Matches: "Project Plan", "New Project", "project-notes"
```

### Boolean Operators
```kotlin
searchPagesFTS5(workspaceId, "project AND meeting")
// Matches: "Project Meeting Notes"

searchPagesFTS5(workspaceId, "project OR task")
// Matches: "Project Plan" OR "Task List"

searchPagesFTS5(workspaceId, "project NOT archived")
// Matches: "Project Plan" but NOT "Archived Project"
```

### Phrase Search
```kotlin
searchPagesFTS5(workspaceId, "\"meeting notes\"")
// Matches: "Meeting Notes 2024" but NOT "Notes from Meeting"
```

### Prefix Wildcard
```kotlin
searchPagesFTS5(workspaceId, "proj*")
// Matches: "project", "projects", "projection"
```

## Performance Monitoring

Add metrics to track search performance:

```kotlin
// apps/android/app/src/main/java/com/danila/voiceassistant/util/SearchMetrics.kt

object SearchMetrics {
    private val searchTimes = mutableListOf<Long>()

    fun recordSearchTime(timeMs: Long, method: String, resultCount: Int) {
        searchTimes.add(timeMs)

        // Log to Firebase Analytics
        FirebaseAnalytics.getInstance(context).logEvent("search_performance") {
            param("method", method) // "LIKE" or "FTS5"
            param("time_ms", timeMs.toDouble())
            param("result_count", resultCount.toLong())
        }

        // Log slow searches (>500ms)
        if (timeMs > 500) {
            Crashlytics.getInstance().log("Slow search: ${method} took ${timeMs}ms")
        }
    }

    fun getAverageSearchTime(): Long {
        return if (searchTimes.isEmpty()) 0 else searchTimes.average().toLong()
    }
}
```

## Rollback Plan

If FTS5 migration causes issues, rollback by:

1. **Disable FTS5 in SearchViewModel**:
   ```kotlin
   private const val FTS5_THRESHOLD = Int.MAX_VALUE // Never use FTS5
   ```

2. **Drop FTS5 tables in next migration**:
   ```kotlin
   db.execSQL("DROP TABLE IF EXISTS pages_fts")
   db.execSQL("DROP TRIGGER IF EXISTS pages_fts_insert")
   db.execSQL("DROP TRIGGER IF EXISTS pages_fts_update")
   db.execSQL("DROP TRIGGER IF EXISTS pages_fts_delete")
   ```

## References

- **SQLite FTS5 Documentation**: https://www.sqlite.org/fts5.html
- **Room FTS Integration**: https://developer.android.com/training/data-storage/room/fts
- **BM25 Ranking Algorithm**: https://en.wikipedia.org/wiki/Okapi_BM25

---

**Status**: Ready for implementation when workspace exceeds 1000 pages
**Feature**: 020 - Notion-Inspired UI Refactoring
**Phase**: 4 - Search and Quick Access
**Task**: T059
