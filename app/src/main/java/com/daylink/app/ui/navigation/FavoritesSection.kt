package com.daylink.app.ui.navigation

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.entities.FavoriteEntity
import com.daylink.app.data.local.enums.FavoriteTargetType

/**
 * Horizontal scrolling favorites section.
 *
 * Features:
 * - Horizontal LazyRow for smooth scrolling
 * - Emoji icon + title for each favorite
 * - Tap to navigate to favorited item
 * - Long-press to remove from favorites
 * - Max 50 favorites per workspace (enforced in repository)
 * - Empty state when no favorites
 *
 * Part of Feature 020: Phase 4 - User Story 2 (Search and Quick Access)
 * Task: T055
 *
 * ## Performance Targets
 * - Favorites load: <500ms
 * - Scroll FPS: 60fps
 *
 * ## Accessibility
 * - Long-press haptic feedback
 * - Screen reader labels
 * - Keyboard navigation support
 *
 * @param favorites List of favorite entities (sorted by sortOrder)
 * @param onFavoriteClick Callback when favorite tapped (navigates to target)
 * @param onFavoriteRemove Callback when favorite long-pressed (remove from favorites)
 * @param getFavoriteTitle Function to resolve title from target entity (default: use targetId)
 * @param getFavoriteIcon Function to resolve icon from target entity (default: use target type emoji)
 * @param modifier Modifier for the section
 */
@Composable
fun FavoritesSection(
    favorites: List<FavoriteEntity>,
    onFavoriteClick: (FavoriteEntity) -> Unit,
    onFavoriteRemove: (Int) -> Unit,
    getFavoriteTitle: (FavoriteEntity) -> String = { it.targetId },
    getFavoriteIcon: (FavoriteEntity) -> String = { getDefaultIcon(it.targetType) },
    modifier: Modifier = Modifier
) {
    if (favorites.isEmpty()) {
        EmptyFavoritesState(modifier = modifier)
        return
    }

    Column(modifier = modifier) {
        // Section header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "FAVORITES",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${favorites.size}/50",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Horizontal scrolling favorites
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("favorites_list"),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(favorites, key = { it.id }) { favorite ->
                FavoriteItem(
                    title = getFavoriteTitle(favorite),
                    icon = getFavoriteIcon(favorite),
                    targetType = favorite.targetType,
                    onClick = { onFavoriteClick(favorite) },
                    onLongClick = { onFavoriteRemove(favorite.id) }
                )
            }
        }
    }
}

/**
 * Individual favorite item card.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteItem(
    title: String,
    icon: String,
    targetType: FavoriteTargetType,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .width(120.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("favorite_item")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Icon (emoji)
            Text(
                text = icon,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            // Title
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Target type badge
            Text(
                text = when (targetType) {
                    FavoriteTargetType.PAGE -> "Page"
                    FavoriteTargetType.PROJECT -> "Project"
                    FavoriteTargetType.SPACE -> "Space"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

/**
 * Empty state when no favorites.
 */
@Composable
private fun EmptyFavoritesState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "⭐",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "No favorites yet",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Long-press items to add to favorites",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Get default icon for target type.
 *
 * Used when target entity doesn't have custom icon.
 */
private fun getDefaultIcon(targetType: FavoriteTargetType): String {
    return when (targetType) {
        FavoriteTargetType.PAGE -> "📄"
        FavoriteTargetType.PROJECT -> "📁"
        FavoriteTargetType.SPACE -> "🗂️"
    }
}

/**
 * Preview: Favorites with items
 */
@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun FavoritesSectionPreview() {
    MaterialTheme {
        val sampleFavorites = listOf(
            FavoriteEntity(
                id = 1,
                workspaceId = "ws-1",
                targetType = FavoriteTargetType.PAGE,
                targetId = "page-1",
                sortOrder = 0,
                addedAt = System.currentTimeMillis()
            ),
            FavoriteEntity(
                id = 2,
                workspaceId = "ws-1",
                targetType = FavoriteTargetType.PROJECT,
                targetId = "project-1",
                sortOrder = 1,
                addedAt = System.currentTimeMillis()
            ),
            FavoriteEntity(
                id = 3,
                workspaceId = "ws-1",
                targetType = FavoriteTargetType.SPACE,
                targetId = "space-1",
                sortOrder = 2,
                addedAt = System.currentTimeMillis()
            )
        )

        FavoritesSection(
            favorites = sampleFavorites,
            onFavoriteClick = {},
            onFavoriteRemove = {},
            getFavoriteTitle = { favorite ->
                when (favorite.targetType) {
                    FavoriteTargetType.PAGE -> "Meeting Notes"
                    FavoriteTargetType.PROJECT -> "Q4 Launch"
                    FavoriteTargetType.SPACE -> "Engineering"
                }
            }
        )
    }
}

/**
 * Preview: Empty favorites
 */
@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
private fun EmptyFavoritesSectionPreview() {
    MaterialTheme {
        FavoritesSection(
            favorites = emptyList(),
            onFavoriteClick = {},
            onFavoriteRemove = {}
        )
    }
}
