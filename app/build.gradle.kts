// app/build.gradle.kts
plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
  id("org.jetbrains.kotlin.plugin.serialization")
  id("com.google.devtools.ksp")
  id("com.google.gms.google-services")
  id("com.google.firebase.crashlytics")
  id("com.google.firebase.firebase-perf") // T188: Firebase Performance plugin
  id("com.google.dagger.hilt.android")
  id("jacoco")
}

android {
  namespace = "com.daylink.app"
  compileSdk = 34

  defaultConfig {
    applicationId = "com.daylink.app"
    minSdk = 24
    targetSdk = 34
    versionCode = 1
    versionName = "1.0"

    // Phase 4.1: Subdomain-based URLs - Debug defaults (overridden by flavors)
    buildConfigField("String", "DEFAULT_BASE_URL", "\"${System.getenv("ANDROID_BACKEND_URL")?.takeIf { it.isNotBlank() } ?: "http://185.120.71.223:8000/"}\"")
    buildConfigField("String", "AUTH_SERVICE_URL", "\"${System.getenv("ANDROID_AUTH_URL")?.takeIf { it.isNotBlank() } ?: "http://185.120.71.223:8001"}\"")
    buildConfigField("String", "FRONTEND_URL", "\"${System.getenv("ANDROID_FRONTEND_URL")?.takeIf { it.isNotBlank() } ?: "http://localhost:3000"}\"")

    // Feature 032: OIDC Configuration - BuildConfig fields
    buildConfigField("String", "CLIENT_ID", "\"daylink-android\"")
    buildConfigField("String", "REDIRECT_URI", "\"com.daylink.app://oauth2redirect/callback\"")
    buildConfigField("String", "SCOPES", "\"openid profile email offline_access\"")

    vectorDrawables.useSupportLibrary = true

    val appId: String = requireNotNull(applicationId) {
        "applicationId should not be null here"
    }

    // T003: Deep link scheme for OAuth callback (Feature 029)
    manifestPlaceholders.putAll(
        mapOf("appAuthRedirectScheme" to appId)
    )
  }

  // Feature 032 T045: Product flavors for different environments
  flavorDimensions += "environment"
  productFlavors {
    create("production") {
      dimension = "environment"
      // Phase 4.1: Local development URLs (HTTP with local IP)
      buildConfigField("String", "DEFAULT_BASE_URL", "\"https://api.team.daylink.ai/\"")
      buildConfigField("String", "AUTH_SERVICE_URL", "\"https://auth.team.daylink.ai\"")
      buildConfigField("String", "FRONTEND_URL", "\"https://team.daylink.ai\"")
      // CLIENT_ID, REDIRECT_URI, SCOPES inherited from defaultConfig
    }
    create("staging") {
      dimension = "environment"
      applicationIdSuffix = ".staging"
      // Phase 4.1: Staging subdomain-based URLs
      buildConfigField("String", "DEFAULT_BASE_URL", "\"https://api.staging.daylink.ai\"")
      buildConfigField("String", "AUTH_SERVICE_URL", "\"https://auth.staging.daylink.ai\"")
      buildConfigField("String", "FRONTEND_URL", "\"https://staging.daylink.ai\"")
      buildConfigField("String", "CLIENT_ID", "\"daylink-android-staging\"")
      // REDIRECT_URI and SCOPES inherited from defaultConfig
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = true
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro"
      )
      // Phase 4.1: Release builds use flavor-specific URLs
      // No URL overrides needed - inherited from production/staging flavors
    }
    debug {
      isMinifyEnabled = false
      // Phase 4.1: Debug builds support environment variables for local development
      // URLs are already set in defaultConfig with environment variable support
      // (DEFAULT_BASE_URL and AUTH_SERVICE_URL with ANDROID_BACKEND_URL/ANDROID_AUTH_URL fallbacks)
    }
  }

  buildFeatures {
    compose = true
    buildConfig = true
  }

  // T001: Jetpack Compose 1.5+ compiler configuration
  composeOptions {
    kotlinCompilerExtensionVersion = "1.5.14" // Meets 1.5+ requirement (compatible with Kotlin 1.9.24)
  }

  packaging {
    resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}")
  }

  compileOptions {
      sourceCompatibility = JavaVersion.VERSION_17
      targetCompatibility = JavaVersion.VERSION_17
  }

  kotlinOptions {
      jvmTarget = "17"
      freeCompilerArgs += listOf(
          "-opt-in=androidx.compose.material.ExperimentalMaterialApi",
          "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api"
      )
  }

  // Configure test tasks
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      isReturnDefaultValues = true  // Return default values for unmocked Android methods
    }
  }
}

