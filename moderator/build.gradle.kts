plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Uses the same Firebase project as the main app, so there is nothing extra to register.
val services = groovy.json.JsonSlurper().parse(rootProject.file("app/google-services.json")) as Map<*, *>
val projectInfo = services["project_info"] as Map<*, *>
val client = (services["client"] as List<*>).first() as Map<*, *>
val appId = (client["client_info"] as Map<*, *>)["mobilesdk_app_id"] as String
val apiKey = ((client["api_key"] as List<*>).first() as Map<*, *>)["current_key"] as String
val projectId = projectInfo["project_id"] as String

android {
    namespace = "com.openchat.mod"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.openchat.mod"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        resValue("string", "google_app_id", appId)
        resValue("string", "google_api_key", apiKey)
        resValue("string", "project_id", projectId)
    }
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("app/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildFeatures {
        compose = true
        resValues = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")

    implementation(platform("com.google.firebase:firebase-bom:34.4.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
}
