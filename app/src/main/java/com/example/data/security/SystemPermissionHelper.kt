package com.example.data.security

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

data class SystemPermissionState(
    val isDefaultBrowser: Boolean = false,
    val areNotificationsEnabled: Boolean = false,
    val cameraGranted: Boolean = false,
    val audioGranted: Boolean = false,
    val locationGranted: Boolean = false,
    val hasBiometricOrDeviceCredential: Boolean = false,
    val androidApiLevel: Int = Build.VERSION.SDK_INT
)

object SystemPermissionHelper {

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
            createAppDetailsSettingsIntent(context)
        }
    }

    fun areNotificationsEnabled(context: Context): Boolean {
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun createNotificationSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            createAppDetailsSettingsIntent(context)
        }
    }

    fun createAppDetailsSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
        }
    }

    fun getSnapshot(context: Context): SystemPermissionState {
        val cam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val audio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val loc = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val bioAvailable = runCatching {
            BiometricVaultAuthenticator.checkAvailability(context) == BiometricAvailability.AVAILABLE
        }.getOrDefault(false)
        return SystemPermissionState(
            isDefaultBrowser = isDefaultBrowser(context),
            areNotificationsEnabled = areNotificationsEnabled(context),
            cameraGranted = cam,
            audioGranted = audio,
            locationGranted = loc,
            hasBiometricOrDeviceCredential = bioAvailable,
            androidApiLevel = Build.VERSION.SDK_INT
        )
    }
}
