package com.daylink.app.ui.screens.modules

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.navigation.NavController
import com.daylink.app.data.config.ServerConfigDataSource

/**
 * WebView-based module screen that loads the web frontend implementation.
 *
 * This screen displays a module's web interface by loading the corresponding
 * page from the frontend URL. It provides a bridge between the native Android
 * app and the Next.js web frontend for modules that don't have native implementations.
 *
 * Features:
 * - Loads module frontend from {frontendUrl}/pluggable-modules/{identifier}
 * - Shows loading indicator while page loads
 * - Provides refresh button in TopAppBar
 * - Enables JavaScript for full web functionality
 * - Handles navigation with back button
 *
 * URL Construction:
 * - Gets frontendUrl from ServerConfigDataSource
 * - Constructs module URL: https://staging.daylink.ai/pluggable-modules/agents
 * - Supports both instance discovery and legacy configurations
 *
 * @param identifier Module identifier (e.g., "agents", "agentpod", "notes")
 * @param moduleName Human-readable module name for TopAppBar
 * @param navController Navigation controller for back navigation
 */
@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModuleWebViewScreen(
    identifier: String,
    moduleName: String,
    navController: NavController
) {
    val context = LocalContext.current
    val serverConfigDataSource = remember { ServerConfigDataSource(context) }
    val config = remember { serverConfigDataSource.getConfiguration() }

    // Construct module URL
    val moduleUrl = remember(identifier, config.frontendUrl) {
        "${config.frontendUrl.trimEnd('/')}/pluggable-modules/$identifier"
    }

    var isLoading by remember { mutableStateOf(true) }
    var webView: WebView? by remember { mutableStateOf(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = moduleName,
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
                },
                actions = {
                    IconButton(
                        onClick = { webView?.reload() }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh"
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
        ) {
            // WebView
            AndroidView(
                factory = { androidViewContext ->
                    WebView(androidViewContext).apply {
                        // Configure WebView settings
                        settings.apply {
                            javaScriptEnabled = true // Required for Next.js frontend
                            domStorageEnabled = true // Required for localStorage/sessionStorage
                            databaseEnabled = true
                            setSupportZoom(true)
                            builtInZoomControls = true
                            displayZoomControls = false
                            loadWithOverviewMode = true
                            useWideViewPort = true
                        }

                        // Set WebView client to handle page events
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                isLoading = false
                            }

                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: android.graphics.Bitmap?
                            ) {
                                super.onPageStarted(view, url, favicon)
                                isLoading = true
                            }
                        }

                        // Store reference for refresh functionality
                        webView = this

                        // Load module URL
                        loadUrl(moduleUrl)
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    // Update WebView if needed (e.g., URL changes)
                    if (view.url != moduleUrl) {
                        view.loadUrl(moduleUrl)
                    }
                }
            )

            // Loading indicator
            if (isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}
