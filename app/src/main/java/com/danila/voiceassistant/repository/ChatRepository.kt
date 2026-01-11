// app/src/main/java/com/danila/voiceassistant/repository/ChatRepository.kt
package com.danila.voiceassistant.repository

import android.content.Intent
import android.util.Log
import androidx.core.content.ContextCompat
import com.daylink.app.DaylinkApplication
import com.daylink.app.data.ChatDao
import com.daylink.app.data.MessageDao
import com.daylink.app.data.ChatMessage
import com.daylink.app.data.ChatMessageDao
import com.daylink.app.data.Message
import com.daylink.app.auth.AuthenticationManager
import com.daylink.app.network.ChatRequest
import com.daylink.app.network.ChatService
import com.daylink.app.service.BackgroundTtsService
import com.daylink.app.service.UsageStatisticsManager
import com.daylink.app.settings.AppSettings
import kotlinx.coroutines.flow.Flow

class ChatRepository(
  private val messageDao: MessageDao,
  private val chatDao: ChatDao,
  private val chatMessageDao: ChatMessageDao,
  private val authManager: AuthenticationManager,
  private var api: ChatService
) {
  private val statsManager by lazy {
    UsageStatisticsManager.getInstance(DaylinkApplication.getInstance())
  }
  // Simple deduplication: track recent messages to prevent duplicates
  private var lastMessageText: String = ""
  private var lastMessageTime: Long = 0
  private val duplicateThresholdMs = 2000L // 2 seconds
  fun messages(): Flow<List<Message>> = messageDao.getAll()
  
  fun messagesForChat(chatId: String): Flow<List<Message>> = messageDao.getMessagesForChat(chatId)

  suspend fun send(text: String, speak: Boolean, isVoiceInput: Boolean = false, chatId: String = "default"): Result<String> {
    Log.d("ChatRepository", "🚀 ChatRepository.send() CALLED with text='$text', speak=$speak")
    
    // Check for duplicate messages to prevent double processing
    val currentTime = System.currentTimeMillis()
    if (text == lastMessageText && (currentTime - lastMessageTime) < duplicateThresholdMs) {
      Log.d("ChatRepository", "🚫 Duplicate message detected within ${duplicateThresholdMs}ms, ignoring: '$text'")
      return Result.failure(Exception("Duplicate message ignored"))
    }
    
    // Update deduplication tracking
    lastMessageText = text
    lastMessageTime = currentTime
    
    Log.d("ChatRepository", "✅ Processing new message: '$text'")
    Log.d("ChatRepository", "💾 Inserting user message into database")
    messageDao.insert(Message(role = "user", text = text, chatId = chatId))

    // insert placeholder and keep its ID
    val placeholderId = messageDao.insert(Message(role = "ai", text = "Thinking…", chatId = chatId))

    return try {
        Log.d("ChatRepository", "🌐 Making API call to server...")
        val context = DaylinkApplication.getInstance()
        val deviceId = AppSettings.getDeviceId(context)
        val startTime = System.currentTimeMillis()
        val res = api.chat(ChatRequest(text = text, spoken = speak, deviceId = deviceId))
        val endTime = System.currentTimeMillis()
        val responseTime = endTime - startTime
        Log.d("ChatRepository", "📡 API call completed - response: ${res}, deviceId: $deviceId")
        
        val aiText = res.ai ?: res.error ?: "No response"
        Log.d("ChatRepository", "📝 Updating AI message in database: '$aiText'")
        messageDao.updateMessage(placeholderId, aiText) // replace placeholder text
        
        // Update chat activity and fix message count
        chatDao.updateChatActivity(chatId, System.currentTimeMillis())
        chatDao.updateChatMessageCount(chatId)
        
        // Record usage statistics
        statsManager.recordMessage(
            isVoiceInput = isVoiceInput,
            responseTimeMs = responseTime,
            charactersCount = if (isVoiceInput) 0 else text.length,
            wordsCount = text.split("\\s+".toRegex()).size
        )
        Log.d("ChatRepository", "📊 Recorded usage statistics - isVoice: $isVoiceInput, words: ${text.split("\\s+".toRegex()).size}")
        
        // Save to conversation history
        saveToConversationHistory(text, aiText)
        
        // Respect the speak parameter to avoid duplicate TTS
        Log.d("ChatRepository", "ChatRepository.send() called with speak=$speak, text='$text', aiText='$aiText'")
        val ttsEnabled = AppSettings.isTtsEnabled(context)
        
        if (ttsEnabled && speak) {
            Log.d("ChatRepository", "TTS enabled and speak=true - triggering TTS for chat messages")
            triggerTtsForChatMessages(text, aiText)
        } else {
            val reason = if (!ttsEnabled) "TTS disabled" else "speak=false"
            Log.d("ChatRepository", "Skipping TTS for chat messages - reason: $reason")
        }
        
        Log.d("ChatRepository", "🎉 ChatRepository.send() completed successfully!")
        Result.success(aiText) // Return the AI response text
    } catch (e: Exception) {
        Log.e("ChatRepository", "💥 ChatRepository.send() FAILED with exception: ${e.message}", e)
        val errorText = "Error: ${e.message}"
        messageDao.updateMessage(placeholderId, errorText)
        Result.failure(e)
    }
  }
  
  private fun triggerTtsForChatMessages(userText: String, aiText: String) {
    try {
        val context = DaylinkApplication.getInstance()
        val ttsEnabled = AppSettings.isTtsEnabled(context)
        
        Log.d("ChatRepository", "triggerTtsForChatMessages() - ttsEnabled: $ttsEnabled")
        
        if (!ttsEnabled) {
            Log.d("ChatRepository", "TTS disabled in settings, skipping TTS for chat messages")
            return
        }
        
        // Skip user message echo - users don't want to hear "You said: ..." 
        Log.d("ChatRepository", "Skipping user message TTS echo for: '$userText'")
        
        // Then speak the AI response (this ALWAYS triggers auto-listening)
        if (aiText.isNotBlank() && aiText != "Thinking…") {
            val aiIntent = Intent(context, BackgroundTtsService::class.java).apply {
                putExtra("text_to_speak", aiText)
                putExtra("message_type", "ai_chat")
                putExtra("is_server_message", false) 
                putExtra("is_voice_command", true) // AI response ALWAYS triggers auto-listening
                putExtra("wake_device", false)
            }
            Log.d("ChatRepository", "Starting BackgroundTtsService for AI response: '$aiText'")
            
            // For chat messages, use regular startService since app is likely in foreground
            try {
                context.startService(aiIntent)
                Log.d("ChatRepository", "Successfully started TTS service for AI response")
            } catch (e: Exception) {
                Log.e("ChatRepository", "Failed to start TTS service for AI response: ${e.message}")
            }
        } else {
            Log.d("ChatRepository", "Skipping AI response TTS - aiText: '$aiText'")
        }
    } catch (e: Exception) {
        Log.e("ChatRepository", "Error triggering TTS for chat messages", e)
    }
  }


  fun updateApi(newApi: ChatService) {
    api = newApi
  }

  suspend fun clearAll() = messageDao.clearAll()
  
  suspend fun clearChatMessages(chatId: String) = messageDao.clearChatMessages(chatId)

  suspend fun addServerMessage(text: String, silent: Boolean = false, enableTts: Boolean = true, chatId: String = "default") {
    messageDao.insert(Message(role = "server", text = text, chatId = chatId))

    // Update chat activity and fix message count
    chatDao.updateChatActivity(chatId, System.currentTimeMillis())
    chatDao.updateChatMessageCount(chatId)

    val context = DaylinkApplication.getInstance()
    val ttsEnabled = AppSettings.isTtsEnabled(context)
    
    Log.d("ChatRepository", "addServerMessage() called with text='$text', silent=$silent, enableTts=$enableTts, ttsEnabled=$ttsEnabled")
    
    // Check if message should be silent
    if (silent) {
      Log.d("ChatRepository", "🔇 SERVER MESSAGE IS SILENT - SKIPPING TTS")
      return
    }
    
    // Check if server explicitly disabled TTS for this message
    if (!enableTts) {
      Log.d("ChatRepository", "🔇 SERVER DISABLED TTS FOR THIS MESSAGE - SKIPPING TTS")
      return
    }
    
    // Check if TTS is enabled globally
    if (!ttsEnabled) {
      Log.d("ChatRepository", "🔇 TTS DISABLED IN SETTINGS - SKIPPING TTS")
      return
    }
    
    // Check silent mode settings
    val silentPhone = AppSettings.getSilentModePhone(context)
    val silentHeadphones = AppSettings.getSilentModeHeadphones(context)
    
    Log.d("ChatRepository", "Silent mode settings - Phone: $silentPhone, Headphones: $silentHeadphones")
    
    // If both phone and headphones are silent, skip TTS
    if (silentPhone && silentHeadphones) {
      Log.d("ChatRepository", "🔇 BOTH PHONE AND HEADPHONES ARE SILENT - SKIPPING TTS")
      return
    }
    
    if (text.isNotBlank()) {
      Log.d("ChatRepository", "📢 SERVER MESSAGE - RESPECTING SILENT MODE SETTINGS")
      val serverTtsIntent = Intent(context, BackgroundTtsService::class.java).apply {
        putExtra("text_to_speak", text)
        putExtra("message_type", "server_message")
        putExtra("is_server_message", true)
        putExtra("is_voice_command", true) // Server messages trigger auto-listening
        putExtra("wake_device", true)
      }
      
      try {
        context.startService(serverTtsIntent)
        Log.d("ChatRepository", "Started TTS service for server message")
      } catch (e: Exception) {
        Log.e("ChatRepository", "Failed to start TTS for server message: ${e.message}")
      }
    } else {
      Log.d("ChatRepository", "Skipping TTS for server message - text is blank")
    }
  }
  
  // Conversation History Methods
  private suspend fun saveToConversationHistory(userMessage: String, assistantResponse: String) {
    try {
      val currentUsername = authManager.getCurrentUsername()
      if (currentUsername.isNotBlank()) {
        val chatMessage = ChatMessage(
          userMessage = userMessage,
          assistantResponse = assistantResponse,
          userId = currentUsername,
          timestamp = System.currentTimeMillis()
        )
        chatMessageDao.insertMessage(chatMessage)
        Log.d("ChatRepository", "💾 Saved conversation to history for user: $currentUsername")
      }
    } catch (e: Exception) {
      Log.e("ChatRepository", "Failed to save conversation history: ${e.message}")
    }
  }
  
  suspend fun searchConversationHistory(query: String): List<ChatMessage> {
    return try {
      val currentUsername = authManager.getCurrentUsername()
      if (currentUsername.isNotBlank()) {
        chatMessageDao.searchMessages(currentUsername, query)
      } else {
        emptyList()
      }
    } catch (e: Exception) {
      Log.e("ChatRepository", "Failed to search conversation history: ${e.message}")
      emptyList()
    }
  }
  
  suspend fun getConversationHistory(limit: Int = 50): List<ChatMessage> {
    return try {
      val currentUsername = authManager.getCurrentUsername()
      if (currentUsername.isNotBlank()) {
        chatMessageDao.getRecentMessagesForUser(currentUsername, limit)
      } else {
        emptyList()
      }
    } catch (e: Exception) {
      Log.e("ChatRepository", "Failed to get conversation history: ${e.message}")
      emptyList()
    }
  }
  
  fun getConversationHistoryFlow(): Flow<List<ChatMessage>> {
    val currentUsername = authManager.getCurrentUsername()
    return if (currentUsername.isNotBlank()) {
      chatMessageDao.getAllMessagesForUser(currentUsername)
    } else {
      kotlinx.coroutines.flow.flowOf(emptyList())
    }
  }
  
  suspend fun deleteConversationHistory() {
    try {
      val currentUsername = authManager.getCurrentUsername()
      if (currentUsername.isNotBlank()) {
        chatMessageDao.deleteAllMessagesForUser(currentUsername)
        Log.d("ChatRepository", "🗑️ Deleted all conversation history for user: $currentUsername")
      }
    } catch (e: Exception) {
      Log.e("ChatRepository", "Failed to delete conversation history: ${e.message}")
    }
  }
}
