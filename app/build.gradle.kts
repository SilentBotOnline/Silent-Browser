plugins {
    alias(libs.plugins.android.application)
}

android {
    // Replace these with the values already used by your app.
    namespace = "YOUR.APP.NAMESPACE"
    compileSdk = YOUR_COMPILE_SDK

    defaultConfig {
        applicationId = "YOUR.APP.ID"
        minSdk = YOUR_MIN_SDK
        targetSdk = YOUR_TARGET_SDK
        versionCode = YOUR_VERSION_CODE
        versionName = "YOUR_VERSION_NAME"
    }

    signingConfigs {
        create("release") {
            storeFile = file(
                System.getenv("ANDROID_KEYSTORE_PATH") ?: "release.keystore"
            )
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                ?: error("ANDROID_KEYSTORE_PASSWORD is required")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                ?: error("ANDROID_KEY_ALIAS is required")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
                ?: error("ANDROID_KEY_PASSWORD is required")
        }
    }

    buildTypes {
        getByName("release") {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }
}
