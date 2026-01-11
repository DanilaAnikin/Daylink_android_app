// app/src/main/java/com/danila/voiceassistant/data/Message.kt
package com.daylink.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Index

@Entity(
  tableName = "messages",
  indices = [Index(value = ["chatId"])]
)
data class Message(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val role: String,
  val text: String,
  val timestamp: Long = System.currentTimeMillis(),
  val chatId: String = "default" // Link to specific chat
)
