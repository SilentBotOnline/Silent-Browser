package com.example.data.download

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import androidx.documentfile.provider.DocumentFile
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.model.DownloadCategory
import com.example.data.model.DownloadItem
import com.example.data.network.ProxyRoutingManager
import com.example.data.security.PermissionOnboardingManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class PendingDownloadRequest(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val suggestedFileName: String,
    val mimeType: String? = null,
    val contentLength: Long = 0L,
    val sourceDomain: String = "",
    val refererUrl: String = "",
    val userAgent: String? = null,
    val cookieHeader: String? = null,
    val detectedResolution: String = "",
    val qualityOptions: List<VideoQualityOption> = emptyList(),
    val selectedQualityTier: VideoQualityTier? = null,
    val category: DownloadCategory = DownloadManagerEngine.classifyDownloadCategory(suggestedFileName, mimeType)
)

data class DownloadSnackbarEvent(
    val id: String = UUID.randomUUID().toString(),
    val downloadId: String,
    val fileName: String,
    val message: String
)

object DownloadManagerEngine {

    private val SAFE_NAME_REGEX = Regex("[^A-Za-z0-9._-]")
    private val filenameReservations = mutableMapOf<String, MutableMap<String, String>>()

    /**
     * Reserve a destination name for one download. The reservation is process
     * local and synchronized, while the existence check also protects files
     * left by an earlier app run. Transfers themselves use a per-download
     * staging directory, so duplicate names never share a .part file.
     */
    @Synchronized
    fun reserveFileName(directory: File, requestedName: String, downloadId: String): String {
        val cleanName = sanitizeFileName(requestedName)
        val directoryKey = runCatching { directory.canonicalPath }.getOrDefault(directory.absolutePath)
        val reservations = filenameReservations.getOrPut(directoryKey) { mutableMapOf() }
        var candidate = cleanName
        var suffix = 1
        while (true) {
            val owner = reservations[candidate]
            if (!File(directory, candidate).exists() && (owner == null || owner == downloadId)) {
                reservations[candidate] = downloadId
                return candidate
            }
            candidate = addCollisionSuffix(cleanName, suffix++)
        }
    }

    @Synchronized
    fun releaseFileName(directory: File, fileName: String, downloadId: String) {
        val directoryKey = runCatching { directory.canonicalPath }.getOrDefault(directory.absolutePath)
        val reservations = filenameReservations[directoryKey] ?: return
        if (reservations[fileName] == downloadId) {
            reservations.remove(fileName)
        }
        if (reservations.isEmpty()) filenameReservations.remove(directoryKey)
    }

