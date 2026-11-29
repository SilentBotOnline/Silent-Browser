plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "online.silentbot.silentbrowser"
    compileSdk = 35

    defaultConfig {
        applicationId = "online.silentbot.silentbrowser"
        minSdk = 24
        targetSdk = 35
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME") ?: "1.0.0"
    }

    signingConfigs {
        create("release") {
            val keyStorePath = System.getenv("KEYSTORE_PATH")
            if (!keyStorePath.isNullOrBlank()) {
                storeFile = file(keyStorePath)
            }
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("release")
        }
    }
}

gradle.taskGraph.whenReady {
    val releaseSigningRequested = allTasks.any {
        it.path == ":app:assembleRelease" || it.path == ":app:bundleRelease"
    }
    if (releaseSigningRequested) {
        val signing = project(":app").extensions
            .getByType<com.android.build.gradle.AppExtension>()
            .signingConfigs.getByName("release")
        val complete = signing.storeFile?.isFile == true &&
            !signing.storePassword.isNullOrBlank() &&
            !signing.keyAlias.isNullOrBlank() &&
            !signing.keyPassword.isNullOrBlank()
        if (!complete) {
            throw GradleException("Android release tasks require the configured production upload keystore and credentials.")
        }
    }
}
