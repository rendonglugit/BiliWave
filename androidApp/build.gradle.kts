plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "com.biliwave.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.biliwave.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    signingConfigs {
        val keystorePath = System.getenv("BILIWAVE_KEYSTORE_PATH")
        if (!keystorePath.isNullOrBlank() && file(keystorePath).exists()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("BILIWAVE_KEYSTORE_PASSWORD") ?: ""
                keyAlias = System.getenv("BILIWAVE_KEY_ALIAS") ?: ""
                keyPassword = System.getenv("BILIWAVE_KEY_PASSWORD") ?: ""
            }
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(projects.composeApp)
    implementation(projects.core.database)
    implementation(projects.core.player)
    implementation(libs.androidx.activity.compose)
}
