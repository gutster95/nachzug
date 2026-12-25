import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// The signing key is not in the repository. Without it, Gradle signs with the debug key.
val keys = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f -> Properties().apply { f.inputStream().use(::load) } }

android {
    namespace = "app.nachzug"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.nachzug"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "1.3"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    signingConfigs {
        if (keys != null) create("release") {
            storeFile = rootProject.file(keys.getProperty("storeFile"))
            storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias")
            keyPassword = keys.getProperty("keyPassword")
        }
    }
    buildTypes {
        val signing = signingConfigs.findByName("release") ?: signingConfigs["debug"]
        release { signingConfig = signing }
        debug { signingConfig = signing }
    }
    buildFeatures { compose = true }
    // Compresses the engine inside the APK
    packaging { jniLibs { useLegacyPackaging = true } }
}

dependencies {
    implementation("fr.axl-lvy:stockfish-multiplatform-lite:0.2.0")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    testImplementation("junit:junit:4.13.2")
}