    fun downloadStagingDirectory(directory: File, downloadId: String): File {
        val cleanId = downloadId.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "download" }
        return File(File(directory, ".silent-browser-downloads"), cleanId)
    }

    private fun addCollisionSuffix(fileName: String, suffix: Int): String {
        val extensionIndex = fileName.lastIndexOf('.')
        return if (extensionIndex > 0 && extensionIndex < fileName.lastIndex) {
            "${fileName.substring(0, extensionIndex)} ($suffix)${fileName.substring(extensionIndex)}"
        } else {
            "$fileName ($suffix)"
        }
    }

    fun sanitizeFileName(raw: String, fallbackMime: String? = null): String {
        var clean = raw.trim()
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBefore('?')
            .replace(SAFE_NAME_REGEX, "_")
            .trim('_')
        if (clean.isBlank()) {
            clean = "download_${System.currentTimeMillis()}"
        }
        val lowerMime = fallbackMime?.trim()?.lowercase(Locale.US).orEmpty()
        if (lowerMime == ApkInstallerHelper.APK_MIME_TYPE && !clean.lowercase(Locale.US).endsWith(".apk")) {
            clean = if (clean.endsWith(".bin", ignoreCase = true) || clean.endsWith(".zip", ignoreCase = true)) {
                clean.substringBeforeLast('.') + ".apk"
            } else {
                "$clean.apk"
            }
        } else if (!clean.contains('.') && lowerMime.isNotBlank()) {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(lowerMime)
            if (!ext.isNullOrBlank()) {
                clean = "$clean.$ext"
            }
        }
        return clean
    }

    fun resolveDownloadFileName(
        url: String,
        contentDisposition: String? = null,
        mimeType: String? = null
    ): String {
        // Check RFC 5987 filename*=UTF-8''...
        val disp = contentDisposition.orEmpty()
        val rfc5987Match = Regex("filename\\*\\s*=\\s*(?:UTF-8''|utf-8'')([^;]+)").find(disp)
        if (rfc5987Match != null) {
            val decoded = runCatching { URLDecoder.decode(rfc5987Match.groupValues[1].trim('"', ' '), "UTF-8") }
                .getOrDefault(rfc5987Match.groupValues[1])
            if (decoded.isNotBlank()) {
                return sanitizeFileName(decoded, mimeType)
            }
        }
        val quotedMatch = Regex("filename\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE).find(disp)
        if (quotedMatch != null && quotedMatch.groupValues[1].isNotBlank()) {
            return sanitizeFileName(quotedMatch.groupValues[1], mimeType)
        }
        val guessed = runCatching { URLUtil.guessFileName(url, contentDisposition, mimeType) }.getOrNull()
        val base = guessed?.takeIf { it.isNotBlank() }
            ?: url.substringBefore('?').substringBefore('#').substringAfterLast('/')
        return sanitizeFileName(base, mimeType)
    }

    fun classifyDownloadCategory(fileName: String, mimeType: String? = null): DownloadCategory {
        val lowerName = fileName.lowercase(Locale.US)
        val lowerMime = mimeType?.lowercase(Locale.US).orEmpty()
        return when {
            lowerName.endsWith(".apk") || lowerMime == ApkInstallerHelper.APK_MIME_TYPE -> DownloadCategory.APKS
            lowerMime.startsWith("video/") ||
                lowerMime.contains("mpegurl") ||
                lowerName.endsWith(".mp4") ||
                lowerName.endsWith(".webm") ||
                lowerName.endsWith(".m3u8") ||
                lowerName.endsWith(".mkv") ||
                lowerName.endsWith(".mov") -> DownloadCategory.VIDEOS
            else -> DownloadCategory.FILES
        }
    }

    fun extractSourceDomain(url: String): String {
        return runCatching { Uri.parse(url).host.orEmpty() }.getOrDefault("")
            .removePrefix("www.")
    }

    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        return runCatching {
            val net = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(net) ?: return@runCatching false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        }.getOrDefault(true)
    }

    fun copyFileToSafTree(
        context: Context,
        localFile: File,
        treeUriString: String,
        mimeType: String?,
        fileName: String
    ): String? {
        if (!treeUriString.startsWith("content://", ignoreCase = true)) return null
        return runCatching {
            val treeUri = Uri.parse(treeUriString)
            val rootDoc = DocumentFile.fromTreeUri(context, treeUri) ?: return@runCatching null
            rootDoc.findFile(fileName)?.delete()
            val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
            val docFile = rootDoc.createFile(resolvedMime, fileName) ?: return@runCatching null
            context.contentResolver.openOutputStream(docFile.uri)?.use { out ->
                localFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            }
            docFile.uri.toString()
        }.getOrNull()
    }

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { fis ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = fis.read(buf)
                if (read == -1) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun scheduleWorkManagerBackupSync(
        context: Context,
        item: DownloadItem,
        wifiOnly: Boolean
    ) {
        runCatching {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val inputData = Data.Builder()
                .putString(SilentDownloadWorker.KEY_DOWNLOAD_ID, item.id)
                .putString(SilentDownloadWorker.KEY_FILE_NAME, item.fileName)
                .build()
            val req = OneTimeWorkRequestBuilder<SilentDownloadWorker>()
                .setConstraints(constraints)
                .setInputData(inputData)
                .build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                "silent_dl_fg_${item.id}",
                ExistingWorkPolicy.KEEP,
                req
            )
        }
    }
}

class SilentDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val fileName = inputData.getString(KEY_FILE_NAME) ?: "Downloading file"
        val dlId = inputData.getString(KEY_DOWNLOAD_ID) ?: "silent_dl"
        val notif = PermissionOnboardingManager.buildProgressNotification(
            context = applicationContext,
            fileName = fileName,
            progressPercent = 0,
            speedKbps = 0.0,
            isPaused = false
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                dlId.hashCode(),
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(dlId.hashCode(), notif)
        }
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        Result.success()
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
        const val KEY_FILE_NAME = "file_name"
        const val KEY_URL = "url"

        suspend fun streamHttpDownload(
            item: DownloadItem,
            localDestDir: File,
            existingBytes: Long,
            resumeFromPartial: Boolean,
            onHeadersResolved: (resolvedTotalBytes: Long, resolvedMime: String?) -> Unit,
            onProgress: (downloadedBytes: Long, totalBytes: Long, speedKbps: Double) -> Unit
        ): Pair<File, String> = withContext(Dispatchers.IO) {
            localDestDir.mkdirs()
            val safeName = DownloadManagerEngine.sanitizeFileName(item.fileName, item.mimeType)
            val finalFile = File(localDestDir, safeName)
            val partFile = File(localDestDir, "$safeName.part")
            if (!resumeFromPartial && partFile.exists()) {
                partFile.delete()
            }

            val client = ProxyRoutingManager.getClient(connectTimeoutSec = 20, readTimeoutSec = 45)
            val reqBuilder = Request.Builder().url(item.url)
            if (!item.userAgent.isNullOrBlank()) {
                reqBuilder.header("User-Agent", item.userAgent)
            }
            if (item.refererUrl.isNotBlank()) {
                reqBuilder.header("Referer", item.refererUrl)
            }
            if (!item.cookieHeader.isNullOrBlank()) {
                reqBuilder.header("Cookie", item.cookieHeader)
            }
            if (existingBytes > 0L) {
                reqBuilder.header("Range", "bytes=$existingBytes-")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful && response.code != 206) {
                    throw IllegalStateException("HTTP ${response.code}: ${response.message}")
                }
                val body = response.body ?: throw IllegalStateException("Empty response body")
                val isPartialContent = response.code == 206 && existingBytes > 0L
                val offset = if (isPartialContent) existingBytes else 0L
                if (!isPartialContent && partFile.exists()) {
                    partFile.delete()
                }
                val contentLength = body.contentLength()
                val resolvedTotal = when {
                    contentLength > 0L -> offset + contentLength
                    item.totalBytes > 0L -> item.totalBytes
                    else -> 0L
                }
                val resolvedMime = item.mimeType ?: response.header("Content-Type")?.substringBefore(";")
                onHeadersResolved(resolvedTotal, resolvedMime)

                var totalDownloaded = offset
                var lastUiUpdateMs = System.currentTimeMillis()
                var bytesSinceTick = 0L

                body.byteStream().use { input ->
                    FileOutputStream(partFile, isPartialContent).use { out ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            kotlin.coroutines.coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            totalDownloaded += read
                            bytesSinceTick += read

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastUiUpdateMs
                            if (elapsed >= 250L) {
                                val kbps = (bytesSinceTick / 1024.0) / (elapsed / 1000.0).coerceAtLeast(0.05)
                                onProgress(totalDownloaded, maxOf(resolvedTotal, totalDownloaded), kbps)
                                lastUiUpdateMs = now
                                bytesSinceTick = 0L
                            }
                        }
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }
                val sha256Hex = DownloadManagerEngine.computeSha256Hex(finalFile)
                finalFile to sha256Hex
            }
        }
    }
}
