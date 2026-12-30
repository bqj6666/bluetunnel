plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.bqj6666.bluetunnel"
    compileSdk = 37
    compileSdkMinor = 2
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.bqj6666.bluetunnel"
        minSdk = 30
        targetSdk = 35
        versionCode = 42
        versionName = "3.1.0-beta.2"
    }

    signingConfigs {
        create("stable") {
            storeFile = file("debug-signing.jks")
            storePassword = "android"
            keyAlias = "btpipe"
            keyPassword = "android"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("stable")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("stable")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        // Kotlin 2.x 起 Compose 编译器由 kotlin.plugin.compose 提供
    }
}

dependencies {
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation(platform("androidx.compose:compose-bom:2026.05.01"))
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.compose.material3:material3:1.6.0-alpha02")
    implementation("androidx.wear.compose:compose-material3:1.8.0-alpha05")
    implementation("androidx.wear.compose:compose-foundation:1.8.0-alpha05")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.2")
}
