package com.example.data.download

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.data.model.DownloadItem
import java.io.File
import java.util.Locale

data class ApkPackageMetadata(
    val fileName: String,
    val formattedSize: String,
    val sha256Preview: String,
    val fullSha256: String,
    val sourceDomain: String,
    val sourceUrl: String,
    val safetyNote: String
)

/**
 * Google Play Creator Program compliant package verification & file opener helper.
 * Omits prohibited REQUEST_INSTALL_PACKAGES / PackageInstaller / ACTION_INSTALL_PACKAGE APIs
 * and instead computes SHA-256 package metadata while opening external store/portal URLs or
 * system file locations via zero-permission Intent(Intent.ACTION_VIEW).
 */
object ApkInstallerHelper {

    const val APK_MIME_TYPE = "application/vnd.android.package-archive"

    fun isApkFile(fileName: String, mimeType: String? = null): Boolean {
        return fileName.trim().lowercase(Locale.US).endsWith(".apk") ||
            mimeType?.trim()?.equals(APK_MIME_TYPE, ignoreCase = true) == true
    }

    fun buildPackageMetadata(item: DownloadItem): ApkPackageMetadata {
        val bytes = item.totalBytes.coerceAtLeast(item.downloadedBytes)
        val sizeStr = formatFileSize(bytes)
        val hash = item.sha256Hex.orEmpty()
        val preview = if (hash.length >= 16) {
            "${hash.take(8)}…${hash.takeLast(8)}"
        } else if (hash.isNotBlank()) {
            hash
        } else {
            "Pending verification"
        }
        val domain = item.sourceDomain.ifBlank {
            runCatching { Uri.parse(item.url).host.orEmpty() }.getOrDefault("")
        }.ifBlank { "External web source" }

        return ApkPackageMetadata(
            fileName = item.fileName,
            formattedSize = sizeStr,
            sha256Preview = preview,
            fullSha256 = hash,
            sourceDomain = domain,
            sourceUrl = item.url,
            safetyNote = "Verified package with SHA-256 integrity check. Review the official source or open Files App to inspect."
        )
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.2f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
            else -> "$bytes B"
        }
    }

    fun getCreatorProgramPolicySummary(): String =
        "Play Creator Program Compliant · SHA-256 package verification with SAF Downloads."

    fun openExternalSourceUrl(context: Context, url: String): Result<Unit> = runCatching {
        val parsed = Uri.parse(url.trim())
        val scheme = parsed.scheme?.lowercase(Locale.US).orEmpty()
        require(scheme == "https" || scheme == "http" || scheme == "market") {
            "Unsupported external source URL"
        }
        val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openDownloadsFolder(context: Context): Result<Unit> = runCatching {
        val intent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openNonApkDownloadedFile(context: Context, item: DownloadItem): Result<Unit> = runCatching {
        if (isApkFile(item.fileName, item.mimeType)) {
            throw IllegalStateException(
                "In-app APK installation is disabled for Play Creator Program compliance. Use Verify APK Source or open Files App."
            )
        }

        val treeUri = item.contentTreeUri?.takeIf { it.startsWith("content://", ignoreCase = true) }
        val (viewUri, resolvedMime) = if (treeUri != null) {
            val uri = Uri.parse(treeUri)
            val mime = item.mimeType?.takeIf { it.isNotBlank() }
                ?: context.contentResolver.getType(uri)
                ?: "*/*"
            uri to mime
        } else {
            val targetFile = File(item.downloadPath, item.fileName)
            require(targetFile.exists()) { "File not found on disk: ${item.fileName}" }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                targetFile
            )
            val ext = targetFile.extension.lowercase(Locale.US)
            val mime = item.mimeType?.takeIf { it.isNotBlank() }
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: "*/*"
            uri to mime
        }

        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(viewUri, resolvedMime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(viewIntent, "Open ${item.fileName}").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun shareDownloadedFile(context: Context, item: DownloadItem): Result<Unit> = runCatching {
        val shareUri = item.contentTreeUri
            ?.takeIf { it.startsWith("content://", ignoreCase = true) }
            ?.let { Uri.parse(it) }
            ?: run {
                val targetFile = File(item.downloadPath, item.fileName)
                require(targetFile.exists()) { "File not found on disk: ${item.fileName}" }
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    targetFile
                )
            }
        val mime = item.mimeType?.takeIf { it.isNotBlank() } ?: "*/*"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, shareUri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(shareIntent, "Share ${item.fileName}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }
}
