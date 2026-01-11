# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Room Database Rules
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Retrofit Rules
-keepattributes Signature
-keepattributes *Annotation*
-keep class retrofit2.** { *; }
-keepclassmembers,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}
-dontwarn retrofit2.**
-dontwarn okhttp3.**
-dontwarn okio.**

# Hilt Rules
-keep class dagger.hilt.** { *; }
-keep class javax.inject.** { *; }
-keep class * extends dagger.hilt.android.internal.managers.ViewComponentManager$FragmentContextWrapper
-keep class com.daylink.app.di.** { *; }

# Gson Rules (used by Retrofit)
-keepattributes Signature
-keepattributes *Annotation*
-dontwarn sun.misc.**
-keep class com.google.gson.** { *; }
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.daylink.app.**$$serializer { *; }
-keepclassmembers class com.daylink.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.daylink.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep data models for API
-keep class com.daylink.app.data.remote.models.** { *; }
-keep class com.daylink.app.data.local.entities.** { *; }
-keep class com.daylink.app.domain.models.** { *; }

# Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Coil Image Loading
-keep class coil3.** { *; }
-dontwarn coil3.**

# WorkManager
-keep class * extends androidx.work.Worker
-keep class * extends androidx.work.CoroutineWorker
-keep class * extends androidx.work.ListenableWorker
-keepclassmembers class * extends androidx.work.Worker {
    public <init>(android.content.Context,androidx.work.WorkerParameters);
}

# Firebase
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**

# Keep generic signature of Call, Response (R8 full mode strips signatures from non-kept items).
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# Material3 Compose Rules
-keep class androidx.compose.material3.** { *; }
-keep class androidx.compose.ui.** { *; }
-keep class androidx.compose.runtime.** { *; }
-dontwarn androidx.compose.**
-keepclassmembers class androidx.compose.** {
    *;
}

# Notification System (Feature 033) - Explicit rules for critical classes
# Keep Retrofit DTOs for notification API endpoints
-keep class com.daylink.app.data.remote.dto.Notification** { *; }
-keep class com.daylink.app.data.remote.dto.notification** { *; }

# Keep Room entities for notification database
-keep class com.daylink.app.data.local.entities.Notification** { *; }
-keep class com.daylink.app.data.local.entities.Forwarding** { *; }
-keep class com.daylink.app.data.local.entities.Filtering** { *; }
-keep class com.daylink.app.data.local.entities.AIAgent** { *; }

# Keep Room DAOs for notification queries
-keep interface com.daylink.app.data.local.dao.Notification** { *; }
-keep interface com.daylink.app.data.local.dao.ForwardingStatus** { *; }
-keep interface com.daylink.app.data.local.dao.WorkspaceSettings** { *; }

# Keep domain models for notification business logic
-keep class com.daylink.app.domain.models.Notification** { *; }
-keep class com.daylink.app.domain.models.Forwarding** { *; }
-keep class com.daylink.app.domain.models.Filtering** { *; }
-keep class com.daylink.app.domain.models.AIAgent** { *; }
-keep class com.daylink.app.domain.models.SourceChannel { *; }
-keep class com.daylink.app.domain.models.ForwardingChannel { *; }
-keep class com.daylink.app.domain.models.SyncStatus { *; }
-keep class com.daylink.app.domain.models.DeliveryStatus { *; }
-keep class com.daylink.app.domain.models.FilteringStatus { *; }
-keep class com.daylink.app.domain.models.AIProcessingStatus { *; }

# Keep Gson TypeAdapters for notification DTOs (if using custom adapters)
-keep class com.daylink.app.data.remote.dto.**$TypeAdapter { *; }

# Keep WebSocket message classes for real-time sync
-keep class com.daylink.app.services.NotificationWebSocketService** { *; }

# Keep notification encryption manager methods
-keep class com.daylink.app.security.NotificationEncryptionManager { *; }
