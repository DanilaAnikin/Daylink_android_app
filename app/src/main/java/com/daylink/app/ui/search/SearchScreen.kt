package com.daylink.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.data.local.entities.PageEntity
import com.daylink.app.ui.viewmodel.SearchViewModel

/**
 * Full-screen search interface.
 *
 * Features:
 * - Auto-focus keyboard on open
 * - Real-time search with 300ms debounce
 * - Highlight matching text in results
 * - Tap result to navigate to page
 * - Offline indicator for unsynced content
 * - Empty state for no results
 *
 * Part of Feature 020: Phase 4 - User Story 2 (Search and Quick Access)
 * Task: T054
 *
 * ## Performance Targets
 * - Initial render: <500ms
 * - Keyboard focus: Immediate
 * - Search results: <1s
 *
 * ## Accessibility
 * - Keyboard navigation support
 * - Screen reader labels
 * - Test tags for UI testing
 *
 * @param onNavigateBack Callback when back button pressed
 * @param onPageClick Callback when search result clicked (pageId)
 * @param viewModel SearchViewModel (injected via Hilt)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    onNavigateBack: () -> Unit,
    onPageClick: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel()
) {
    val searchState by viewModel.searchState.collectAsState()
    val focusRequester = remember { FocusRequester() }

    // Auto-focus keyboard on screen open
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Scaffold(
        topBar = {
            SearchTopBar(
                query = searchState.query,
                onQueryChange = { viewModel.setSearchQuery(it) },
                onClearQuery = { viewModel.clearSearch() },
                onNavigateBack = onNavigateBack,
                focusRequester = focusRequester
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            when {
                searchState.isLoading -> {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                searchState.error != null -> {
                    ErrorMessage(
                        message = searchState.error!!,
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                searchState.results.isEmpty() && searchState.query.isNotBlank() -> {
                    EmptyState(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                searchState.query.isBlank() -> {
                    SearchPlaceholder(
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
                else -> {
                    Column {
                        // Offline indicator
                        if (searchState.isOfflineSearch) {
                            OfflineIndicator()
                        }

                        // Search results
                        SearchResultsList(
                            results = searchState.results,
                            query = searchState.query,
                            onPageClick = onPageClick
                        )
                    }
                }
            }
        }
    }
}

/**
 * Search top bar with input field.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClearQuery: () -> Unit,
    onNavigateBack: () -> Unit,
    focusRequester: FocusRequester
) {
    TopAppBar(
        title = {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search pages...") },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.0f),
                    unfocusedIndicatorColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.0f)
                ),
                trailingIcon = {
                    if (query.isNotBlank()) {
                        IconButton(onClick = onClearQuery) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search")
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("search_input_field")
            )
        },
        navigationIcon = {
            IconButton(onClick = onNavigateBack) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Back")
            }
        }
    )
}

/**
 * Offline indicator banner.
 */
@Composable
private fun OfflineIndicator() {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("offline_indicator")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "📴",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(end = 8.dp)
            )
            Text(
                text = "Searching offline content",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onTertiaryContainer
            )
        }
    }
}

/**
 * Search results list.
 */
@Composable
private fun SearchResultsList(
    results: List<PageEntity>,
    query: String,
    onPageClick: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(results, key = { it.id }) { page ->
            SearchResultItem(
                page = page,
                query = query,
                onClick = { onPageClick(page.id) }
            )
        }
    }
}

/**
 * Individual search result item.
 */
@Composable
private fun SearchResultItem(
    page: PageEntity,
    query: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("search_result_item")
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Page Icon
            Text(
                text = page.icon ?: "📄",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.size(24.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column {
                // Page Title (with highlighted match)
                Text(
                    text = highlightMatch(page.title, query),
                    style = MaterialTheme.typography.bodyLarge
                )

                // Sync status indicator
                if (page.syncStatus.name != "SYNCED") {
                    Text(
                        text = "Offline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/**
 * Empty state when no results found.
 */
@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "🔍",
            style = MaterialTheme.typography.displayMedium
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "No results found",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Try a different search term",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Placeholder when search is empty.
 */
@Composable
private fun SearchPlaceholder(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "🔎",
            style = MaterialTheme.typography.displayMedium
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Search your workspace",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Find pages, projects, and more",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Error message.
 */
@Composable
private fun ErrorMessage(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "⚠️",
            style = MaterialTheme.typography.displayMedium
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Error: $message",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error
        )
    }
}

/**
 * Highlight matching text in search results.
 *
 * Makes query substring bold within result text.
 * Case-insensitive matching.
 */
private fun highlightMatch(text: String, query: String): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)

    return buildAnnotatedString {
        val startIndex = text.indexOf(query, ignoreCase = true)
        if (startIndex == -1) {
            append(text)
        } else {
            append(text.substring(0, startIndex))
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(text.substring(startIndex, startIndex + query.length))
            }
            append(text.substring(startIndex + query.length))
        }
    }
}
