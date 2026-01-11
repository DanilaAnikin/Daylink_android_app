package com.daylink.app.ui.viewmodel

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.DaylinkApplication
import com.daylink.app.data.ChatMessage
import com.daylink.app.repository.ChatRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

data class ConversationHistoryUiState(
    val isLoading: Boolean = false,
    val messages: List<ChatMessage> = emptyList(),
    val error: String? = null,
    val totalCount: Int = 0,
    val isExporting: Boolean = false,
    val exportSuccess: String? = null
)

class ConversationHistoryViewModel(
    private val chatRepository: ChatRepository
) : ViewModel() {
    
    private val _uiState = MutableStateFlow(ConversationHistoryUiState())
    val uiState: StateFlow<ConversationHistoryUiState> = _uiState.asStateFlow()
    
    init {
        loadHistory()
    }
    
    fun loadHistory() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            
            try {
                val messages = chatRepository.getConversationHistory(100) // Load up to 100 recent messages
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    messages = messages,
                    totalCount = messages.size
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "Failed to load conversation history: ${e.message}"
                )
            }
        }
    }
    
    fun searchHistory(query: String) {
        if (query.isBlank()) {
            loadHistory()
            return
        }
        
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            
            try {
                val messages = chatRepository.searchConversationHistory(query)
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    messages = messages
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "Failed to search conversation history: ${e.message}"
                )
            }
        }
    }
    
    fun filterByTime(timeFilter: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            
            try {
                val now = System.currentTimeMillis()
                val startTime = when (timeFilter) {
                    "Today" -> {
                        val calendar = Calendar.getInstance()
                        calendar.set(Calendar.HOUR_OF_DAY, 0)
                        calendar.set(Calendar.MINUTE, 0)
                        calendar.set(Calendar.SECOND, 0)
                        calendar.set(Calendar.MILLISECOND, 0)
                        calendar.timeInMillis
                    }
                    "This Week" -> {
                        val calendar = Calendar.getInstance()
                        calendar.set(Calendar.DAY_OF_WEEK, calendar.firstDayOfWeek)
                        calendar.set(Calendar.HOUR_OF_DAY, 0)
                        calendar.set(Calendar.MINUTE, 0)
                        calendar.set(Calendar.SECOND, 0)
                        calendar.set(Calendar.MILLISECOND, 0)
                        calendar.timeInMillis
                    }
                    "This Month" -> {
                        val calendar = Calendar.getInstance()
                        calendar.set(Calendar.DAY_OF_MONTH, 1)
                        calendar.set(Calendar.HOUR_OF_DAY, 0)
                        calendar.set(Calendar.MINUTE, 0)
                        calendar.set(Calendar.SECOND, 0)
                        calendar.set(Calendar.MILLISECOND, 0)
                        calendar.timeInMillis
                    }
                    else -> 0L // All Time
                }
                
                val authManager = DaylinkApplication.getInstance().authenticationManager
                val currentUsername = authManager.getCurrentUsername()
                
                val messages = if (timeFilter == "All Time") {
                    chatRepository.getConversationHistory(100)
                } else {
                    val database = DaylinkApplication.getInstance().database
                    database.chatMessageDao().getMessagesByDateRange(currentUsername, startTime, now)
                }
                
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    messages = messages
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = "Failed to filter conversations: ${e.message}"
                )
            }
        }
    }
    
    fun exportConversations(format: String) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isExporting = true, error = null, exportSuccess = null)
            
            try {
                val context = DaylinkApplication.getInstance()
                val messages = _uiState.value.messages
                
                if (messages.isEmpty()) {
                    _uiState.value = _uiState.value.copy(
                        isExporting = false,
                        error = "No conversations to export"
                    )
                    return@launch
                }
                
                val fileName = "conversations_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())}"
                val fileContent = when (format) {
                    "json" -> exportToJson(messages)
                    else -> exportToText(messages)
                }
                
                val file = File(context.getExternalFilesDir(null), "$fileName.${format}")
                file.writeText(fileContent)
                
                // Share the file
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = if (format == "json") "application/json" else "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "Daylink Conversations")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                
                context.startActivity(Intent.createChooser(shareIntent, "Export Conversations").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    exportSuccess = "Conversations exported successfully!"
                )
                
            } catch (e: Exception) {
                Log.e("ConversationHistoryVM", "Export failed", e)
                _uiState.value = _uiState.value.copy(
                    isExporting = false,
                    error = "Failed to export conversations: ${e.message}"
                )
            }
        }
    }
    
    private fun exportToText(messages: List<ChatMessage>): String {
        val formatter = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
        val stringBuilder = StringBuilder()
        
        stringBuilder.appendLine("Daylink Conversations")
        stringBuilder.appendLine("Exported on: ${formatter.format(Date())}")
        stringBuilder.appendLine("Total conversations: ${messages.size}")
        stringBuilder.appendLine("=".repeat(50))
        stringBuilder.appendLine()
        
        messages.forEachIndexed { index, message ->
            stringBuilder.appendLine("Conversation ${index + 1}")
            stringBuilder.appendLine("Date: ${formatter.format(Date(message.timestamp))}")
            stringBuilder.appendLine()
            stringBuilder.appendLine("User: ${message.userMessage}")
            stringBuilder.appendLine()
            stringBuilder.appendLine("Assistant: ${message.assistantResponse}")
            stringBuilder.appendLine()
            stringBuilder.appendLine("-".repeat(30))
            stringBuilder.appendLine()
        }
        
        return stringBuilder.toString()
    }
    
    private fun exportToJson(messages: List<ChatMessage>): String {
        val jsonArray = JSONArray()
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.getDefault())
        
        messages.forEach { message ->
            val jsonObject = JSONObject().apply {
                put("id", message.id)
                put("userMessage", message.userMessage)
                put("assistantResponse", message.assistantResponse)
                put("timestamp", message.timestamp)
                put("date", formatter.format(Date(message.timestamp)))
                put("userId", message.userId)
                message.sessionId?.let { put("sessionId", it) }
                message.category?.let { put("category", it) }
            }
            jsonArray.put(jsonObject)
        }
        
        val exportData = JSONObject().apply {
            put("exportDate", formatter.format(Date()))
            put("totalConversations", messages.size)
            put("conversations", jsonArray)
        }
        
        return exportData.toString(2) // Pretty print with 2-space indentation
    }
    
    fun clearHistory() {
        viewModelScope.launch {
            try {
                chatRepository.deleteConversationHistory()
                _uiState.value = _uiState.value.copy(messages = emptyList(), totalCount = 0)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    error = "Failed to clear history: ${e.message}"
                )
            }
        }
    }
}