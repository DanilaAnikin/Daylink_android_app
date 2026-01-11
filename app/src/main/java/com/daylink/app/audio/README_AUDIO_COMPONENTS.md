# Audio Components - Usage Guide

This document explains how to use the AudioRecorder and AudioPlayer components for Feature 070: Voice Assistant Refactor.

## Overview

The audio components provide PCM 16-bit audio recording and playback at 24kHz mono, designed for OpenAI Realtime API compatibility.

### Audio Specifications
- **Sample Rate**: 24000 Hz (24kHz)
- **Channel**: MONO
- **Encoding**: PCM 16-bit
- **Chunk Size**: 4800 bytes (100ms at 24kHz = 2400 samples * 2 bytes/sample)

## Components

### 1. AudioRecorder
Records audio from the microphone and delivers it in 100ms chunks.

**Location**: `com.daylink.app.audio.recorder.AudioRecorder`

**Features**:
- High-priority recording thread
- Automatic buffer size calculation
- Error handling and recovery
- Thread-safe start/stop operations

### 2. AudioRecorderFactory
Factory for creating AudioRecorder instances with permission checking.

**Location**: `com.daylink.app.audio.recorder.AudioRecorderFactory`

### 3. AudioPlayer
Plays PCM audio with queued streaming playback.

**Location**: `com.daylink.app.audio.player.AudioPlayer`

**Features**:
- Queued playback for smooth streaming
- Automatic queue management
- Thread-safe operations
- Optimized for low latency

### 4. AudioPlayerFactory
Factory for creating and initializing AudioPlayer instances.

**Location**: `com.daylink.app.audio.player.AudioPlayerFactory`

## Usage Examples

### Recording Audio

```kotlin
import com.daylink.app.audio.recorder.AudioRecorderFactory

class VoiceAssistantActivity : AppCompatActivity() {
    private var audioRecorder: AudioRecorder? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Create recorder
        audioRecorder = AudioRecorderFactory.create(
            context = this,
            onAudioData = { audioData ->
                // Handle audio chunk (4800 bytes / 100ms)
                sendToRealtimeAPI(audioData)
            },
            onError = { error ->
                Log.e(TAG, "Recording error", error)
                handleRecordingError(error)
            }
        )
    }

    fun startRecording() {
        try {
            audioRecorder?.startRecording()
        } catch (e: SecurityException) {
            // Request RECORD_AUDIO permission
            requestPermissions()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start recording", e)
        }
    }

    fun stopRecording() {
        audioRecorder?.stopRecording()
    }

    override fun onDestroy() {
        super.onDestroy()
        audioRecorder?.release()
    }
}
```

### Playing Audio

```kotlin
import com.daylink.app.audio.player.AudioPlayerFactory

class VoiceAssistantActivity : AppCompatActivity() {
    private var audioPlayer: AudioPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Create and initialize player
        audioPlayer = AudioPlayerFactory.create(this)
    }

    fun playAudio(audioData: ByteArray) {
        try {
            audioPlayer?.play(audioData)
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Player not initialized", e)
        }
    }

    fun stopPlayback() {
        audioPlayer?.stop()
    }

    override fun onDestroy() {
        super.onDestroy()
        audioPlayer?.release()
    }
}
```

### Combined Usage with WebSocket

