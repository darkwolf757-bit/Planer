plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val font = file("src/main/assets/font.ttf")
if (!font.exists()) runCatching {
    font.parentFile.mkdirs()
    val bytes = uri("https://raw.githubusercontent.com/google/fonts/main/ofl/ptsans/PT_Sans-Web-Regular.ttf").toURL().readBytes()
    font.writeBytes(bytes)
}

val vosk = file("src/main/assets/vosk.zip")
if (!vosk.exists()) {
    vosk.parentFile.mkdirs()
    vosk.writeBytes(uri("https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip").toURL().readBytes())
}

android {
    namespace = "com.example.shift"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.shift"
        minSdk = 26
        targetSdk = 35
        versionCode = 32
        versionName = "3.4"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            isDebuggable = false
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api")
    }
}

dependencies {
    implementation("org.maplibre.gl:android-sdk:11.8.0")
    implementation("net.java.dev.jna:jna:5.13.0@aar")
    implementation("com.alphacephei:vosk-android:0.3.47@aar")
    implementation("com.google.mediapipe:tasks-genai:0.10.27")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
}
