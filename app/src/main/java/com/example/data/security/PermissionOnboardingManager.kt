package com.example.data.security

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import java.util.Locale

data class PermissionStatusSnapshot(
    val hasNetwork: Boolean,
    val notificationGranted: Boolean,
    val notificationRequired: Boolean,
    val cameraGranted: Boolean,
    val audioGranted: Boolean,
    val locationGranted: Boolean,
    val isDefaultBrowser: Boolean
)

/**
 * Centralizes Android 6.0 (API 23) to Android 16+ runtime permission checks,
 * network connectivity pre-checks, NotificationChannel alerts, and Default Browser
 * RoleManager / Settings intents cleanly without deprecated broad storage permissions
 * or prohibited package install permissions.
 */
object PermissionOnboardingManager {

    const val DOWNLOAD_CHANNEL_ID = "silent_browser_downloads"
    const val SECURITY_CHANNEL_ID = "silent_browser_security"

    fun isNotificationPermissionRequired(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    }

    fun hasNotificationPermission(context: Context): Boolean {
        if (!isNotificationPermissionRequired()) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCameraPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasAudioPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasLocationPermission(context: Context): Boolean {
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return coarse || fine
    }

    fun hasNetworkConnectivity(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        return runCatching {
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    fun isDefaultBrowser(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                return runCatching { roleManager.isRoleHeld(RoleManager.ROLE_BROWSER) }.getOrDefault(false)
            }
        }
        val browseIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://browser.silentbot.online"))
        val resolved = context.packageManager.resolveActivity(browseIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    fun canUseBrowserRolePrompt(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val roleManager = context.getSystemService(RoleManager::class.java) ?: return false
        return runCatching { roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER) }.getOrDefault(false)
    }

    fun createRequestDefaultBrowserIntent(context: Context): Intent {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
            }
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        }
    }

    fun snapshot(context: Context): PermissionStatusSnapshot {
        return PermissionStatusSnapshot(
            hasNetwork = hasNetworkConnectivity(context),
            notificationGranted = hasNotificationPermission(context),
            notificationRequired = isNotificationPermissionRequired(),
            cameraGranted = hasCameraPermission(context),
            audioGranted = hasAudioPermission(context),
            locationGranted = hasLocationPermission(context),
            isDefaultBrowser = isDefaultBrowser(context)
        )
    }

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val downloads = NotificationChannel(
            DOWNLOAD_CHANNEL_ID,
            "Downloads & File Transfers",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Shows progress and completion status for downloaded files."
        }
        val security = NotificationChannel(
            SECURITY_CHANNEL_ID,
            "Security & Privacy Alerts",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Security notices, Panic Wipe status, and sync conflict alerts."
        }
        nm.createNotificationChannel(downloads)
        nm.createNotificationChannel(security)
    }

    fun buildProgressNotification(
        context: Context,
        fileName: String,
        progressPercent: Int,
        speedKbps: Double,
        isPaused: Boolean
    ): android.app.Notification {
        ensureNotificationChannels(context)
        val statusText = when {
            isPaused -> "Paused at $progressPercent%"
            progressPercent > 0 && speedKbps > 0 -> String.format(Locale.US, "%d%% • %.0f KB/s", progressPercent, speedKbps)
            progressPercent > 0 -> "$progressPercent% downloaded"
            else -> "Downloading..."
        }
        return NotificationCompat.Builder(context, DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(fileName)
            .setContentText(statusText)
            .setProgress(100, progressPercent.coerceIn(0, 100), progressPercent <= 0 && !isPaused)
            .setOngoing(!isPaused)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun notifyDownloadProgress(
        context: Context,
        downloadId: String,
        fileName: String,
        progressPercent: Int,
        speedKbps: Double,
        isPaused: Boolean = false
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            val notification = buildProgressNotification(context, fileName, progressPercent, speedKbps, isPaused)
            NotificationManagerCompat.from(context).notify(downloadId.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime before notification post
        }
    }

    fun notifyDownloadComplete(context: Context, fileName: String, sha256Preview: String? = null) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            ensureNotificationChannels(context)
            val isApk = fileName.endsWith(".apk", ignoreCase = true)
            val title = if (isApk) "APK package downloaded & verified" else "Download completed"
            val body = if (!sha256Preview.isNullOrBlank()) "$fileName • SHA-256: $sha256Preview" else fileName
            val notification = NotificationCompat.Builder(context, DOWNLOAD_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(fileName.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked at runtime before notification post
        }
    }
}
