package com.daylink.app.ui.components.issue

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.daylink.app.data.local.enums.Severity

/**
 * T079: SeverityDropdown.kt - DropdownMenu for severity selection
 *
 * Features:
 * - CRITICAL/HIGH/MEDIUM/LOW options
 * - Color-coded icons (red/orange/yellow/gray)
 * - Material3 DropdownMenu
 * - Accessibility support
 */
@Composable
fun SeverityDropdown(
    selectedSeverity: Severity,
    onSeveritySelected: (Severity) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { if (enabled) expanded = true },
            enabled = enabled,
            modifier = Modifier.semantics {
                contentDescription = "Severity selector, current: ${selectedSeverity.name.lowercase()}"
            }
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SeverityIndicator(severity = selectedSeverity)
                Text(text = selectedSeverity.name)
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Expand severity menu"
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.semantics {
                contentDescription = "Severity options menu"
            }
        ) {
            Severity.entries.forEach { severity ->
                DropdownMenuItem(
                    text = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SeverityIndicator(severity = severity)
                            Text(text = severity.name)
                        }
                    },
                    onClick = {
                        onSeveritySelected(severity)
                        expanded = false
                    },
                    modifier = Modifier.semantics {
                        contentDescription = "${severity.name.lowercase()} severity option"
                    }
                )
            }
        }
    }
}

@Composable
private fun SeverityIndicator(
    severity: Severity,
    modifier: Modifier = Modifier
) {
    val color = when (severity) {
        Severity.CRITICAL -> Color(0xFFFF3B30) // Red
        Severity.HIGH -> Color(0xFFFF9500) // Orange
        Severity.MEDIUM -> Color(0xFFFFCC00) // Yellow
        Severity.LOW -> Color(0xFF8E8E93) // Gray
    }

    Box(
        modifier = modifier
            .size(16.dp)
            .background(color, shape = MaterialTheme.shapes.small)
            .semantics {
                contentDescription = "${severity.name.lowercase()} severity indicator"
            }
    )
}

/**
 * Impact dropdown similar to Severity
 */
@Composable
fun ImpactDropdown(
    selectedImpact: com.daylink.app.data.local.enums.Impact,
    onImpactSelected: (com.daylink.app.data.local.enums.Impact) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { if (enabled) expanded = true },
            enabled = enabled,
            modifier = Modifier.semantics {
                contentDescription = "Impact selector, current: ${selectedImpact.name.lowercase()}"
            }
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ImpactIndicator(impact = selectedImpact)
                Text(text = "Impact: ${selectedImpact.name}")
                Icon(
                    imageVector = Icons.Default.ArrowDropDown,
                    contentDescription = "Expand impact menu"
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.semantics {
                contentDescription = "Impact options menu"
            }
        ) {
            com.daylink.app.data.local.enums.Impact.entries.forEach { impact ->
                DropdownMenuItem(
                    text = {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ImpactIndicator(impact = impact)
                            Text(text = impact.name)
                        }
                    },
                    onClick = {
                        onImpactSelected(impact)
                        expanded = false
                    },
                    modifier = Modifier.semantics {
                        contentDescription = "${impact.name.lowercase()} impact option"
                    }
                )
            }
        }
    }
}

@Composable
private fun ImpactIndicator(
    impact: com.daylink.app.data.local.enums.Impact,
    modifier: Modifier = Modifier
) {
    val color = when (impact) {
        com.daylink.app.data.local.enums.Impact.HIGH -> Color(0xFFFF9500) // Orange
        com.daylink.app.data.local.enums.Impact.MEDIUM -> Color(0xFFFFCC00) // Yellow
        com.daylink.app.data.local.enums.Impact.LOW -> Color(0xFF8E8E93) // Gray
    }

    Box(
        modifier = modifier
            .size(16.dp)
            .background(color, shape = MaterialTheme.shapes.small)
            .semantics {
                contentDescription = "${impact.name.lowercase()} impact indicator"
            }
    )
}

@Preview(showBackground = true)
@Composable
private fun SeverityDropdownPreview() {
    MaterialTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SeverityDropdown(
                selectedSeverity = Severity.HIGH,
                onSeveritySelected = {}
            )

            ImpactDropdown(
                selectedImpact = com.daylink.app.data.local.enums.Impact.MEDIUM,
                onImpactSelected = {}
            )
        }
    }
}
