package com.danila.voiceassistant.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.Chat
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.*

class ChatListViewModel(app: Application) : AndroidViewModel(app) {
    
    private val database = AppDatabase.get(app)
    private val chatDao = database.chatDao()
    
    val chats = chatDao.getAllActiveChats()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )
    
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
    
    init {
        // Fix message counts when ViewModel is created
        viewModelScope.launch {
            try {
                chatDao.updateAllChatMessageCounts()
            } catch (e: Exception) {
                // Handle error silently
            }
        }
    }
    
    fun createChat(name: String, description: String, emoji: String, color: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val chat = Chat(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    description = description,
                    emoji = emoji,
                    color = color,
                    createdAt = System.currentTimeMillis(),
                    lastMessageAt = System.currentTimeMillis()
                )
                chatDao.insertChat(chat)
            } catch (e: Exception) {
                // Handle error - could add error state here
            } finally {
                _isLoading.value = false
            }
        }
    }
    
    fun updateChat(chatId: String, name: String, description: String, emoji: String, color: String) {
        viewModelScope.launch {
            try {
                chatDao.updateChatName(chatId, name)
                chatDao.updateChatDescription(chatId, description)
                chatDao.updateChatEmoji(chatId, emoji)
                chatDao.updateChatColor(chatId, color)
            } catch (e: Exception) {
                // Handle error
            }
        }
    }
    
    fun deleteChat(chatId: String) {
        viewModelScope.launch {
            try {
                // Soft delete to preserve message history
                chatDao.softDeleteChat(chatId)
            } catch (e: Exception) {
                // Handle error
            }
        }
    }
    
    suspend fun getChatById(chatId: String): Chat? {
        return chatDao.getChatById(chatId)
    }
}