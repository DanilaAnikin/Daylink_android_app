package com.daylink.app.ui.accessibility

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.daylink.app.ui.theme.VoiceAssistantTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.max
import kotlin.math.min

/**
 * Test for Color Contrast (Task T054)
 *
 * Tests:
 * - 4.5:1 contrast for normal text
 * - 3:1 contrast for large text (>=18sp)
 * - Manual checks with contrast analyzer
 * - Document findings
 * - Material3 color schemes meet standards
 *
 * Part of Feature 021 - Phase 5: Theming & Accessibility Tests
 */
@RunWith(AndroidJUnit4::class)
class ColorContrastTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    /**
     * Calculate contrast ratio between two colors
     * https://www.w3.org/TR/WCAG20-TECHS/G17.html
     */
    private fun calculateContrastRatio(color1: Color, color2: Color): Double {
        val lum1 = color1.luminance()
        val lum2 = color2.luminance()

        val lighter = max(lum1, lum2)
        val darker = min(lum1, lum2)

        return (lighter + 0.05) / (darker + 0.05)
    }

    @Test
    fun colorContrast_normalText_meetsWCAG() {
        // Arrange - Normal text (14sp-18sp) requires 4.5:1 contrast
        val textColor = Color.Black
        val backgroundColor = Color.White

        // Act
        val contrastRatio = calculateContrastRatio(textColor, backgroundColor)

        // Assert - Should meet WCAG AA (4.5:1 minimum)
        assert(contrastRatio >= 4.5) {
            "Normal text contrast ratio $contrastRatio does not meet WCAG AA (4.5:1)"
        }
    }

    @Test
    fun colorContrast_largeText_meetsWCAG() {
        // Arrange - Large text (>=18sp) requires 3:1 contrast
        val textColor = Color(0xFF666666) // Gray text
        val backgroundColor = Color.White

        // Act
        val contrastRatio = calculateContrastRatio(textColor, backgroundColor)

        // Assert - Should meet WCAG AA for large text (3:1 minimum)
        assert(contrastRatio >= 3.0) {
            "Large text contrast ratio $contrastRatio does not meet WCAG AA (3:1)"
        }
    }

    @Test
    fun colorContrast_material3OnSurface_meetsStandards() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                val surface = androidx.compose.material3.MaterialTheme.colorScheme.surface
                val onSurface = androidx.compose.material3.MaterialTheme.colorScheme.onSurface

                val contrastRatio = calculateContrastRatio(onSurface, surface)

                // Display for manual verification
                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = "Contrast Ratio: ${String.format("%.2f", contrastRatio)}:1",
                        fontSize = 16.sp
                    )

                    androidx.compose.material3.Surface(
                        color = surface,
                        modifier = androidx.compose.ui.Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                    ) {
                        androidx.compose.material3.Text(
                            text = "Sample Text on Surface",
                            color = onSurface,
                            modifier = androidx.compose.ui.Modifier.padding(16.dp)
                        )
                    }
                }

                // Assert programmatically
                assert(contrastRatio >= 4.5) {
                    "Material3 onSurface/surface contrast $contrastRatio does not meet WCAG AA (4.5:1)"
                }
            }
        }

        // Visual verification
        composeTestRule.onNodeWithText("Sample Text on Surface").assertIsDisplayed()
    }

    @Test
    fun colorContrast_material3Primary_meetsStandards() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                val primary = androidx.compose.material3.MaterialTheme.colorScheme.primary
                val onPrimary = androidx.compose.material3.MaterialTheme.colorScheme.onPrimary

                val contrastRatio = calculateContrastRatio(onPrimary, primary)

                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = "Primary Contrast: ${String.format("%.2f", contrastRatio)}:1",
                        fontSize = 16.sp
                    )

                    androidx.compose.material3.Button(
                        onClick = {},
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = primary,
                            contentColor = onPrimary
                        )
                    ) {
                        androidx.compose.material3.Text("Primary Button")
                    }
                }

                // Assert
                assert(contrastRatio >= 4.5) {
                    "Material3 onPrimary/primary contrast $contrastRatio does not meet WCAG AA (4.5:1)"
                }
            }
        }

        composeTestRule.onNodeWithText("Primary Button").assertIsDisplayed()
    }

    @Test
    fun colorContrast_errorText_meetsStandards() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme {
                val error = androidx.compose.material3.MaterialTheme.colorScheme.error
                val background = androidx.compose.material3.MaterialTheme.colorScheme.background

                val contrastRatio = calculateContrastRatio(error, background)

                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = "Error Contrast: ${String.format("%.2f", contrastRatio)}:1",
                        fontSize = 16.sp
                    )

                    androidx.compose.material3.Text(
                        text = "Error message text",
                        color = error,
                        fontSize = 16.sp
                    )
                }

                // Assert - Error text should be highly visible
                assert(contrastRatio >= 4.5) {
                    "Error text contrast $contrastRatio does not meet WCAG AA (4.5:1)"
                }
            }
        }

        composeTestRule.onNodeWithText("Error message text").assertIsDisplayed()
    }

    @Test
    fun colorContrast_disabledText_visible() {
        // Arrange
        val disabledTextColor = Color(0xFF999999) // Typical disabled text color
        val backgroundColor = Color.White

        // Act
        val contrastRatio = calculateContrastRatio(disabledTextColor, backgroundColor)

        // Note: WCAG allows lower contrast for disabled elements, but should still be somewhat visible
        // Typically aim for at least 2:1 for disabled text
        assert(contrastRatio >= 2.0) {
            "Disabled text contrast $contrastRatio is too low (minimum 2:1)"
        }
    }

    @Test
    fun colorContrast_darkTheme_meetsStandards() {
        // Arrange & Act
        composeTestRule.setContent {
            VoiceAssistantTheme(darkTheme = true) {
                val surface = androidx.compose.material3.MaterialTheme.colorScheme.surface
                val onSurface = androidx.compose.material3.MaterialTheme.colorScheme.onSurface

                val contrastRatio = calculateContrastRatio(onSurface, surface)

                androidx.compose.foundation.layout.Column {
                    androidx.compose.material3.Text(
                        text = "Dark Theme Contrast: ${String.format("%.2f", contrastRatio)}:1",
                        fontSize = 16.sp
                    )

                    androidx.compose.material3.Surface(
                        color = surface,
                        modifier = androidx.compose.ui.Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                    ) {
                        androidx.compose.material3.Text(
                            text = "Dark theme text",
                            color = onSurface,
                            modifier = androidx.compose.ui.Modifier.padding(16.dp)
                        )
                    }
                }

                // Assert
                assert(contrastRatio >= 4.5) {
                    "Dark theme contrast $contrastRatio does not meet WCAG AA (4.5:1)"
                }
            }
        }

        composeTestRule.onNodeWithText("Dark theme text").assertIsDisplayed()
    }

    @Test
    fun colorContrast_statusColors_meetsStandards() {
        // Arrange - Test common status colors
        val statusColors = mapOf(
            "Success" to Color(0xFF4CAF50), // Green
            "Warning" to Color(0xFFFF9800), // Orange
            "Error" to Color(0xFFF44336), // Red
            "Info" to Color(0xFF2196F3) // Blue
        )

        statusColors.forEach { (status, color) ->
            // Act - Check against white background
            val contrastRatio = calculateContrastRatio(color, Color.White)

            // Assert - Should meet WCAG AA for large text (3:1) at minimum
            assert(contrastRatio >= 3.0) {
                "$status color contrast $contrastRatio does not meet WCAG AA for large text (3:1)"
            }
        }
    }

    @Test
    fun colorContrast_severityBadges_readable() {
        // Arrange - Test severity badge colors with white text
        val severityColors = mapOf(
            "CRITICAL" to Color(0xFFF44336), // Red
            "HIGH" to Color(0xFFFF9800), // Orange
            "MEDIUM" to Color(0xFFFFC107), // Yellow
            "LOW" to Color(0xFF4CAF50) // Green
        )

        severityColors.forEach { (severity, bgColor) ->
            // Act - Check white text on colored background
            val contrastRatioWhite = calculateContrastRatio(Color.White, bgColor)
            val contrastRatioBlack = calculateContrastRatio(Color.Black, bgColor)

            // Use whichever text color provides better contrast
            val bestContrast = max(contrastRatioWhite, contrastRatioBlack)

            // Assert - Should meet WCAG AA
            assert(bestContrast >= 4.5) {
                "$severity badge contrast $bestContrast does not meet WCAG AA (4.5:1)"
            }
        }
    }

    @Test
    fun colorContrast_linkText_distinguishable() {
        // Arrange
        val linkColor = Color(0xFF2196F3) // Blue link
        val normalTextColor = Color.Black
        val backgroundColor = Color.White

        // Act
        val linkContrast = calculateContrastRatio(linkColor, backgroundColor)
        val textContrast = calculateContrastRatio(normalTextColor, backgroundColor)

        // Assert - Links should be distinguishable and meet contrast requirements
        assert(linkContrast >= 3.0) {
            "Link color contrast $linkContrast does not meet WCAG AA (3:1)"
        }

        assert(linkContrast != textContrast) {
            "Link color should be distinguishable from normal text"
        }
    }
}
