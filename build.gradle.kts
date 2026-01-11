// build.gradle.kts (project)
plugins {
  id("com.android.application") version "8.13.1" apply false
  id("org.jetbrains.kotlin.android") version "1.9.24" apply false
  id("org.jetbrains.kotlin.plugin.serialization") version "1.9.24" apply false
  id("com.google.devtools.ksp") version "1.9.24-1.0.20" apply false
  id("com.google.gms.google-services") version "4.4.2" apply false
  id("com.google.firebase.crashlytics") version "2.9.9" apply false
  id("com.google.firebase.firebase-perf") version "1.4.2" apply false // T188: Firebase Performance
  id("com.google.dagger.hilt.android") version "2.48" apply false
}
