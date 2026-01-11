// app/src/main/java/com/danila/voiceassistant/ui/theme/Theme.kt
package com.daylink.app.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.daylink.app.settings.AppSettings

// Coral/Amber light theme - Inspired by Next.js frontend (Feature 021)
private val ShadcnLightColors = lightColorScheme(
  primary = CoralPrimary,            // Coral brand color
  onPrimary = Color.White,
  primaryContainer = CoralLight,     // Light coral for containers
  onPrimaryContainer = Neutral900,
  secondary = Neutral500,            // neutral-500 (shadcn secondary text)
  onSecondary = Color.White,
  background = Color.White,
  onBackground = Neutral900,
  surface = Color.White,
  onSurface = Neutral900,
  surfaceVariant = Neutral100,       // neutral-100 (subtle bg)
  onSurfaceVariant = Neutral500,
  outline = Neutral200,              // neutral-200 (borders)
  error = Red500,
  tertiary = CoralDark               // Darker coral for emphasis
)

// Coral/Amber dark theme - Inspired by Next.js frontend (Feature 021)
private val ShadcnDarkColors = darkColorScheme(
  primary = CoralPrimary,            // Coral brand color
  onPrimary = Color.White,
  primaryContainer = CoralDark,      // Dark coral for containers
  onPrimaryContainer = Color.White,
  secondary = Neutral400,            // neutral-400 (shadcn dark secondary)
  onSecondary = Neutral950,
  background = Neutral950,           // neutral-950
  onBackground = Neutral50,
  surface = Neutral900,              // neutral-900
  onSurface = Neutral50,
  surfaceVariant = Neutral800,       // neutral-800
  onSurfaceVariant = Neutral400,
  outline = Neutral700,              // neutral-700 (dark borders)
  error = Red500,
  tertiary = CoralLight              // Light coral for emphasis
)

// Legacy color schemes (kept for compatibility)
private val DefaultLightColors = lightColorScheme(
  primary = Purple,
  secondary = Teal
)

private val DefaultDarkColors = darkColorScheme(
  primary = Purple,
  secondary = Teal,
  surface = SurfaceElev
)

@Composable
fun AppTheme(
  darkTheme: Boolean? = null,
  userMainColor: Color? = null,
  themeMode: AppSettings.ThemeMode? = null,
  content: @Composable () -> Unit
) {
  val context = LocalContext.current
  val mainColor = userMainColor ?: Color(AppSettings.getMainColor(context))
  val currentThemeMode = themeMode ?: AppSettings.getThemeMode(context)
  
  val useDarkTheme = when {
    darkTheme != null -> darkTheme
    currentThemeMode == AppSettings.ThemeMode.DARK -> true
    currentThemeMode == AppSettings.ThemeMode.LIGHT -> false
    else -> isSystemInDarkTheme() // SYSTEM mode
  }
  
  // Use shadcn color schemes with optional user-selected main color override
  val lightColors = ShadcnLightColors.copy(
    primary = if (userMainColor != null) mainColor else ShadcnLightColors.primary,
    primaryContainer = if (userMainColor != null) mainColor.copy(alpha = 0.1f) else ShadcnLightColors.primaryContainer
  )

  val darkColors = ShadcnDarkColors.copy(
    primary = if (userMainColor != null) mainColor else ShadcnDarkColors.primary,
    primaryContainer = if (userMainColor != null) mainColor.copy(alpha = 0.2f) else ShadcnDarkColors.primaryContainer
  )

  MaterialTheme(
    colorScheme = if (useDarkTheme) darkColors else lightColors,
    typography = AppTypography,
    content = content
  )
}
