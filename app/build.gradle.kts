import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Keys can be supplied two ways (CI uses GitHub Secrets -> env vars;
// local dev uses local.properties). Runtime user entry in the app UI wins.
val localProperties = Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
        localFile.inputStream().use { load(it) }
    }
}

fun propOrEnv(name: String): String {
    return System.getenv(name) ?: localProperties.getProperty(name) ?: ""
}

fun buildConfigString(value: String): String {
    val escaped = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\r", "\\r")
        .replace("\n", "\\n")
    return "\"$escaped\""
}

// Every successful build gets its own monotonically increasing number.
val buildNumber = (System.getenv("BUILD_NUMBER") ?: "1").toInt().coerceAtLeast(1)
val keystorePath = System.getenv("SIGNING_KEYSTORE_PATH")
    ?.takeIf { it.isNotBlank() && rootProject.file(it).exists() }
// Application Kotlin sources are not on the build-script classpath.
val githubRepo = "zigorminsk-debug/Valera"
val keystoreType = System.getenv("SIGNING_KEYSTORE_TYPE")
    ?: if (keystorePath?.endsWith(".p12") == true) "PKCS12" else "JKS"

android {
    namespace = "com.valera"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.valera"
        minSdk = 24
        targetSdk = 34
        versionCode = buildNumber
        versionName = "1.0.$buildNumber"
        multiDexEnabled = true
        vectorDrawables { useSupportLibrary = true }
        // MediaPipe GenAI ships arm64-v8a + x86_64 native libs only.
        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        buildConfigField("int", "BUILD_NUMBER", buildNumber.toString())
        buildConfigField("String", "GITHUB_REPO", buildConfigString(githubRepo))
        buildConfigField("String", "GEMINI_API_KEY", buildConfigString(propOrEnv("GEMINI_API_KEY")))
        buildConfigField("String", "GOOGLE_TTS_API_KEY", buildConfigString(propOrEnv("GOOGLE_TTS_API_KEY")))
        buildConfigField("String", "ELEVENLABS_API_KEY", buildConfigString(propOrEnv("ELEVENLABS_API_KEY")))
        buildConfigField("String", "GOOGLE_SEARCH_API_KEY", buildConfigString(propOrEnv("GOOGLE_SEARCH_API_KEY")))
        buildConfigField("String", "GOOGLE_SEARCH_ENGINE_ID", buildConfigString(propOrEnv("GOOGLE_SEARCH_ENGINE_ID")))
        buildConfigField("String", "GITHUB_API_TOKEN", buildConfigString(propOrEnv("GITHUB_API_TOKEN")))
    }

    signingConfigs {
        create("release") {
            if (keystorePath != null) {
                storeFile = file(keystorePath)
                storeType = keystoreType
                storePassword = System.getenv("KEY_STORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePath != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        viewBinding = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.google.code.gson:gson:2.11.0")

    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Offline speech recognition + wake word (runs on-device)
    implementation("com.alphacephei:vosk-android:0.3.75")
    // On-device LLM (Gemma) fallback
    implementation("com.google.mediapipe:tasks-genai:0.10.35")
}
