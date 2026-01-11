// app/src/main/java/com/danila/voiceassistant/ui/screens/ChatViewModel.kt
package com.danila.voiceassistant.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.daylink.app.data.AppDatabase
import com.daylink.app.data.Message
import com.daylink.app.network.RetrofitClient
import com.daylink.app.repository.ChatRepository
import com.daylink.app.settings.AppSettings
import com.daylink.app.DaylinkApplication
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class UiState(
  val messages: List<Message> = emptyList(),
  val filteredMessages: List<Message> = emptyList(),
  val input: String = "",
  val loading: Boolean = false,
  val error: String? = null,
  val baseUrl: String = "",
  val ttsEnabled: Boolean = true,
  val searchQuery: String = "",
  val isSearching: Boolean = false,
  val currentChatId: String = "default"
)

class ChatViewModel(app: Application) : AndroidViewModel(app) {
  private val context = app

  private val _baseUrl = MutableStateFlow("")
  private val _ttsEnabled = MutableStateFlow(true)

  private var repo = (app as DaylinkApplication).chatRepository

  private val _state = MutableStateFlow(UiState())
  val state: StateFlow<UiState> = _state.asStateFlow()
  
  private var messagesJob: kotlinx.coroutines.Job? = null

  init {
    viewModelScope.launch {
      // Initialize with current settings
      _baseUrl.value = AppSettings.getServerUrl(context)
      _ttsEnabled.value = AppSettings.isAiEnabled(context)

      // Update repo with current URL
      val currentUrl = _baseUrl.value
      repo.updateApi(RetrofitClient.create(context, currentUrl))

      // Start collecting messages for default chat
      switchToChat("default")
    }
  }
  
  fun switchToChat(chatId: String) {
    // Cancel previous messages collection
    messagesJob?.cancel()
    
    // Update current chat ID
    _state.update { it.copy(currentChatId = chatId) }
    
    // Start collecting messages for the new chat
    messagesJob = viewModelScope.launch {
      repo.messagesForChat(chatId).collect { msgs ->
        _state.update { s -> 
          s.copy(
            messages = msgs, 
            filteredMessages = if (s.searchQuery.isBlank()) msgs else filterMessages(msgs, s.searchQuery),
            baseUrl = _baseUrl.value, 
            ttsEnabled = _ttsEnabled.value
          ) 
        }
      }
    }
  }

  fun updateInput(value: String) {
    _state.update { it.copy(input = value) }
  }

  fun send(speak: Boolean) {
    val text = state.value.input.trim()
    if (text.isEmpty()) return
    val currentChatId = state.value.currentChatId
    val startTime = System.currentTimeMillis()
    viewModelScope.launch {
      _state.update { it.copy(loading = true, error = null, input = "") }
      val result = repo.send(text, speak, isVoiceInput = false, chatId = currentChatId)
      val endTime = System.currentTimeMillis()
      val responseTime = endTime - startTime
      
      // Statistics recording now handled by ChatRepository
      
      _state.update { it.copy(loading = false, error = result.exceptionOrNull()?.message) }
      // Note: result now returns the AI response text, but ChatViewModel doesn't need it
      // since messages are already being observed from the database
    }
  }
  
  fun sendVoiceInput(speak: Boolean, text: String) {
    val currentChatId = state.value.currentChatId
    val startTime = System.currentTimeMillis()
    viewModelScope.launch {
      _state.update { it.copy(loading = true, error = null, input = "") }
      val result = repo.send(text, speak, isVoiceInput = true, chatId = currentChatId)
      val endTime = System.currentTimeMillis()
      val responseTime = endTime - startTime
      
      // Statistics recording now handled by ChatRepository
      
      _state.update { it.copy(loading = false, error = result.exceptionOrNull()?.message) }
    }
  }

  fun setBaseUrl(url: String) {
    viewModelScope.launch {
      AppSettings.setServerUrl(context, url)
      _baseUrl.value = url
      repo.updateApi(RetrofitClient.create(context, url))
    }
  }

  fun setTtsEnabled(enabled: Boolean) {
    viewModelScope.launch { 
      AppSettings.setAiEnabled(context, enabled)
      _ttsEnabled.value = enabled
    }
  }

  fun clearHistory() {
    viewModelScope.launch { repo.clearAll() }
  }
  
  fun clearCurrentChat() {
    val currentChatId = state.value.currentChatId
    viewModelScope.launch { 
      repo.clearChatMessages(currentChatId) 
    }
  }
  
  fun updateSearchQuery(query: String) {
    _state.update { 
      it.copy(
        searchQuery = query,
        filteredMessages = if (query.isBlank()) it.messages else filterMessages(it.messages, query)
      )
    }
  }
  
  fun toggleSearch() {
    _state.update { 
      it.copy(
        isSearching = !it.isSearching,
        searchQuery = if (!it.isSearching) it.searchQuery else "",
        filteredMessages = if (!it.isSearching) it.filteredMessages else it.messages
      )
    }
  }
  
  private fun filterMessages(messages: List<Message>, query: String): List<Message> {
    if (query.isBlank()) return messages
    return messages.filter { 
      it.text.contains(query, ignoreCase = true)
    }
  }
}
