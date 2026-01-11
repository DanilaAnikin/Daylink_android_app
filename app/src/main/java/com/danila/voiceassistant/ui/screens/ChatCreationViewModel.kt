package com.danila.voiceassistant.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.Chat
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.*

data class ChatCreationUiState(
    val isLoading: Boolean = false,
    val isCreating: Boolean = false,
    val error: String? = null,
    val recentColors: List<String> = emptyList(),
    val recentEmojis: List<String> = emptyList(),
    val suggestedNames: List<String> = emptyList()
)

class ChatCreationViewModel(app: Application) : AndroidViewModel(app) {
    
    private val database = AppDatabase.get(app)
    private val chatDao = database.chatDao()
    
    private val _uiState = MutableStateFlow(ChatCreationUiState())
    val uiState: StateFlow<ChatCreationUiState> = _uiState.asStateFlow()
    
    // Predefined suggestions
    private val nameTemplates = listOf(
        "Daily Assistant",
        "Work Helper",
        "Study Buddy",
        "Creative Partner",
        "Planning Chat",
        "Quick Questions",
        "Brain Storm",
        "Project Discussion",
        "Learning Session",
        "Problem Solver"
    )
    
    private val popularColors = listOf(
        "#6366F1", "#8B5CF6", "#EC4899", "#EF4444", "#F59E0B",
        "#10B981", "#06B6D4", "#3B82F6", "#84CC16", "#F97316"
    )
    
    private val popularEmojis = listOf(
        "💬", "🤖", "💡", "🎯", "⭐", "🔥", "💎", "🚀"
    )
    
    init {
        loadRecentPreferences()
        loadSuggestedNames()
    }
    
    private fun loadRecentPreferences() {
        viewModelScope.launch {
            try {
                // Get recent colors and emojis from existing chats
                val recentChats = chatDao.getAllActiveChats().first().take(10)
                val recentColors = recentChats.map { it.color }.distinct().take(5).ifEmpty { popularColors.take(5) }
                val recentEmojis = recentChats.map { it.emoji }.distinct().take(8).ifEmpty { popularEmojis }
                
                _uiState.value = _uiState.value.copy(
                    recentColors = recentColors,
                    recentEmojis = recentEmojis
                )
            } catch (e: Exception) {
                // Use defaults if error
                _uiState.value = _uiState.value.copy(
                    recentColors = popularColors.take(5),
                    recentEmojis = popularEmojis
                )
            }
        }
    }
    
    private fun loadSuggestedNames() {
        viewModelScope.launch {
            try {
                // Get existing chat names to avoid duplicates
                val existingNames = chatDao.getAllActiveChats().first().map { it.name.lowercase() }
                val suggestions = nameTemplates.filter { template ->
                    !existingNames.contains(template.lowercase())
                }.take(3)
                
                _uiState.value = _uiState.value.copy(
                    suggestedNames = suggestions
                )
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    suggestedNames = nameTemplates.take(3)
                )
            }
        }
    }
    
    fun createChat(
        name: String,
        description: String,
        emoji: String,
        color: String,
        onSuccess: (String) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (name.isBlank()) {
            onError("Chat name cannot be empty")
            return
        }
        
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isCreating = true, error = null)
            
            try {
                val chatId = UUID.randomUUID().toString()
                val chat = Chat(
                    id = chatId,
                    name = name.trim(),
                    description = description.trim(),
                    emoji = emoji,
                    color = color,
                    createdAt = System.currentTimeMillis(),
                    lastMessageAt = System.currentTimeMillis()
                )
                
                chatDao.insertChat(chat)
                
                _uiState.value = _uiState.value.copy(isCreating = false)
                onSuccess(chatId)
                
                // Update recent preferences
                loadRecentPreferences()
                
            } catch (e: Exception) {
                val errorMessage = "Failed to create chat: ${e.message}"
                _uiState.value = _uiState.value.copy(
                    isCreating = false,
                    error = errorMessage
                )
                onError(errorMessage)
            }
        }
    }
    
    fun updateChat(
        chatId: String,
        name: String,
        description: String,
        emoji: String,
        color: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (name.isBlank()) {
            onError("Chat name cannot be empty")
            return
        }
        
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            
            try {
                chatDao.updateChatName(chatId, name.trim())
                chatDao.updateChatDescription(chatId, description.trim())
                chatDao.updateChatEmoji(chatId, emoji)
                chatDao.updateChatColor(chatId, color)
                
                _uiState.value = _uiState.value.copy(isLoading = false)
                onSuccess()
                
                // Update recent preferences
                loadRecentPreferences()
                
            } catch (e: Exception) {
                val errorMessage = "Failed to update chat: ${e.message}"
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = errorMessage
                )
                onError(errorMessage)
            }
        }
    }
    
    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }
    
    fun validateChatName(name: String): String? {
        return when {
            name.isBlank() -> "Chat name cannot be empty"
            name.length < 2 -> "Chat name must be at least 2 characters"
            name.length > 50 -> "Chat name must be less than 50 characters"
            else -> null
        }
    }
    
    fun generateRandomEmoji(): String {
        val emojis = listOf(
            "💬", "🤖", "💡", "🎯", "⭐", "🔥", "💎", "🚀",
            "📝", "🎨", "🎵", "🏆", "💪", "🎮", "📚", "🔬",
            "🍕", "☕", "🌟", "🦄", "🎪", "🎭", "🎲", "🎸",
            "🌈", "⚡", "🎊", "🎈", "🎁", "🎉", "🌸", "🌺"
        )
        return emojis.random()
    }
    
    fun generateRandomColor(): String {
        val colors = listOf(
            "#6366F1", "#8B5CF6", "#EC4899", "#EF4444", "#F59E0B",
            "#10B981", "#06B6D4", "#3B82F6", "#84CC16", "#F97316",
            "#22C55E", "#14B8A6", "#0EA5E9", "#8B5A2B", "#6B7280"
        )
        return colors.random()
    }
    
    suspend fun getChatById(chatId: String): Chat? {
        return try {
            chatDao.getChatById(chatId)
        } catch (e: Exception) {
            null
        }
    }
    
    fun getColorSuggestions(): List<String> {
        return _uiState.value.recentColors.ifEmpty { popularColors.take(5) }
    }
    
    fun getEmojiSuggestions(): List<String> {
        return _uiState.value.recentEmojis.ifEmpty { popularEmojis }
    }
    
    fun getNameSuggestions(): List<String> {
        return _uiState.value.suggestedNames
    }
}