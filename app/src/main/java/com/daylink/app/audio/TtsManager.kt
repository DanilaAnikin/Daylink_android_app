// app/src/main/java/com/danila/voiceassistant/audio/TtsManager.kt
package com.daylink.app.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import com.daylink.app.settings.AppSettings
import java.util.Locale

class TtsManager(private val context: Context) : TextToSpeech.OnInitListener {
  private var tts: TextToSpeech = TextToSpeech(context, this)
  private var ready = false

  override fun onInit(status: Int) {
    ready = status == TextToSpeech.SUCCESS
    if (ready) {
      tts.language = Locale.US
      updateVoiceSettings()
    }
  }
  
  private fun updateVoiceSettings() {
    if (ready) {
      val voiceProfile = AppSettings.getVoiceProfile(context)
      val baseSpeed = AppSettings.getVoiceSpeed(context)
      
      val finalRate = baseSpeed * voiceProfile.rate
      tts.setSpeechRate(finalRate)
      tts.setPitch(voiceProfile.pitch)
    }
  }

  fun speak(text: String) {
    if (!ready) return
    updateVoiceSettings() // Update voice settings before speaking
    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ai-reply")
  }

  fun shutdown() {
    try {
      tts.stop()
      tts.shutdown()
    } catch (e: Exception) {
      // Handle exceptions gracefully during shutdown
    }
  }
}
