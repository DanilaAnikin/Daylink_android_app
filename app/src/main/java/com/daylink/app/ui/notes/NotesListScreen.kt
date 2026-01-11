package com.daylink.app.ui.notes

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.*
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.daylink.app.ui.notes.components.FilterBottomSheet
import com.daylink.app.ui.notes.components.NoteCard
import com.google.accompanist.swiperefresh.SwipeRefresh
import com.google.accompanist.swiperefresh.rememberSwipeRefreshState

/**
 * NotesListScreen - Google Keep-style notes list with grid/list view
 *
 * Features:
 * - TopAppBar with search, view toggle, filter button
 * - LazyVerticalGrid (2 columns) or LazyColumn based on viewMode
 * - Pull-to-refresh
 * - FAB for create
 * - Empty states
 * - Filter bottom sheet
 *
 * @param onNavigateToNoteDetail Navigate to note detail/edit screen
 * @param onNavigateToNoteCreate Navigate to create new note screen
 * @param viewModel NotesListViewModel for state management
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun NotesListScreen(
    onNavigateToNoteDetail: (String) -> Unit,
    onNavigateToNoteCreate: () -> Unit,
    viewModel: NotesListViewModel = hiltViewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val connectivityManager = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    val isOnline = connectivityManager.activeNetwork != null

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Notes",
                        modifier = Modifier.semantics { heading() }
                    )
                },
                actions = {
                    // View mode toggle
                    IconButton(
                        onClick = {
                            viewModel.onViewModeToggle()
                        },
                        modifier = Modifier.semantics {
                            contentDescription = "Toggle between grid and list view"
                        }
                    ) {
                        Icon(
                            imageVector = if (uiState.viewMode == ViewMode.GRID) Icons.Default.ViewList else Icons.Default.GridView,
                            contentDescription = if (uiState.viewMode == ViewMode.GRID) "Switch to list view" else "Switch to grid view"
                        )
                    }

                    // Filter button
                    IconButton(
                        onClick = { viewModel.onToggleFilterSheet() },
                        modifier = Modifier.semantics {
                            contentDescription = "Open filter options"
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = "Filter notes"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToNoteCreate,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.semantics {
                    contentDescription = "Create new note"
                }
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Create note"
                )
            }
        },
        modifier = modifier
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Search bar with local state for immediate UI updates
            var searchQuery by remember { mutableStateOf(uiState.filterOptions.search ?: "") }

            // Sync local state when filter options change from ViewModel
            LaunchedEffect(uiState.filterOptions.search) {
                searchQuery = uiState.filterOptions.search ?: ""
            }

            SearchBar(
                query = searchQuery,
                onQueryChange = { newQuery ->
                    searchQuery = newQuery  // Update local state immediately for UI
                    viewModel.onSearchQueryChange(newQuery)  // Send to ViewModel for debounced filtering
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            // Content area with pull-to-refresh
            SwipeRefresh(
                state = rememberSwipeRefreshState(uiState.isLoading),
                onRefresh = { viewModel.onRefresh() },
                modifier = Modifier.fillMaxSize()
            ) {
                when {
                    uiState.isLoading && uiState.notes.isEmpty() -> {
                        LoadingState()
                    }
                    uiState.error != null && uiState.notes.isEmpty() -> {
                        ErrorState(
                            message = uiState.error ?: "Unknown error",
                            onRetry = { viewModel.onRefresh() }
                        )
                    }
                    uiState.notes.isEmpty() -> {
                        EmptyNotesState(
                            hasFilters = uiState.filterOptions.isActive
                        )
                    }
                    else -> {
                        if (uiState.viewMode == ViewMode.GRID) {
                            NotesGrid(
                                notes = uiState.notes,
                                onNoteClick = onNavigateToNoteDetail,
                                onPinClick = { noteId -> viewModel.onTogglePin(noteId) },
                                onDeleteClick = { noteId -> viewModel.onDeleteNote(noteId) }
                            )
                        } else {
                            NotesList(
                                notes = uiState.notes,
                                onNoteClick = onNavigateToNoteDetail,
                                onPinClick = { noteId -> viewModel.onTogglePin(noteId) },
                                onDeleteClick = { noteId -> viewModel.onDeleteNote(noteId) }
                            )
                        }
                    }
                }
            }
        }

        // Filter bottom sheet
        if (uiState.isFilterSheetOpen) {
            val sheetState = rememberModalBottomSheetState()
            FilterBottomSheet(
                sheetState = sheetState,
                filterOptions = uiState.filterOptions,
                availableTags = uiState.availableTags,
                onFilterChange = { options ->
                    viewModel.onFilterOptionsChange(options)
                },
                onDismiss = { viewModel.onToggleFilterSheet() }
            )
        }
    }
}

/**
 * Search bar with search icon
 */
@Composable
private fun SearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier,
        placeholder = { Text("Search notes...") },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search icon"
            )
        },
        singleLine = true,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedContainerColor = MaterialTheme.colorScheme.surface
        )
    )
}

/**
 * Notes displayed in a 2-column grid
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotesGrid(
    notes: List<com.daylink.app.domain.models.NoteListItem>,
    onNoteClick: (String) -> Unit,
    onPinClick: (String) -> Unit,
    onDeleteClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        items(notes, key = { it.id }) { note ->
            NoteCard(
                note = note,
                onClick = { onNoteClick(note.id) },
                onPinClick = { onPinClick(note.id) },
                onDeleteClick = { onDeleteClick(note.id) },
                modifier = Modifier.animateItemPlacement()
            )
        }
    }
}

/**
 * Notes displayed in a single-column list
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NotesList(
    notes: List<com.daylink.app.domain.models.NoteListItem>,
    onNoteClick: (String) -> Unit,
    onPinClick: (String) -> Unit,
    onDeleteClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
    ) {
        items(notes, key = { it.id }) { note ->
            NoteCard(
                note = note,
                onClick = { onNoteClick(note.id) },
                onPinClick = { onPinClick(note.id) },
                onDeleteClick = { onDeleteClick(note.id) },
                modifier = Modifier
                    .fillMaxWidth()
                    .animateItemPlacement()
            )
        }
    }
}

/**
 * Loading state with shimmer effect
 */
@Composable
private fun LoadingState(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator()
    }
}

/**
 * Error state with retry button
 */
@Composable
private fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.error
            )
            Button(onClick = onRetry) {
                Text("Retry")
            }
        }
    }
}

/**
 * Empty state when no notes exist
 */
@Composable
private fun EmptyNotesState(
    hasFilters: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(32.dp)
        ) {
            Text(
                text = if (hasFilters) "No notes match your filters" else "No notes yet",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (hasFilters) "Try adjusting your filters" else "Tap + to create your first note",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
