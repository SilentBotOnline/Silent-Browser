# ProGuard / R8 Rules for Silent Browser Production Release

# Preserve line numbers, annotations, signatures, and JavascriptInterface attributes
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*,JavascriptInterface
-renamesourcefileattribute SourceFile

# Preserve BuildConfig metadata fields
-keep class com.aistudio.silentbrowser.xkpztv.BuildConfig { *; }

# Preserve Kotlin Metadata and Reflection for Moshi / Coroutines
-keep class kotlin.Metadata { *; }
-keep class kotlin.reflect.** { *; }

# Preserve all Data Models (bookmarks, history, tab state, tracker rules, passwords, search engines)
-keep class com.example.data.model.** { *; }
-keepclassmembers class com.example.data.model.** { *; }
-keep class com.example.data.privacy.** { *; }
-keepclassmembers class com.example.data.privacy.** { *; }
-keep class com.example.model.** { *; }
-keepclassmembers class com.example.model.** { *; }
-keep class com.example.rotation.** { *; }
-keepclassmembers class com.example.rotation.** { *; }

# Preserve Room Database Entities, DAOs, and TypeConverters
-keep class androidx.room.** { *; }
-keep class com.example.data.local.** { *; }
-keepclassmembers class com.example.data.local.** { *; }
-dontwarn androidx.room.paging.**

# Preserve kotlinx.serialization / Gson / Moshi Data Models and Adapters
-keepclassmembers class * {
    @com.squareup.moshi.Json *;
    @com.squareup.moshi.JsonClass *;
}
-keep class com.squareup.moshi.** { *; }
-keepattributes *Annotation*
-keepclassmembers class * {
    @kotlinx.serialization.Serializable *;
    @kotlinx.serialization.SerialName *;
}
-keep class kotlinx.serialization.** { *; }
-dontwarn kotlinx.serialization.**
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName *;
}
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**

# Preserve ViewModel Classes, Constructors, and UI States
-keep class com.example.ui.viewmodel.** { *; }
-keepclassmembers class com.example.ui.viewmodel.** { *; }
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keepclassmembers class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}

# Preserve Jetpack Compose Runtime and UI Reflection
-keep class androidx.compose.runtime.** { *; }
-dontwarn androidx.compose.**

# Preserve Security, Biometric, Network, and Cryptographic Handlers
-keep class com.example.data.security.** { *; }
-keepclassmembers class com.example.data.security.** { *; }
-keep class com.example.data.network.** { *; }
-keepclassmembers class com.example.data.network.** { *; }

# Preserve WebView JavaScript Interfaces, Download/Media Sniffer, Extensions, and AndroidX WebKit/Work
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.example.data.download.** { *; }
-keepclassmembers class com.example.data.download.** { *; }
-keep class com.example.data.extension.** { *; }
-keepclassmembers class com.example.data.extension.** { *; }
-keepclassmembers class * extends android.webkit.WebViewClient { *; }
-keepclassmembers class * extends android.webkit.WebChromeClient { *; }
-keep class androidx.webkit.** { *; }
-keepclassmembers class androidx.webkit.** { *; }
-keep class androidx.work.** { *; }
-keep class androidx.documentfile.** { *; }
-dontwarn androidx.webkit.**
-dontwarn androidx.work.**

# Preserve Kotlin Coroutines and Flow internals
-keep class kotlinx.coroutines.** { *; }
-keepclassmembers class kotlinx.coroutines.** { *; }
-dontwarn kotlinx.coroutines.**
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}

# QR Sync: Preserve ZXing, ML Kit Barcode Scanning, and CameraX
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
-keep class com.google.mlkit.vision.barcode.** { *; }
-keep class com.google.mlkit.vision.common.** { *; }
-dontwarn com.google.mlkit.**
-keep class androidx.camera.** { *; }
-dontwarn androidx.camera.**

# OkHttp / Okio / Conscrypt / Annotation R8 Compatibility
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn org.slf4j.**
-dontwarn com.google.errorprone.**
-dontwarn java.lang.invoke.**

# Strip verbose Log.d and Log.v debug logging in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}
