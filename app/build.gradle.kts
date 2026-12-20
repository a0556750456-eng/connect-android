import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val supabaseUrl = localProperties.getProperty("SUPABASE_URL") ?: "https://wayqgxtgcbkarbvfkneh.supabase.co"
val supabasePublishableKey = localProperties.getProperty("SUPABASE_PUBLISHABLE_KEY") ?: "sb_publishable_vFqVFyT9n_D-ah1E1hD4Jw_WU6DsbHd"
val firebaseApiKey = localProperties.getProperty("FIREBASE_API_KEY") ?: System.getenv("FIREBASE_API_KEY") ?: "AIzaSyAOmIaY3sSQqQcO_3zJsZ5hpcXFChQDUOE"
val firebaseApplicationId = localProperties.getProperty("FIREBASE_APPLICATION_ID") ?: System.getenv("FIREBASE_APPLICATION_ID") ?: "1:554597209828:android:a8efc5de8ac17559a3bef1"
val firebaseProjectId = localProperties.getProperty("FIREBASE_PROJECT_ID") ?: System.getenv("FIREBASE_PROJECT_ID") ?: "connect-baa96"
val firebaseSenderId = localProperties.getProperty("FIREBASE_SENDER_ID") ?: System.getenv("FIREBASE_SENDER_ID") ?: "554597209828"
val turnServerUrls = localProperties.getProperty("TURN_SERVER_URLS") ?: System.getenv("TURN_SERVER_URLS") ?: ""
val turnServerUsername = localProperties.getProperty("TURN_SERVER_USERNAME") ?: System.getenv("TURN_SERVER_USERNAME") ?: ""
val turnServerCredential = localProperties.getProperty("TURN_SERVER_CREDENTIAL") ?: System.getenv("TURN_SERVER_CREDENTIAL") ?: ""
fun asBuildConfigString(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val signingStorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
val signingKeyAlias = System.getenv("ANDROID_KEY_ALIAS")
val signingKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")
val signingStoreFile = rootProject.file("connect-upload.jks")
val hasReleaseSigning = signingStorePassword != null &&
    signingKeyAlias != null &&
    signingKeyPassword != null &&
    signingStoreFile.exists()

android {
    namespace = "com.connect.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.connect.app"
        minSdk = 26
        targetSdk = 35
        val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = buildNumber
        versionName = "2.0.2"
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$supabasePublishableKey\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"$firebaseApiKey\"")
        buildConfigField("String", "FIREBASE_APPLICATION_ID", "\"$firebaseApplicationId\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"$firebaseProjectId\"")
        buildConfigField("String", "FIREBASE_SENDER_ID", "\"$firebaseSenderId\"")
        buildConfigField("String", "TURN_SERVER_URLS", asBuildConfigString(turnServerUrls))
        buildConfigField("String", "TURN_SERVER_USERNAME", asBuildConfigString(turnServerUsername))
        buildConfigField("String", "TURN_SERVER_CREDENTIAL", asBuildConfigString(turnServerCredential))
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = signingStoreFile
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.0")

    implementation(platform("io.github.jan-tennert.supabase:bom:3.5.0"))
    implementation("io.github.jan-tennert.supabase:auth-kt")
    implementation("io.github.jan-tennert.supabase:functions-kt")
    implementation("io.github.jan-tennert.supabase:postgrest-kt")
    implementation("io.github.jan-tennert.supabase:storage-kt")
    implementation("io.github.jan-tennert.supabase:realtime-kt")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.ktor:ktor-client-android:3.0.3")
    implementation("io.github.webrtc-sdk:android:150.7871.10")
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("me.pushy:sdk:1.0.129")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
