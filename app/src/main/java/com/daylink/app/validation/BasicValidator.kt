package com.daylink.app.validation

import android.util.Log
import com.daylink.app.data.Message
import com.daylink.app.ui.screens.UiState

/**
 * Simple validation functions for testing basic functionality
 * These can be called during development to verify components work correctly
 */
object BasicValidator {
    
    private const val TAG = "BasicValidator"
    
    /**
     * Test Message data class functionality
     */
    fun validateMessageDataClass(): Boolean {
        return try {
            // Test basic creation
            val message = Message(role = "user", text = "Hello World")
            val checks = mutableListOf<Boolean>()
            
            checks.add(message.role == "user")
            checks.add(message.text == "Hello World")
            checks.add(message.id == 0L)
            checks.add(message.timestamp > 0)
            
            // Test with custom values
            val customMessage = Message(
                id = 123L, 
                role = "assistant", 
                text = "Hi there!", 
                timestamp = 1234567890L
            )
            checks.add(customMessage.id == 123L)
            checks.add(customMessage.role == "assistant")
            checks.add(customMessage.text == "Hi there!")
            checks.add(customMessage.timestamp == 1234567890L)
            
            val allPassed = checks.all { it }
            Log.d(TAG, "Message validation: ${if (allPassed) "PASS" else "FAIL"}")
            allPassed
        } catch (e: Exception) {
            Log.e(TAG, "Message validation failed with exception", e)
            false
        }
    }
    
    /**
     * Test UiState data class functionality
     */
    fun validateUiStateDataClass(): Boolean {
        return try {
            val checks = mutableListOf<Boolean>()
            
            // Test default values
            val defaultState = UiState()
            checks.add(defaultState.messages.isEmpty())
            checks.add(defaultState.input == "")
            checks.add(defaultState.loading == false)
            checks.add(defaultState.error == null)
            checks.add(defaultState.baseUrl == "")
            checks.add(defaultState.ttsEnabled == true)
            
            // Test custom values
            val messages = listOf(Message(role = "test", text = "test"))
            val customState = UiState(
                messages = messages,
                input = "Test input",
                loading = true,
                error = "Test error",
                baseUrl = "http://test.com",
                ttsEnabled = false
            )
            
            checks.add(customState.messages == messages)
            checks.add(customState.input == "Test input")
            checks.add(customState.loading == true)
            checks.add(customState.error == "Test error")
            checks.add(customState.baseUrl == "http://test.com")
            checks.add(customState.ttsEnabled == false)
            
            val allPassed = checks.all { it }
            Log.d(TAG, "UiState validation: ${if (allPassed) "PASS" else "FAIL"}")
            allPassed
        } catch (e: Exception) {
            Log.e(TAG, "UiState validation failed with exception", e)
            false
        }
    }
    
    /**
     * Test basic arithmetic to verify test environment works
     */
    fun validateBasicMath(): Boolean {
        return try {
            val checks = mutableListOf<Boolean>()
            
            checks.add(2 + 2 == 4)
            checks.add(5 - 3 == 2)
            checks.add(3 * 4 == 12)
            checks.add(8 / 2 == 4)
            checks.add(10 > 5)
            checks.add(3 < 7)
            
            val allPassed = checks.all { it }
            Log.d(TAG, "Basic math validation: ${if (allPassed) "PASS" else "FAIL"}")
            allPassed
        } catch (e: Exception) {
            Log.e(TAG, "Basic math validation failed with exception", e)
            false
        }
    }
    
    /**
     * Run all validation tests
     */
    fun runAllValidations(): ValidationResult {
        val results = mutableMapOf<String, Boolean>()
        
        results["Message Data Class"] = validateMessageDataClass()
        results["UiState Data Class"] = validateUiStateDataClass()
        results["Basic Math"] = validateBasicMath()
        
        val allPassed = results.values.all { it }
        val passCount = results.values.count { it }
        val totalCount = results.size
        
        Log.i(TAG, "=== Validation Results ===")
        results.forEach { (name, passed) ->
            Log.i(TAG, "$name: ${if (passed) "✓ PASS" else "✗ FAIL"}")
        }
        Log.i(TAG, "Overall: $passCount/$totalCount passed")
        Log.i(TAG, "Status: ${if (allPassed) "ALL TESTS PASSED" else "SOME TESTS FAILED"}")
        
        return ValidationResult(results, allPassed)
    }
}

/**
 * Result of validation tests
 */
data class ValidationResult(
    val results: Map<String, Boolean>,
    val allPassed: Boolean
) {
    val passCount: Int get() = results.values.count { it }
    val totalCount: Int get() = results.size
    val failCount: Int get() = totalCount - passCount
}