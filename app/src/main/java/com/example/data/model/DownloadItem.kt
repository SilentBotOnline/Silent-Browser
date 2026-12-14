package com.example.data.model

import java.util.Locale
import java.util.UUID

enum class DownloadStatus {
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    CANCELLED,
    FAILED
}

enum class DownloadCategory(val label: String) {
    ALL("All"),
    VIDEOS("Videos"),
    APKS("Apps (APK)"),
    FILES("Audio & Files")
}

data class DownloadItem(
    val id: String = UUID.randomUUID().toString(),
    val fileName: String,
    val url: String,
    val downloadPath: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val status: DownloadStatus = DownloadStatus.DOWNLOADING,
    val speedKbps: Double = 0.0,
    val timestamp: Long = System.currentTimeMillis(),
    val mimeType: String? = null,
    val sha256Hex: String? = null,
    val errorMessage: String? = null,
    val sourceDomain: String = "",
    val refererUrl: String = "",
    val userAgent: String? = null,
    val cookieHeader: String? = null,
    val contentTreeUri: String? = null,
    val formatTag: String = ""
) {
    val progress: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val progressPercent: Int
        get() = (progress * 100).toInt()

    val isApkPackage: Boolean
        get() = fileName.endsWith(".apk", ignoreCase = true) ||
            mimeType.equals("application/vnd.android.package-archive", ignoreCase = true)

    val isVideoMedia: Boolean
        get() {
            val lowerName = fileName.lowercase(Locale.US)
            val lowerMime = mimeType?.lowercase(Locale.US).orEmpty()
            return lowerMime.startsWith("video/") ||
                lowerMime.contains("mpegurl") ||
                lowerName.endsWith(".mp4") ||
                lowerName.endsWith(".webm") ||
                lowerName.endsWith(".m3u8") ||
                lowerName.endsWith(".mkv") ||
                lowerName.endsWith(".mov")
        }

    val isAudioMedia: Boolean
        get() {
            val lowerName = fileName.lowercase(Locale.US)
            val lowerMime = mimeType?.lowercase(Locale.US).orEmpty()
            return lowerMime.startsWith("audio/") ||
                lowerName.endsWith(".m4a") ||
                lowerName.endsWith(".mp3") ||
                lowerName.endsWith(".aac") ||
                lowerName.endsWith(".ogg") ||
                lowerName.endsWith(".opus")
        }

    val resolvedFormatBadge: String
        get() {
            if (formatTag.isNotBlank()) return formatTag
            val ext = fileName.substringAfterLast('.', "").uppercase(Locale.US)
            return when {
                isApkPackage -> "APK"
                isAudioMedia -> "${ext.ifBlank { "M4A" }} Audio"
                isVideoMedia -> ext.ifBlank { "MP4" }
                ext.isNotBlank() -> ext
                else -> "FILE"
            }
        }

    val category: DownloadCategory
        get() = when {
            isApkPackage -> DownloadCategory.APKS
            isVideoMedia -> DownloadCategory.VIDEOS
            else -> DownloadCategory.FILES
        }
}
