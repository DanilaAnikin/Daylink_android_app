package com.daylink.app.ui.components.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daylink.app.util.WorkspaceAvatarUtils

/**
 * WorkspaceAvatar - Composable for displaying workspace avatar with initials.
 *
 * Part of Feature 019: Android Workspace and Spaces Architecture Parity.
 * Displays a circular avatar with workspace initials on a colored background.
 *
 * **Features**:
 * - Deterministic color generation based on workspace name
 * - First 2 uppercase letters as initials
 * - Material3 design system compliance
 * - Configurable size
 *
 * **Design**:
 * - Circle shape with solid color background
 * - White text for high contrast
 * - Responsive font sizing based on avatar size
 *
 * **Usage**:
 * ```
 * WorkspaceAvatar(
 *     workspaceName = "Engineering Team",
 *     size = 40.dp
 * )
 * ```
 *
 * @param workspaceName Name of workspace (used for initials and color)
 * @param size Diameter of avatar circle (default: 40.dp)
 * @param modifier Optional modifier for layout customization
 *
 * @since 2025-10-18
 */
@Composable
fun WorkspaceAvatar(
    workspaceName: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    val initials = WorkspaceAvatarUtils.getAvatarInitials(workspaceName)
    val backgroundColor = WorkspaceAvatarUtils.getAvatarColor(workspaceName)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            color = Color.White,
            fontSize = (size.value * 0.4).sp, // 40% of avatar size
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelLarge
        )
    }
}
