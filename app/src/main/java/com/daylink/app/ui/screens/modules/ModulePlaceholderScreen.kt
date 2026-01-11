package com.daylink.app.ui.screens.modules

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.daylink.app.ui.components.modules.ModuleIconMapper
import com.daylink.app.ui.viewmodels.ModulesViewModel
import com.daylink.app.ui.viewmodels.ModulesUiState

/**
 * Generic placeholder screen for modules without native implementation.
 *
 * Displays module information with a "Coming Soon" message. This screen is shown
 * when a module doesn't have a dedicated native Android implementation yet.
 *
 * Features:
 * - Fetches module details from ViewModel
 * - Shows module icon (mapped from backend icon name)
 * - Displays module name and version
 * - Shows "Coming Soon" message with construction icon
 * - Displays module description
 * - Provides "Go Back" button for navigation
 *
 * @param identifier Module identifier (e.g., "agents", "agentpod")
 * @param navController Navigation controller for back navigation
 * @param modulesViewModel ViewModel for accessing module data (injected via Hilt)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModulePlaceholderScreen(
    identifier: String,
    navController: NavController,
    modulesViewModel: ModulesViewModel = hiltViewModel()
) {
    // Get UI state from ViewModel
    val uiState by modulesViewModel.uiState.collectAsState()

    // Find the specific module from the UI state
    val module = when (val state = uiState) {
        is ModulesUiState.Success -> state.allModules.find { it.identifier == identifier }
        else -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = module?.name ?: identifier.replaceFirstChar { it.uppercase() },
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Large module icon
                if (module != null) {
                    Icon(
                        imageVector = ModuleIconMapper.getIcon(module.icon),
                        contentDescription = null,
                        modifier = Modifier.size(80.dp),
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                }

                // Module name and version
                if (module != null) {
                    Text(
                        text = module.name,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "v${module.version}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(32.dp))
                }

                // "Coming Soon" card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Construction,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "Coming Soon",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Native implementation in development",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Module description
                if (module != null && module.description.isNotBlank()) {
                    Text(
                        text = module.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )

                    Spacer(modifier = Modifier.height(32.dp))
                }

                // Go Back button
                Button(
                    onClick = { navController.navigateUp() },
                    modifier = Modifier.fillMaxWidth(0.6f)
                ) {
                    Text("Go Back")
                }
            }
        }
    }
}
