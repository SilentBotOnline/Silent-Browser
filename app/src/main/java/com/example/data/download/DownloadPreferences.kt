package com.example.data.download

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
import java.io.File

data class DownloadPreferencesState(
    val downloadLocationUri: String,
    val downloadLocationLabel: String,
    val askWhereToSave: Boolean = true,
    val defaultVideoQuality: String = DownloadPreferencesStore.QUALITY_ASK,
    val smartVideoSniffer: Boolean = true,
    val wifiOnlyDownloads: Boolean = false,
    val autoHideAddressBarOnScroll: Boolean = true
) {
    val isSafTreeUri: Boolean
        get() = downloadLocationUri.startsWith("content://", ignoreCase = true)
}

object DownloadPreferencesStore {
    const val QUALITY_ASK = "Ask"
    const val QUALITY_1080P = "1080p"
    const val QUALITY_720P = "720p"
    const val QUALITY_480P = "480p"
    const val QUALITY_AUDIO_ONLY = "Audio Only"

    val DEFAULT_VIDEO_QUALITY_OPTIONS = listOf(
        QUALITY_ASK to "Ask Every Time",
        QUALITY_1080P to "1080p (Full HD)",
        QUALITY_720P to "720p (HD)",
        QUALITY_480P to "480p (SD)",
        QUALITY_AUDIO_ONLY to "Audio Only (M4A/MP3)"
    )

    private const val KEY_LOCATION_URI = "download_location"
    private const val KEY_LOCATION_LABEL = "download_location_label"
    private const val KEY_ASK_WHERE_TO_SAVE = "download_ask_where_to_save"
    private const val KEY_DEFAULT_VIDEO_QUALITY = "download_default_video_quality"
    private const val KEY_SMART_VIDEO_SNIFFER = "download_smart_video_sniffer"
    private const val KEY_WIFI_ONLY = "download_wifi_only"
    private const val KEY_AUTOHIDE_ADDRESS_BAR = "autohide_address_bar_on_scroll"

    fun normalizeVideoQuality(raw: String?): String {
        val clean = raw?.trim().orEmpty()
        return when {
            clean.equals(QUALITY_1080P, ignoreCase = true) -> QUALITY_1080P
            clean.equals(QUALITY_720P, ignoreCase = true) -> QUALITY_720P
            clean.equals(QUALITY_480P, ignoreCase = true) -> QUALITY_480P
            clean.equals(QUALITY_AUDIO_ONLY, ignoreCase = true) -> QUALITY_AUDIO_ONLY
            else -> QUALITY_ASK
        }
    }

    fun defaultDownloadDirectory(context: Context): File {
        val externalDownloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
        val base = externalDownloads ?: File(context.filesDir, "SilentDownloads")
        val target = File(base, "SilentBrowser")
        if (!target.exists()) {
            target.mkdirs()
        }
        return target
    }

    fun defaultLocationLabel(): String = "Downloads/SilentBrowser"

    fun resolveFolderLabel(context: Context, uriOrPath: String): String {
        val clean = uriOrPath.trim()
        if (clean.isBlank()) return defaultLocationLabel()
        if (clean.startsWith("content://", ignoreCase = true)) {
            return runCatching {
                val doc = DocumentFile.fromTreeUri(context, Uri.parse(clean))
                doc?.name?.takeIf { it.isNotBlank() } ?: "Custom Folder"
            }.getOrDefault("Custom Folder")
        }
        val f = File(clean)
        val parent = f.parentFile?.name
        return when {
            f.name == "SilentBrowser" -> defaultLocationLabel()
            !parent.isNullOrBlank() -> "$parent/${f.name}"
            f.name.isNotBlank() -> f.name
            else -> defaultLocationLabel()
        }
    }

    fun load(context: Context, prefs: SharedPreferences): DownloadPreferencesState {
        val defaultPath = defaultDownloadDirectory(context).absolutePath
        val storedUri = prefs.getString(KEY_LOCATION_URI, defaultPath)
            ?.takeIf { it.isNotBlank() }
            ?: defaultPath
        val storedLabel = prefs.getString(KEY_LOCATION_LABEL, null)
            ?.takeIf { it.isNotBlank() }
            ?: resolveFolderLabel(context, storedUri)

        return DownloadPreferencesState(
            downloadLocationUri = storedUri,
            downloadLocationLabel = storedLabel,
            askWhereToSave = prefs.getBoolean(KEY_ASK_WHERE_TO_SAVE, true),
            defaultVideoQuality = normalizeVideoQuality(prefs.getString(KEY_DEFAULT_VIDEO_QUALITY, QUALITY_ASK)),
            smartVideoSniffer = prefs.getBoolean(KEY_SMART_VIDEO_SNIFFER, true),
            wifiOnlyDownloads = prefs.getBoolean(KEY_WIFI_ONLY, false),
            autoHideAddressBarOnScroll = prefs.getBoolean(KEY_AUTOHIDE_ADDRESS_BAR, true)
        )
    }

    fun saveLocation(context: Context, prefs: SharedPreferences, uriOrPath: String): DownloadPreferencesState {
        val clean = uriOrPath.trim()
        if (clean.startsWith("content://", ignoreCase = true)) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    Uri.parse(clean),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        } else {
            runCatching { File(clean).mkdirs() }
        }
        val label = resolveFolderLabel(context, clean)
        prefs.edit()
            .putString(KEY_LOCATION_URI, clean)
            .putString(KEY_LOCATION_LABEL, label)
            .apply()
        return load(context, prefs)
    }

    fun resetLocationToDefault(context: Context, prefs: SharedPreferences): DownloadPreferencesState {
        val defaultPath = defaultDownloadDirectory(context).absolutePath
        prefs.edit()
            .putString(KEY_LOCATION_URI, defaultPath)
            .putString(KEY_LOCATION_LABEL, defaultLocationLabel())
            .apply()
        return load(context, prefs)
    }

    fun saveAskWhereToSave(context: Context, prefs: SharedPreferences, ask: Boolean): DownloadPreferencesState {
        prefs.edit().putBoolean(KEY_ASK_WHERE_TO_SAVE, ask).apply()
        return load(context, prefs)
    }

    fun saveDefaultVideoQuality(context: Context, prefs: SharedPreferences, quality: String): DownloadPreferencesState {
        val normalized = normalizeVideoQuality(quality)
        prefs.edit().putString(KEY_DEFAULT_VIDEO_QUALITY, normalized).apply()
        return load(context, prefs)
    }

    fun saveSmartVideoSniffer(context: Context, prefs: SharedPreferences, enabled: Boolean): DownloadPreferencesState {
        prefs.edit().putBoolean(KEY_SMART_VIDEO_SNIFFER, enabled).apply()
        return load(context, prefs)
    }

    fun saveWifiOnly(context: Context, prefs: SharedPreferences, wifiOnly: Boolean): DownloadPreferencesState {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, wifiOnly).apply()
        return load(context, prefs)
    }

    fun saveAutoHideAddressBar(context: Context, prefs: SharedPreferences, autoHide: Boolean): DownloadPreferencesState {
        prefs.edit().putBoolean(KEY_AUTOHIDE_ADDRESS_BAR, autoHide).apply()
        return load(context, prefs)
    }
}