```kotlin
import com.daylink.app.audio.recorder.AudioRecorderFactory
import com.daylink.app.audio.player.AudioPlayerFactory

class RealtimeVoiceAssistant(private val context: Context) {
    private var audioRecorder: AudioRecorder? = null
    private var audioPlayer: AudioPlayer? = null
    private var webSocket: WebSocket? = null

    fun initialize() {
        // Initialize player
        audioPlayer = AudioPlayerFactory.create(context)

        // Initialize recorder
        audioRecorder = AudioRecorderFactory.create(
            context = context,
            onAudioData = { audioData ->
                // Send to Realtime API via WebSocket
                sendAudioToAPI(audioData)
            },
            onError = { error ->
                handleError(error)
            }
        )
    }

    fun startConversation() {
        // Connect WebSocket
        connectWebSocket()

        // Start recording
        audioRecorder?.startRecording()
    }

    fun stopConversation() {
        audioRecorder?.stopRecording()
        audioPlayer?.stop()
        webSocket?.close(1000, "Conversation ended")
    }

    private fun sendAudioToAPI(audioData: ByteArray) {
        val base64Audio = Base64.encodeToString(audioData, Base64.NO_WRAP)
        val message = JSONObject().apply {
            put("type", "input_audio_buffer.append")
            put("audio", base64Audio)
        }
        webSocket?.send(message.toString())
    }

    private fun onAudioReceived(base64Audio: String) {
        val audioData = Base64.decode(base64Audio, Base64.NO_WRAP)
        audioPlayer?.play(audioData)
    }

    fun release() {
        audioRecorder?.release()
        audioPlayer?.release()
        webSocket?.close(1000, "Cleanup")
    }
}
```

## Permission Requirements

### AndroidManifest.xml
```xml
<uses-permission android:name="android.permission.RECORD_AUDIO" />
```

### Runtime Permission Check
```kotlin
// Check if permission is granted
if (!AudioRecorderFactory.hasRecordPermission(context)) {
    // Request permission
    ActivityCompat.requestPermissions(
        this,
        arrayOf(Manifest.permission.RECORD_AUDIO),
        REQUEST_RECORD_AUDIO
    )
}
```

## Error Handling

### Common Errors

1. **SecurityException**: RECORD_AUDIO permission not granted
   - Solution: Request permission at runtime

2. **IllegalStateException**: AudioRecorder/AudioPlayer not initialized
   - Solution: Call initialize() before use

3. **IllegalStateException**: Already recording
   - Solution: Check isRecording() before calling startRecording()

### Best Practices

1. Always call `release()` in `onDestroy()`
2. Handle errors in callbacks
3. Check permissions before creating recorder
4. Stop recording/playback before releasing
5. Use try-catch blocks around start/stop operations

## Thread Safety

Both AudioRecorder and AudioPlayer use AtomicBoolean for thread-safe state management and can be safely called from different threads.

## Performance Considerations

1. **Recording Thread Priority**: Set to MAX_PRIORITY for minimal latency
2. **Playback Thread Priority**: Set to MAX_PRIORITY for smooth playback
3. **Buffer Sizes**: Calculated as 2x minimum to prevent overflow/underflow
4. **Queue Management**: LinkedBlockingQueue for efficient thread-safe queueing

## Testing

### Unit Test Example
```kotlin
class AudioRecorderTest {
    @Test
    fun testRecordingLifecycle() {
        var audioChunks = 0
        val recorder = AudioRecorder(
            onAudioData = { audioChunks++ },
            onError = { fail("Unexpected error") }
        )

        recorder.startRecording()
        Thread.sleep(1000) // Record for 1 second
        recorder.stopRecording()

        assertTrue(audioChunks >= 9) // At least 9 chunks in 1 second (100ms each)
    }
}
```

## Integration with OpenAI Realtime API

The audio format is optimized for OpenAI Realtime API:

```javascript
// Server-side configuration (reference)
{
  "type": "session.update",
  "session": {
    "input_audio_format": "pcm16",
    "output_audio_format": "pcm16",
    "input_audio_transcription": {
      "model": "whisper-1"
    }
  }
}
```

Audio chunks from AudioRecorder (4800 bytes) map to 100ms of audio, providing smooth streaming without overwhelming the WebSocket connection.

## Troubleshooting

### No Audio Recorded
- Check RECORD_AUDIO permission
- Verify microphone is not in use by another app
- Check device audio settings

### Choppy Playback
- Increase buffer size in AudioTrack configuration
- Check for CPU throttling
- Verify network latency for streamed audio

### Audio Delay
- Reduce buffer sizes (trade-off with stability)
- Use higher thread priorities (already MAX_PRIORITY)
- Optimize WebSocket message handling
