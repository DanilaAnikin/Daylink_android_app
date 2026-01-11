// app/src/main/java/com/danila/voiceassistant/audio/TtsInterface.kt
package com.daylink.app.audio

interface TtsInterface {
    fun speak(text: String)
    fun stop()
    fun isSpeaking(): Boolean
    fun shutdown()
}

// Extension for TtsManager to implement interface
fun TtsManager.asInterface(): TtsInterface = object : TtsInterface {
    override fun speak(text: String) = this@asInterface.speak(text)
    override fun stop() = this@asInterface.shutdown()
    override fun isSpeaking(): Boolean = false // TtsManager doesn't track speaking state
    override fun shutdown() = this@asInterface.shutdown()
}

// Extension for EnhancedTtsManager to implement interface
fun EnhancedTtsManager.asInterface(): TtsInterface = object : TtsInterface {
    override fun speak(text: String) = this@asInterface.speak(text)
    override fun stop() = this@asInterface.stop()
    override fun isSpeaking(): Boolean = this@asInterface.isSpeaking()
    override fun shutdown() = this@asInterface.shutdown()
}

// Extension for SmartTtsManager to implement interface
fun SmartTtsManager.asInterface(): TtsInterface = object : TtsInterface {
    override fun speak(text: String) = this@asInterface.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH) {}
    override fun stop() = this@asInterface.shutdown() // SmartTtsManager doesn't have stop()
    override fun isSpeaking(): Boolean = false // SmartTtsManager doesn't track speaking state
    override fun shutdown() = this@asInterface.shutdown()
}

// Extension for AudioRoutingTtsManager to implement interface
fun AudioRoutingTtsManager.asInterface(): TtsInterface = object : TtsInterface {
    override fun speak(text: String) = this@asInterface.speak(text, false) // Default to non-server message
    override fun stop() = this@asInterface.stop()
    override fun isSpeaking(): Boolean = this@asInterface.isSpeaking()
    override fun shutdown() = this@asInterface.shutdown()
}

// Extension for SherpaTtsManager to implement interface
fun SherpaTtsManager.asInterface(): TtsInterface = object : TtsInterface {
    override fun speak(text: String) = this@asInterface.speak(text)
    override fun stop() = this@asInterface.stop()
    override fun isSpeaking(): Boolean = this@asInterface.isSpeaking()
    override fun shutdown() = this@asInterface.shutdown()
}