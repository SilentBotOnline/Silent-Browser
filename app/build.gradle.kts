signingConfigs {
    create("release") {
        storeFile = file(
            System.getenv("ANDROID_KEYSTORE_PATH") ?: "release.keystore"
        )
        storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD") ?: ""
        keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: ""
        keyPassword = System.getenv("ANDROID_KEY_PASSWORD") ?: ""
    }
}

buildTypes {
    getByName("release") {
        signingConfig = signingConfigs.getByName("release")
        isMinifyEnabled = true
    }
}
