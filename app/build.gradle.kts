plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.monika.assistant"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.monika.assistant"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField(
            "String",
            "APP_SHARED_SECRET",
            "\"${project.findProperty("APP_SHARED_SECRET") ?: System.getenv("APP_SHARED_SECRET") ?: ""}\""
        )
        buildConfigField(
            "String",
            "ELEVENLABS_API_KEY",
            "\"${project.findProperty("ELEVENLABS_API_KEY") ?: System.getenv("ELEVENLABS_API_KEY") ?: ""}\""
        )
        buildConfigField(
            "String",
            "ELEVENLABS_VOICE_ID",
            "\"${project.findProperty("ELEVENLABS_VOICE_ID") ?: System.getenv("ELEVENLABS_VOICE_ID") ?: "21m00Tcm4TlvDq8ikWAM"}\""
        )
        buildConfigField(
            "String",
            "GROQ_API_KEY",
            "\"${project.findProperty("GROQ_API_KEY") ?: System.getenv("GROQ_API_KEY") ?: ""}\""
        )
        buildConfigField(
            "String",
            "GROQ_MODEL",
            "\"${project.findProperty("GROQ_MODEL") ?: System.getenv("GROQ_MODEL") ?: "llama-3.1-8b-instant"}\""
        )
    }

    buildTypes {
        debug { isMinifyEnabled = false }
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.compose.ui:ui:1.6.0")
    implementation("androidx.compose.ui:ui-tooling-preview:1.6.0")
    implementation("androidx.compose.animation:animation:1.6.0")
    implementation("androidx.compose.material3:material3:1.2.0")
    implementation("androidx.compose.material:material-icons-extended:1.6.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
}
