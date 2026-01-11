package com.daylink.app.ui.content

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.daylink.app.data.local.entities.BlockEntity
import com.daylink.app.data.local.entities.PageEntity
import com.daylink.app.data.local.enums.BlockType
import com.daylink.app.ui.viewmodel.PageContentViewModel
import kotlinx.coroutines.launch

/**
 * PageContentScreen - Main screen for viewing and editing page content
 *
 * Features:
 * - Page title (displayLarge typography)
 * - Cover image (240dp height)
 * - Virtualized block list (LazyColumn)
 * - FAB for adding blocks
 * - Auto-save indicator
 * - Context menu on long-press
 *
 * Part of Feature 020: Phase 5 - User Story 3
 * Task: T068, T077
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageContentScreen(
    pageId: String,
    onNavigateBack: () -> Unit,
    viewModel: PageContentViewModel = hiltViewModel()
) {
    // Initialize ViewModel
    LaunchedEffect(pageId) {
        viewModel.initialize(pageId)
    }

    // Collect state
    val page by viewModel.pageState.collectAsState()
    val blocks by viewModel.blocksState.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()

    // T129: Scroll position persistence
    val scrollPosition by viewModel.scrollPosition.collectAsState()
    val scrollOffset by viewModel.scrollOffset.collectAsState()

    // Block insertion sheet state
    var showBlockInsertionSheet by remember { mutableStateOf(false) }

    // T136: Snackbar for undo functionality
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // DisposableEffect to save scroll position when navigating away
    DisposableEffect(pageId) {
        onDispose {
            // This will be called when navigating away
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Page") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Navigate back"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            // T077: FAB for adding blocks
            FloatingActionButton(
                onClick = { showBlockInsertionSheet = true },
                modifier = Modifier.testTag("fabAddBlock"),
                containerColor = MaterialTheme.colorScheme.primary
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Add block"
                )
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (isLoading) {
                // Loading indicator
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center)
                )
            } else if (page != null) {
                // Page content
                PageContentBody(
                    page = page!!,
                    blocks = blocks,
                    viewModel = viewModel,
                    initialScrollPosition = scrollPosition,
                    initialScrollOffset = scrollOffset,
                    onBlockDeleted = { deletedBlockType ->
                        // T136: Show undo snackbar
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = "Block deleted",
                                actionLabel = "Undo",
                                duration = SnackbarDuration.Short
                            )
                            if (result == SnackbarResult.ActionPerformed) {
                                viewModel.undoBlockDeletion()
                            }
                        }
                    }
                )
            } else if (errorMessage != null) {
                // Error message
                Text(
                    text = errorMessage ?: "Unknown error",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(16.dp)
                )
            }
        }

        // Block insertion sheet
        if (showBlockInsertionSheet) {
            BlockInsertionSheet(
                onBlockTypeSelected = { blockType ->
                    viewModel.insertBlockAtEnd(blockType)
                    showBlockInsertionSheet = false
                },
                onDismiss = { showBlockInsertionSheet = false }
            )
        }
    }
}

/**
 * Page content body with cover image, title, and blocks
 * T128: Enhanced with virtualized scrolling optimizations
 * T129: Scroll position persistence
 */
@Composable
private fun PageContentBody(
    page: PageEntity,
    blocks: List<BlockEntity>,
    viewModel: PageContentViewModel,
    initialScrollPosition: Int = 0,
    initialScrollOffset: Int = 0,
    onBlockDeleted: (BlockType) -> Unit = {}
) {
    // T128: Lazy list state for virtualized scrolling with initial position
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialScrollPosition,
        initialFirstVisibleItemScrollOffset = initialScrollOffset
    )

    // T128: Derived state for scroll-to-top button (doesn't trigger recomposition)
    val showScrollToTop by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 20
        }
    }

    val scope = rememberCoroutineScope()

    // T129: Save scroll position when scrolling
    LaunchedEffect(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset) {
        viewModel.saveScrollPosition(
            listState.firstVisibleItemIndex,
            listState.firstVisibleItemScrollOffset
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .testTag("pageContentList"),
            contentPadding = PaddingValues(bottom = 80.dp) // Space for FAB
        ) {
        // Cover image (if present)
        if (!page.coverImageUrl.isNullOrEmpty()) {
            item(key = "cover-image") {
                AsyncImage(
                    model = page.coverImageUrl,
                    contentDescription = "Page cover",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                        .testTag("pageCoverImage"),
                    contentScale = ContentScale.Crop
                )
            }
        }

        // Page title with icon
        item(key = "page-title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .testTag("pageTitle"),
                horizontalArrangement = Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Icon (if present)
                if (!page.icon.isNullOrEmpty()) {
                    Text(
                        text = page.icon,
                        fontSize = 32.sp,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                }

                // Title
                Text(
                    text = page.title,
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                    fontSize = 32.sp
                )
            }
        }

        // T128: Blocks with virtualized scrolling, stable keys, and content types
        items(
            items = blocks,
            key = { block -> block.id }, // Stable key for efficient recomposition
            contentType = { block -> block.type } // ViewHolder reuse by type
        ) { block ->
            BlockRenderer(
                block = block,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                onBlockClick = { clickedBlock ->
                    viewModel.selectBlock(clickedBlock.id)
                },
                onMetadataChange = { blockId, metadata ->
                    viewModel.updateBlockMetadata(blockId, metadata)
                },
                listItemNumber = if (block.type == BlockType.NUMBERED_LIST) {
                    // Calculate number based on previous numbered list blocks
                    blocks.take(blocks.indexOf(block))
                        .count { it.type == BlockType.NUMBERED_LIST } + 1
                } else null
            )
        }

        // Empty state (if no blocks)
        if (blocks.isEmpty()) {
            item {
                Text(
                    text = "Tap + to add content",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }
        }
    }

        // T128: Scroll-to-top FAB (appears after scrolling down)
        if (showScrollToTop) {
            FloatingActionButton(
                onClick = {
                    scope.launch {
                        listState.animateScrollToItem(0)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .padding(bottom = 80.dp), // Above the main FAB
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowUpward,
                    contentDescription = "Scroll to top"
                )
            }
        }
    }
}

/**
 * Simplified version for testing (accepts page/blocks directly)
 */
@Composable
fun PageContentScreen(
    page: PageEntity,
    blocks: List<BlockEntity>,
    onNavigateBack: () -> Unit,
    onBlockUpdate: (BlockEntity) -> Unit,
    enableAnimations: Boolean = false
) {
    // Lazy list state
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(page.title) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("pageContentList")
        ) {
            items(
                items = blocks,
                key = { it.id },
                contentType = { it.type }
            ) { block ->
                BlockRenderer(
                    block = block,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    onBlockClick = { onBlockUpdate(it) }
                )
            }
        }
    }
}
