# Troubleshooting Guide

## Table of Contents
1. [Build Errors](#build-errors)
2. [Firebase Issues](#firebase-issues)
3. [Network Problems](#network-problems)
4. [Database Errors](#database-errors)
5. [Daylink Issues](#voice-assistant-issues)
6. [Bluetooth Headset Problems](#bluetooth-headset-problems)
7. [Sync Failures](#sync-failures)
8. [Testing Issues](#testing-issues)
9. [Debugging Tips](#debugging-tips)

## Build Errors

### KSP (Kotlin Symbol Processing) Errors

**Error:** `Execution failed for task ':app:kspDebugKotlin'`

**Causes:**
- Hilt annotation processor not configured
- Room schema export directory missing
- Incompatible library versions

**Solution:**
```kotlin
// build.gradle.kts
plugins {
    id("com.google.devtools.ksp") version "1.9.0-1.0.13"
}

dependencies {
    ksp("com.google.dagger:hilt-compiler:2.48")
    ksp("androidx.room:room-compiler:2.5.2")
}

// Room schema export
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
```

### Hilt Dependency Injection Errors

**Error:** `Hilt component is missing`

**Solution:**
1. Ensure `@HiltAndroidApp` on Application class:
   ```kotlin
   @HiltAndroidApp
   class DaylinkApplication : Application()
   ```

2. Annotate activities with `@AndroidEntryPoint`:
   ```kotlin
   @AndroidEntryPoint
   class MainActivity : ComponentActivity()
   ```

3. Use `@HiltViewModel` for ViewModels:
   ```kotlin
   @HiltViewModel
   class ProjectsViewModel @Inject constructor(
       private val repository: ProjectRepository
   ) : ViewModel()
   ```

**Error:** `Cannot find symbol HiltComponentsImpl`

**Solution:**
```bash
# Clean and rebuild
./gradlew clean
./gradlew build
```

### Room Database Errors

**Error:** `Cannot figure out how to save this field into database`

**Solution:**
Add type converter for custom types:
```kotlin
class Converters {
    @TypeConverter
    fun fromTimestamp(value: Long?): Instant? {
        return value?.let { Instant.fromEpochMilliseconds(it) }
    }

    @TypeConverter
    fun toTimestamp(instant: Instant?): Long? {
        return instant?.toEpochMilliseconds()
    }
}

@Database(/*...*/)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase()
```

## Firebase Issues

### google-services.json Missing

**Error:** `File google-services.json is missing`

**Solution:**
1. Download from Firebase Console (Project Settings → General → Download google-services.json)
2. Place in `app/` directory (same level as `build.gradle.kts`)
3. Ensure `.gitignore` doesn't exclude it if needed for team

### FCM Token Not Registering

**Problem:** Firebase token not being sent to server

**Solution:**
```kotlin
// In FirebaseMessagingService
override fun onNewToken(token: String) {
    Log.d(TAG, "New FCM token: $token")

    // Send to server
    lifecycleScope.launch {
        try {
            authRepository.registerFcmToken(token)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to register token", e)
        }
    }
}
```

**Check token manually:**
```kotlin
FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
    if (!task.isSuccessful) {
        Log.e(TAG, "Fetching FCM token failed", task.exception)
        return@addOnCompleteListener
    }

    val token = task.result
    Log.d(TAG, "FCM Token: $token")
}
```

## Network Problems

### API Calls Failing

**Error:** `Unable to resolve host: Connection refused`

**Solutions:**

1. **Check backend URL:**
   ```kotlin
   // In Settings or AuthViewModel
   Log.d(TAG, "Backend URL: ${BuildConfig.DEFAULT_BASE_URL}")
   ```

2. **Test connectivity:**
   ```bash
   # From Android device
   adb shell ping 192.168.1.100

   # Check if server is accessible
   adb shell curl http://192.168.1.100:8000/health
   ```

3. **Verify network permissions:**
   ```xml
   <!-- AndroidManifest.xml -->
   <uses-permission android:name="android.permission.INTERNET" />
   <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />
   ```

### SSL/TLS Certificate Errors

**Error:** `javax.net.ssl.SSLHandshakeException`

**Solution for Development (NOT production):**
```kotlin
// Create OkHttpClient that trusts all certificates
val unsafeOkHttpClient = OkHttpClient.Builder()
    .hostnameVerifier { _, _ -> true }
    .build()

// Use with Retrofit
Retrofit.Builder()
    .client(unsafeOkHttpClient)
    .build()
```

**Production Solution:**
- Use valid SSL certificates
- Add certificate pinning

### Timeout Errors

**Error:** `SocketTimeoutException: timeout`

**Solution:**
```kotlin
val okHttpClient = OkHttpClient.Builder()
    .connectTimeout(30, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .writeTimeout(30, TimeUnit.SECONDS)
    .build()
```

## Database Errors

### Migration Failures

**Error:** `IllegalStateException: A migration from X to Y was required`

**Solution:**
```kotlin
Room.databaseBuilder(context, AppDatabase::class.java, "database")
    .addMigrations(MIGRATION_11_12)
    .fallbackToDestructiveMigration() // CAUTION: Deletes all data
    .build()

val MIGRATION_11_12 = object : Migration(11, 12) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // SQL migration commands
        database.execSQL("ALTER TABLE projects ADD COLUMN progress INTEGER NOT NULL DEFAULT 0")
    }
}
```

### Database Corruption

**Error:** `SQLiteDatabaseCorruptException: database disk image is malformed`

**Solution:**
1. **Clear app data:**
   ```bash
   adb shell pm clear com.daylink.app
   ```

2. **Rebuild database:**
   ```kotlin
   Room.databaseBuilder(/*...*/)
       .fallbackToDestructiveMigration()
       .build()
   ```

### Foreign Key Constraint Failures

**Error:** `FOREIGN KEY constraint failed`

**Solution:**
Ensure foreign key entities are inserted before dependent entities:
```kotlin
// Insert project first
projectDao.insert(project)

// Then insert tasks
taskDao.insert(task.copy(projectId = project.id))
```

## Daylink Issues

### Speech Recognition Not Working

**Problem:** Voice commands not being recognized

**Solutions:**

1. **Check microphone permission:**
   ```kotlin
   if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
       requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_CODE)
   }
   ```

2. **Verify Google Speech Services installed:**
   ```bash
   adb shell pm list packages | grep google.android.tts
   ```

3. **Test speech recognizer:**
   ```kotlin
   val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
   intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)

   try {
       startActivityForResult(intent, SPEECH_REQUEST_CODE)
   } catch (e: ActivityNotFoundException) {
       Log.e(TAG, "Speech recognition not available", e)
   }
   ```

### TTS Not Speaking

**Problem:** Text-to-speech silent

**Solutions:**

1. **Initialize TTS:**
   ```kotlin
   val tts = TextToSpeech(context) { status ->
       if (status == TextToSpeech.SUCCESS) {
           tts.language = Locale.US
           tts.speak("Test", TextToSpeech.QUEUE_FLUSH, null, null)
       } else {
           Log.e(TAG, "TTS initialization failed")
       }
   }
   ```

2. **Check volume:**
   ```kotlin
   val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
   val volume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
   Log.d(TAG, "Current volume: $volume")
   ```

### Wake Word Not Detecting

**Problem:** Snowboy wake word detection not responding

**Solutions:**

1. **Check service running:**
   ```bash
   adb shell dumpsys activity services | grep WakeWordService
   ```

2. **Verify model file:**
   ```kotlin
   val modelFile = File(getExternalFilesDir(null), "snowboy.pmdl")
   if (!modelFile.exists()) {
       Log.e(TAG, "Wake word model file missing")
   }
   ```

3. **Check microphone access:**
   ```kotlin
   val audioRecord = AudioRecord(
       MediaRecorder.AudioSource.MIC,
       16000,
       AudioFormat.CHANNEL_IN_MONO,
       AudioFormat.ENCODING_PCM_16BIT,
       bufferSize
   )

   if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
       Log.e(TAG, "AudioRecord initialization failed")
   }
   ```

## Bluetooth Headset Problems

### Media Button Not Responding

**Problem:** Headset play/pause button doesn't trigger voice assistant

**Solutions:**

1. **Check MediaSession active:**
   ```kotlin
   mediaSession.isActive = true
   Log.d(TAG, "MediaSession active: ${mediaSession.isActive}")
   ```

2. **Verify callback registered:**
   ```kotlin
   mediaSession.setCallback(object : MediaSessionCompat.Callback() {
       override fun onMediaButtonEvent(mediaButtonEvent: Intent): Boolean {
           Log.d(TAG, "Media button event received")
           return super.onMediaButtonEvent(mediaButtonEvent)
       }
   })
   ```

3. **Check Bluetooth permissions:**
   ```xml
   <uses-permission android:name="android.permission.BLUETOOTH" />
   <uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
   ```

### Audio Not Routing to Headset

**Problem:** TTS plays through phone speaker instead of Bluetooth headset

**Solution:**
```kotlin
// Start Bluetooth SCO (Synchronous Connection-Oriented)
val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
audioManager.startBluetoothSco()
audioManager.isBluetoothScoOn = true
audioManager.mode = AudioManager.MODE_IN_COMMUNICATION

// Speak after SCO connected
Handler(Looper.getMainLooper()).postDelayed({
    tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, null)
}, 500)

// Stop SCO after speaking
tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
    override fun onDone(utteranceId: String?) {
        audioManager.stopBluetoothSco()
        audioManager.mode = AudioManager.MODE_NORMAL
    }
    override fun onError(utteranceId: String?) {}
    override fun onStart(utteranceId: String?) {}
})
```

## Sync Failures

### Outbox Items Not Syncing

**Problem:** Offline changes not syncing when back online

**Solutions:**

1. **Check WorkManager:**
   ```bash
   adb shell dumpsys jobscheduler | grep ModuleSyncWorker
   ```

2. **Trigger manual sync:**
   ```kotlin
   WorkManager.getInstance(context).enqueue(
       OneTimeWorkRequestBuilder<ModuleSyncWorker>().build()
   )
   ```

3. **Check network constraints:**
   ```kotlin
   val constraints = Constraints.Builder()
       .setRequiredNetworkType(NetworkType.CONNECTED)
       .build()

   val workRequest = PeriodicWorkRequestBuilder<ModuleSyncWorker>(15, TimeUnit.MINUTES)
       .setConstraints(constraints)
       .build()
   ```

4. **View outbox items:**
   ```kotlin
   lifecycleScope.launch {
       val pending = outboxDao.getPendingItems()
       Log.d(TAG, "Pending outbox items: ${pending.size}")
       pending.forEach {
           Log.d(TAG, "Outbox: ${it.entityType} ${it.operation} retries=${it.retryCount}")
       }
   }
   ```

### Conflict Resolution Errors

**Problem:** Sync conflicts causing data loss

**Solution:**
Server-wins is implemented, but verify:
```kotlin
// In ModuleSyncWorker
when (e.code()) {
    409 -> {
        // Fetch latest from server
        val latest = projectsApi.getProject(item.entityId)
        // Overwrite local
        projectDao.update(latest.toEntity())
        // Notify user
        showConflictNotification()
    }
}
```

## Testing Issues

### Instrumented Tests Failing

**Error:** `No connected devices!`

**Solution:**
```bash
# List devices
adb devices

# Start emulator
emulator -avd Pixel_5_API_34

# Install test APK
./gradlew installDebugAndroidTest
```

### Hilt Tests Not Running

**Error:** `HiltAndroidRule must be set before test starts`

**Solution:**
```kotlin
@HiltAndroidTest
class MyTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setup() {
        hiltRule.inject()
    }
}
```

### Test Database Issues

**Error:** `Cannot access database on main thread`

**Solution:**
```kotlin
val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
    .allowMainThreadQueries() // Only for tests
    .build()
```

## Debugging Tips

### Logcat Filtering

**View specific tags:**
```bash
# Filter by tag
adb logcat -s VoiceAssistant

# Filter by package
adb logcat --pid=$(adb shell pidof -s com.daylink.app)

# Clear logs
adb logcat -c

# Save to file
adb logcat > logcat.txt
```

### Network Inspection

**Use Charles Proxy or HTTP Toolkit:**
1. Install certificate on device
2. Configure proxy in WiFi settings
3. View all HTTP/HTTPS requests

**Or use Logcat:**
```kotlin
val loggingInterceptor = HttpLoggingInterceptor().apply {
    level = HttpLoggingInterceptor.Level.BODY
}

OkHttpClient.Builder()
    .addInterceptor(loggingInterceptor)
    .build()
```

### Breakpoint Debugging

**In Android Studio:**
1. Set breakpoint by clicking line number gutter
2. Run → Debug 'app'
3. App pauses at breakpoint
4. Use Step Over (F8), Step Into (F7), Step Out (Shift+F8)
5. Evaluate expressions in Debug window

### Database Inspection

**View Room database:**
1. Android Studio → View → Tool Windows → App Inspection
2. Select running app
3. Database Inspector tab
4. Query tables directly

**Or use adb:**
```bash
adb shell
run-as com.daylink.app
cd databases
sqlite3 voice_assistant_database

# SQL queries
SELECT * FROM projects;
SELECT * FROM outbox WHERE status = 'PENDING';
.quit
```

### Memory Leak Detection

**Use LeakCanary:**
```kotlin
// debug build.gradle.kts
dependencies {
    debugImplementation("com.squareup.leakcanary:leakcanary-android:2.12")
}
```

Automatically detects memory leaks and shows notifications.

## Summary

Common issues and solutions:

- **Build Errors** - Clean build, check KSP/Hilt configuration
- **Firebase** - Verify google-services.json, check token registration
- **Network** - Test connectivity, verify URLs, check timeouts
- **Database** - Handle migrations, check foreign keys
- **Voice** - Check permissions, verify TTS/speech services
- **Bluetooth** - Ensure MediaSession active, route audio correctly
- **Sync** - Trigger manual sync, check WorkManager constraints
- **Testing** - Use HiltAndroidRule, allow main thread queries
- **Debugging** - Use logcat filtering, breakpoints, database inspection

For issues not covered here, check GitHub issues or create a new issue with full logs.