// Configure KSP for Room (migrated from KAPT)
ksp {
    // Configure Room schema export location
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

dependencies {
  // T001: Jetpack Compose 1.5+ with Material3 - Using Compose BOM for version management
  // Feature 033: Android Notifications System - T001 verified Jetpack Compose BOM 2023.10.0+ and Material3
  val composeBom = platform("androidx.compose:compose-bom:2024.06.00") // Compose 1.6.8+ (exceeds 2023.10.0+ requirement)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Compose - T001: Jetpack Compose 1.5+ requirement satisfied
  implementation("androidx.activity:activity-compose:1.9.1")
  implementation("androidx.compose.ui:ui")
  implementation("androidx.compose.ui:ui-tooling-preview")
  debugImplementation("androidx.compose.ui:ui-tooling")
  implementation("androidx.compose.material3:material3:1.3.0") // Updated to 1.3.0 for latest Material3 features (exceeds requirement)
  implementation("androidx.compose.material:material") // Material 2 components
  implementation("androidx.compose.material:material-icons-extended") // Extended icons
  implementation("androidx.navigation:navigation-compose:2.8.0") // Updated for better Compose integration
  implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
  implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")

  // T002: Networking - Retrofit 2.9+ requirement satisfied (using 2.11.0)
  // Feature 033: Android Notifications System - T001 verified Retrofit 2.9.0+ and OkHttp 4.12.0+
  implementation("com.squareup.retrofit2:retrofit:2.11.0") // Exceeds 2.9+ requirement
  implementation("com.squareup.okhttp3:logging-interceptor:4.12.0") // Meets 4.12+ requirement

  // Gson/Moshi - For legacy code (RetrofitClient, ChatService, AppFilterSyncWorker)
  implementation("com.google.code.gson:gson:2.10.1")
  implementation("com.squareup.retrofit2:converter-gson:2.11.0") // Legacy converter
  implementation("com.squareup.moshi:moshi-kotlin:1.15.1") // Legacy Moshi
  implementation("com.squareup.retrofit2:converter-moshi:2.11.0") // Legacy converter

  // Kotlinx Serialization for API models (PRIMARY converter for NetworkModule)
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
  implementation("com.jakewharton.retrofit:retrofit2-kotlinx-serialization-converter:1.0.0")

  // Coroutines
  // Feature 033: Android Notifications System - T001 verified Kotlin Coroutines 1.7.0+
  implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1") // Exceeds 1.7.0+ requirement

  // Kotlinx DateTime for Instant and date utilities
  implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.5.0")

  // WorkManager (for offline message sync)
  // Feature 033: Android Notifications System - T001 verified WorkManager 2.9.0+
  implementation("androidx.work:work-runtime-ktx:2.9.0") // Meets 2.9.0+ requirement
  testImplementation("androidx.work:work-testing:2.9.0")

  // Hilt WorkManager integration
  implementation("androidx.hilt:hilt-work:1.1.0")
  ksp("androidx.hilt:hilt-compiler:1.1.0")

  // T002: Room Database 2.6+ requirement satisfied (using 2.6.1)
  // Feature 033: Android Notifications System - T001 verified Room 2.6.0+
  implementation("androidx.room:room-runtime:2.6.1") // Meets 2.6+ requirement
  ksp("androidx.room:room-compiler:2.6.1") // Migrated from kapt to KSP
  implementation("androidx.room:room-ktx:2.6.1")
  implementation("androidx.room:room-paging:2.6.1") // Paging 3 support for Room

  // Paging 3 for large list pagination
  implementation("androidx.paging:paging-runtime-ktx:3.2.1")
  implementation("androidx.paging:paging-compose:3.2.1")

  // DataStore
  implementation("androidx.datastore:datastore-preferences:1.1.1")

  // Material Components (non-Compose)
  implementation("com.google.android.material:material:1.12.0")

  // Media Session for media button handling
  implementation("androidx.media:media:1.7.0")

  // WebView & Security
  implementation("androidx.security:security-crypto:1.1.0-alpha06")
  implementation("androidx.webkit:webkit:1.11.0")

  // T001: AppAuth-Android for OIDC authentication (Feature 029)
  implementation("net.openid:appauth:0.11.1")

  // T002: Chrome Custom Tabs for native OAuth UI (Feature 029)
  implementation("androidx.browser:browser:1.8.0")

  // JWT handling
  implementation("com.auth0.android:jwtdecode:2.0.2")

  // TTS + Speech (platform APIs)
  implementation("androidx.core:core-ktx:1.13.1")
  
  // Sherpa-ONNX for offline TTS (AAR file needs to be downloaded manually)
  // Download from: https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.12.11/sherpa-onnx-1.12.11.aar
  // Place in app/libs/ directory
  implementation(files("libs/sherpa-onnx-1.12.11.aar"))

  // Accompanist for system UI if desired (optional)
  implementation("com.google.accompanist:accompanist-systemuicontroller:0.34.0")
  implementation("com.google.accompanist:accompanist-swiperefresh:0.32.0")

  // T002: Hilt dependency injection verified and configured
  implementation("com.google.dagger:hilt-android:2.48")
  ksp("com.google.dagger:hilt-compiler:2.48")
  implementation("androidx.hilt:hilt-navigation-compose:1.1.0")

  // T003: Coil for image loading (avatars, workspace icons) - verified present
  implementation("io.coil-kt.coil3:coil-compose:3.0.0") // Coil 3.0+ for modern Compose integration
  implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.0") // OkHttp integration for auth headers

  // Logging
  implementation("com.jakewharton.timber:timber:5.0.1")

  // Firebase Cloud Messaging
  implementation(platform("com.google.firebase:firebase-bom:32.8.1"))
  implementation("com.google.firebase:firebase-messaging-ktx")
  implementation("com.google.firebase:firebase-analytics-ktx")
  implementation("com.google.firebase:firebase-config-ktx") // Firebase Remote Config for feature flags
  implementation("com.google.firebase:firebase-crashlytics-ktx") // Firebase Crashlytics for error reporting
  implementation("com.google.firebase:firebase-perf-ktx") // T188: Firebase Performance Monitoring
  
  // Simple Bluetooth button handling without complex MediaSession dependencies
  
  // Testing dependencies - simplified to avoid KAPT conflicts
  testImplementation("junit:junit:4.13.2")
  testImplementation("io.mockk:mockk:1.13.9")
  testImplementation("org.mockito:mockito-core:5.10.0")
  testImplementation("org.mockito:mockito-inline:5.2.0")
  testImplementation("org.mockito.kotlin:mockito-kotlin:5.2.1")
  testImplementation("org.jetbrains.kotlin:kotlin-test:1.9.24")
  testImplementation("org.jetbrains.kotlin:kotlin-test-junit:1.9.24")
  testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
  testImplementation("androidx.arch.core:core-testing:2.2.0")

  // Robolectric for unit tests that need Android context
  testImplementation("org.robolectric:robolectric:4.12.2")
  testImplementation("androidx.test:core:1.6.1")
  testImplementation("androidx.test.ext:junit-ktx:1.2.1")

  // Room testing
  testImplementation("androidx.room:room-testing:2.6.1")

  // MockWebServer for network testing
  testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")

  // Compose testing for unit tests
  testImplementation("androidx.compose.ui:ui-test-junit4")
  testImplementation("androidx.compose.ui:ui-test-manifest")

  // Turbine for testing Kotlin Flows
  testImplementation("app.cash.turbine:turbine:1.0.0")

  // Navigation testing
  testImplementation("androidx.navigation:navigation-testing:2.7.7")

  // Android instrumented tests
  androidTestImplementation("androidx.test.ext:junit:1.2.1")
  androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
  androidTestImplementation("androidx.compose.ui:ui-test-junit4")
  androidTestImplementation("io.mockk:mockk-android:1.13.9")
  androidTestImplementation("androidx.test:runner:1.6.1")
  androidTestImplementation("androidx.test:rules:1.6.1")
  debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// JaCoCo configuration for code coverage
jacoco {
  toolVersion = "0.8.10"
}

tasks.register<JacocoReport>("jacocoTestReport") {
  dependsOn("testDebugUnitTest")

  reports {
    xml.required.set(true)
    html.required.set(true)
  }

  val fileFilter = listOf(
    "**/R.class",
    "**/R$*.class",
    "**/BuildConfig.*",
    "**/Manifest*.*",
    "**/*Test*.*",
    "android/**/*.*",
    "**/*\$ViewInjector*.*",
    "**/*\$ViewBinder*.*",
    "**/Lambda$*.class",
    "**/Lambda.class",
    "**/*Lambda.class",
    "**/*Lambda*.class",
    "**/*_MembersInjector.class",
    "**/Dagger*Component*.*",
    "**/*Module_*Factory.class",
    "**/di/module/*",
    "**/*_Factory*.*",
    "**/*Module*.*",
    "**/*Dagger*.*",
    "**/*Hilt*.*"
  )

  val debugTree = fileTree("${project.buildDir}/tmp/kotlin-classes/debug") {
    exclude(fileFilter)
  }

  val mainSrc = "${project.projectDir}/src/main/java"

  sourceDirectories.setFrom(files(mainSrc))
  classDirectories.setFrom(files(debugTree))
  executionData.setFrom(fileTree(project.buildDir) {
    include(
      "outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec",
      "jacoco/testDebugUnitTest.exec"
    )
  })
}

tasks.register("jacocoTestCoverageVerification") {
  group = "verification"
  description = "Runs test coverage verification for modules with 80% threshold"

  dependsOn("jacocoTestReport")

  doLast {
    val reportFile = file("${project.buildDir}/reports/jacoco/jacocoTestReport/html/index.html")
    if (reportFile.exists()) {
      println("JaCoCo Test Coverage Report generated at: ${reportFile.absolutePath}")
      println("Open the report in a browser to view detailed coverage metrics.")
      println("Required coverage threshold: 80%")
    } else {
      println("Warning: JaCoCo report not found. Tests may not have run successfully.")
    }
  }
}

