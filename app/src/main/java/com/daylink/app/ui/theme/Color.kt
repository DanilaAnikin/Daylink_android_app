// app/src/main/java/com/danila/voiceassistant/ui/theme/Color.kt
package com.daylink.app.ui.theme

import androidx.compose.ui.graphics.Color

// Legacy colors (kept for compatibility)
val Purple = Color(0xFF7C4DFF)
val PurpleDark = Color(0xFF6200EA)
val Teal = Color(0xFF03DAC6)
val SurfaceElev = Color(0xFF1E1E1E)

// shadcn/ui neutral palette - Light theme colors
val Neutral900 = Color(0xFF18181B) // Primary text
val Neutral500 = Color(0xFF71717A) // Secondary text
val Neutral200 = Color(0xFFE4E4E7) // Borders
val Neutral100 = Color(0xFFF4F4F5) // Surface variant

// shadcn/ui neutral palette - Dark theme colors
val Neutral50 = Color(0xFFFAFAFA)   // Dark primary text
val Neutral400 = Color(0xFFA1A1AA)  // Dark secondary text
val Neutral700 = Color(0xFF3F3F46)  // Dark borders
val Neutral800 = Color(0xFF27272A)  // Dark surface variant
val Neutral950 = Color(0xFF09090B)  // Dark background

// Coral/Amber theme - Inspired by Next.js frontend (Feature 021)
// Primary coral colors (HSL: 16 60% 59% converted to RGB)
val CoralPrimary = Color(0xFFE07856)    // Main coral brand color
val CoralDark = Color(0xFFC96A44)       // Darker coral for hover states
val CoralLight = Color(0xFFEE9575)      // Lighter coral for backgrounds

// Accent colors
val Blue500 = Color(0xFF3B82F6)     // For @ mentions
val Red500 = Color(0xFFEF4444)      // For errors and unread badges
val Green500 = Color(0xFF10B981)    // For connection status
val Amber500 = Color(0xFFD97757)    // For reconnecting status
