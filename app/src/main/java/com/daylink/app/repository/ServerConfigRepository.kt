package com.daylink.app.repository

import android.content.Context
import android.util.Log
import com.daylink.app.data.config.*
import com.daylink.app.network.ConnectivityTester
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * ServerConfigRepository (T020)
 *
 * Business logic for server configuration management.
 * Coordinates validation, connectivity testing, and persistence.
 *
 * Dependencies:
 * - ServerConfigDataSource: Persistence layer
 * - ConnectivityTester: Network reachability testing
 * - UrlValidator: Format and security validation
 *
 * Thread Safety: All suspend functions run on Dispatchers.IO
 */
@Singleton
class ServerConfigRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val connectivityTester: ConnectivityTester
) {
    private val TAG = "ServerConfigRepository"

    private val dataSource = ServerConfigDataSource(context)
    private val urlValidator = UrlValidator()

    /**
     * Get current configuration from persistent storage
     *
     * @return Result with ServerConfiguration or error
     */
    suspend fun getCurrentConfiguration(): Result<ServerConfiguration> = withContext(Dispatchers.IO) {
        try {
            val config = dataSource.getConfiguration()
            Result.success(config)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get current configuration", e)
            Result.failure(e)
        }
    }

    /**
     * Validate and save configuration (T020)
     *
     * Flow:
     * 1. Validate URL format (urlValidator)
     * 2. Test connectivity (connectivityTester) - 5s timeout
     * 3. If valid or user confirms unreachable � save
     * 4. Emit ConfigurationChange event
     * 5. Return ValidationResult
     *
     * @param config New server configuration to validate and save
     * @param forceUnreachable If true, skip connectivity check (user confirmed unreachable)
     * @return ValidationResult indicating success or failure type
     */
    suspend fun validateAndSave(
        config: ServerConfiguration,
        forceUnreachable: Boolean = false
    ): ValidationResult = withContext(Dispatchers.IO) {
        try {
            // Step 1: Validate URL format
            val backendValidation = urlValidator.validate(config.backendUrl)
            if (backendValidation is ValidationResult.InvalidFormat) {
                return@withContext backendValidation
            }

            val frontendValidation = urlValidator.validate(config.frontendUrl)
            if (frontendValidation is ValidationResult.InvalidFormat) {
                return@withContext frontendValidation
            }

            // Step 2: Test connectivity (unless forced)
            if (!forceUnreachable) {
                val (backendResult, frontendResult) = connectivityTester.testBackendAndFrontend(config)

                // If backend unreachable, require user confirmation
                if (backendResult is ValidationResult.Unreachable) {
                    Log.w(TAG, "Backend unreachable, requiring user confirmation")
                    return@withContext backendResult
                }

                // Frontend unreachable is a warning but not blocking
                if (frontendResult is ValidationResult.Unreachable) {
                    Log.w(TAG, "Frontend unreachable: ${frontendResult.message}")
                }
            }

            // Step 3: Check domain mismatch
            val domainMatch = urlValidator.validateDomainMatch(config.backendUrl, config.frontendUrl)
            if (domainMatch is ValidationResult.DomainMismatchWarning && !forceUnreachable) {
                Log.w(TAG, "Domain mismatch detected, requiring user confirmation")
                return@withContext domainMatch
            }

            // Step 4: Save configuration
            val oldConfig = dataSource.getConfiguration()
            val saveSuccess = dataSource.saveConfiguration(config.markValidated())

            if (!saveSuccess) {
                return@withContext ValidationResult.InvalidFormat(
                    message = "Failed to save configuration",
                    field = ValidationResult.ValidationField.BOTH
                )
            }

            // Step 5: Emit configuration change event
            val change = ConfigurationChange(
                oldConfig = oldConfig,
                newConfig = config,
                timestamp = System.currentTimeMillis()
            )
            Log.i(TAG, change.toLogString())

            // Return success
            ValidationResult.Valid(latencyMs = 0, normalizedUrl = config.backendUrl, serverVersion = null)

        } catch (e: Exception) {
            Log.e(TAG, "Error during validateAndSave", e)
            ValidationResult.InvalidFormat(
                message = "Validation error: ${e.message}",
                field = ValidationResult.ValidationField.BOTH
            )
        }
    }

    /**
     * Test connection to a specific URL (T020)
     *
     * @param url URL to test (backend or frontend)
     * @return ValidationResult with test outcome
     */
    suspend fun testConnection(url: String): ValidationResult = withContext(Dispatchers.IO) {
        try {
            // Validate format first
            val formatValidation = urlValidator.validate(url)
            if (formatValidation is ValidationResult.InvalidFormat) {
                return@withContext formatValidation
            }

            // Test connectivity
            connectivityTester.testConnection(url)
        } catch (e: Exception) {
            Log.e(TAG, "Error testing connection to $url", e)
            ValidationResult.Unreachable(
                message = "Connection test failed: ${e.message}",
                errorType = ValidationResult.ConnectivityError.NETWORK_UNAVAILABLE,
                retryable = true
            )
        }
    }

    /**
     * Test both backend and frontend URLs concurrently
     *
     * @param config Configuration with URLs to test
     * @return Pair of ValidationResults (backend, frontend)
     */
    suspend fun testBothUrls(config: ServerConfiguration): Pair<ValidationResult, ValidationResult> =
        withContext(Dispatchers.IO) {
            try {
                connectivityTester.testBackendAndFrontend(config)
            } catch (e: Exception) {
                Log.e(TAG, "Error testing URLs", e)
                val error = ValidationResult.Unreachable(
                    message = "Test failed: ${e.message}",
                    errorType = ValidationResult.ConnectivityError.NETWORK_UNAVAILABLE,
                    retryable = true
                )
                Pair(error, error)
            }
        }

    /**
     * Observe configuration changes (T020)
     *
     * @return Flow that emits new configuration when it changes
     */
    fun observeConfiguration(): Flow<ServerConfiguration> {
        return dataSource.observeConfiguration()
    }

    /**
     * Force save configuration without validation (use with caution)
     *
     * Used when user explicitly confirms saving unreachable configuration.
     *
     * @param config Configuration to save
     * @return true if save successful
     */
    suspend fun forceSave(config: ServerConfiguration): Boolean = withContext(Dispatchers.IO) {
        try {
            dataSource.saveConfiguration(config.markValidated())
        } catch (e: Exception) {
            Log.e(TAG, "Failed to force save configuration", e)
            false
        }
    }
}
