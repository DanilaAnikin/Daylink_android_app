#!/bin/bash

echo "🔥 Activating Firebase Integration..."

# Step 1: Backup original files
cp app/src/main/java/com/danila/voiceassistant/MainActivity.kt app/src/main/java/com/danila/voiceassistant/MainActivity.kt.backup
cp app/src/main/java/com/danila/voiceassistant/service/FirebaseMessagingService.kt app/src/main/java/com/danila/voiceassistant/service/FirebaseMessagingService.kt.backup

echo "✅ Backup files created"

# Step 2: Uncomment Firebase imports in MainActivity.kt
sed -i 's|// import com.google.firebase.messaging.FirebaseMessaging|import com.google.firebase.messaging.FirebaseMessaging|' app/src/main/java/com/danila/voiceassistant/MainActivity.kt

# Step 3: Uncomment Firebase code block in MainActivity.kt
sed -i '/\/\/ TODO: Uncomment after Firebase dependencies sync/,/\*\//c\
        FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->\
            if (!task.isSuccessful) {\
                Log.w("MainActivity", "Fetching FCM registration token failed", task.exception)\
                return@addOnCompleteListener\
            }\
\
            val token = task.result\
            Log.d("MainActivity", "FCM Token: $token")\
            AppSettings.setFcmToken(this@MainActivity, token)\
\
            val deviceId = AppSettings.getDeviceId(this@MainActivity)\
            Log.i("MainActivity", "Device registered - ID: $deviceId, FCM: ${token.take(20)}...")\
\
            CoroutineScope(Dispatchers.IO).launch {\
                try {\
                    val apiService = RetrofitClient.getApiService(this@MainActivity)\
                    val requestBody = DeviceRegistrationRequest(\
                        deviceId = deviceId,\
                        fcmToken = token\
                    )\
                    val response = apiService.registerDevice(requestBody)\
                    Log.i("MainActivity", "Server registration: ${response.message}")\
                } catch (e: Exception) {\
                    Log.w("MainActivity", "Server registration failed: ${e.message}")\
                }\
            }\
        }' app/src/main/java/com/danila/voiceassistant/MainActivity.kt

# Step 4: Uncomment Firebase imports in FirebaseMessagingService.kt
sed -i 's|// import com.google.firebase.messaging.FirebaseMessagingService|import com.google.firebase.messaging.FirebaseMessagingService|' app/src/main/java/com/danila/voiceassistant/service/FirebaseMessagingService.kt
sed -i 's|// import com.google.firebase.messaging.RemoteMessage|import com.google.firebase.messaging.RemoteMessage|' app/src/main/java/com/danila/voiceassistant/service/FirebaseMessagingService.kt

# Step 5: Uncomment the full Firebase service class
sed -i '/\/\/ TODO: Uncomment after gradle sync/,/class DaylinkFirebaseMessagingService {/c\
class DaylinkFirebaseMessagingService : FirebaseMessagingService() {\
\
    companion object {\
        private const val TAG = "FCMService"\
    }\
\
    override fun onNewToken(token: String) {\
        super.onNewToken(token)\
        Log.d(TAG, "New FCM token: $token")\
        \
        // Save token locally\
        AppSettings.setFcmToken(this, token)\
        \
        // Send token to server\
        sendTokenToServer(token)\
    }\
\
    override fun onMessageReceived(remoteMessage: RemoteMessage) {\
        super.onMessageReceived(remoteMessage)\
        \
        Log.d(TAG, "Message received from: ${remoteMessage.from}")\
        \
        // Extract message data\
        val messageText = remoteMessage.data["message"] ?: remoteMessage.notification?.body ?: ""\
        val messageType = remoteMessage.data["type"] ?: "general"\
        \
        if (messageText.isNotBlank()) {\
            // Start background TTS to speak the message\
            val intent = Intent(this, BackgroundTtsService::class.java).apply {\
                putExtra("text_to_speak", messageText)\
                putExtra("message_type", messageType)\
                putExtra("is_server_message", true)\
            }\
            startForegroundService(intent)\
        }\
        \
        Log.d(TAG, "Processing server message: $messageText")\
    }\
\
    private fun sendTokenToServer(token: String) {\
        CoroutineScope(Dispatchers.IO).launch {\
            try {\
                val deviceId = AppSettings.getDeviceId(this@DaylinkFirebaseMessagingService)\
                val apiService = RetrofitClient.getApiService(this@DaylinkFirebaseMessagingService)\
                \
                val requestBody = DeviceRegistrationRequest(\
                    deviceId = deviceId,\
                    fcmToken = token\
                )\
                \
                val response = apiService.registerDevice(requestBody)\
                \
                if (response.status == "success") {\
                    Log.i(TAG, "Token sent to server successfully: ${response.message}")\
                } else {\
                    Log.w(TAG, "Failed to send token to server: ${response.message}")\
                }\
                \
            } catch (e: Exception) {\
                Log.w(TAG, "Error sending token to server: ${e.message}")\
                // This is expected if server is not running - handled gracefully\
            }\
        }\
    }\
}' app/src/main/java/com/danila/voiceassistant/service/FirebaseMessagingService.kt

# Remove placeholder class
sed -i '/\/\/ Placeholder until Firebase dependencies are synced/,$d' app/src/main/java/com/danila/voiceassistant/service/FirebaseMessagingService.kt

echo "🔥 Firebase code activated!"

# Step 6: Test compilation
echo "📱 Testing Firebase compilation..."
./gradlew compileDebugKotlin

if [ $? -eq 0 ]; then
    echo "✅ SUCCESS: Firebase dependencies resolved and code compiled!"
    echo "🚀 Your app now has full Firebase push notification support!"
else
    echo "❌ FAILED: Firebase dependencies not resolved. Restoring backups..."
    cp app/src/main/java/com/danila/voiceassistant/MainActivity.kt.backup app/src/main/java/com/danila/voiceassistant/MainActivity.kt
    cp app/src/main/java/com/danila/voiceassistant/service/FirebaseMessagingService.kt.backup app/src/main/java/com/danila/voiceassistant/service/FirebaseMessagingService.kt
    echo "📁 Original files restored. Try running './gradlew --refresh-dependencies build' first."
fi

echo "🔥 Firebase activation script completed!"