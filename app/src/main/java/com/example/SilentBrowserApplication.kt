package com.example

import android.app.Application
import android.content.Context
import android.os.StrictMode
import android.util.Log
import com.aistudio.silentbrowser.xkpztv.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Global Application entry point that initializes a loop-safe UncaughtExceptionHandler
 * and non-fatal StrictMode diagnostics in debug builds so crashes are safely recorded
 * without entering restart loops.
 */
class SilentBrowserApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectNetwork()
                    .penaltyLog()
                    .build()
            )
            StrictMode.setVmPolicy(
                StrictMode.VmPolicy.Builder()
                    .detectLeakedClosableObjects()
                    .detectActivityLeaks()
                    .penaltyLog()
                    .build()
            )
        }
        installCrashGuard(this)
        sanitizeCorruptWebViewVariationsSeed(this)
    }

    companion object {
        private const val TAG = "SilentCrashGuard"
        private const val PREFS_NAME = "silent_crash_guard_prefs"
        private const val KEY_LAST_CRASH_MS = "last_crash_timestamp_ms"
        private const val CRASH_COOLDOWN_MS = 15_000L
        private const val CRASH_LOG_FILE = "crash_diagnostics.log"

        @Volatile
        private var installed = false

        fun installCrashGuard(context: Context) {
            if (installed) return
            synchronized(this) {
                if (installed) return
                val appContext = context.applicationContext
                val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
                Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                    runCatching {
                        recordCrashReport(appContext, thread, throwable)
                    }
                    defaultHandler?.uncaughtException(thread, throwable)
                }
                installed = true
            }
        }

        internal fun recordCrashReport(
            context: Context,
            thread: Thread,
            throwable: Throwable
        ): Boolean {
            val now = System.currentTimeMillis()
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastCrash = prefs.getLong(KEY_LAST_CRASH_MS, 0L)
            if (now - lastCrash < CRASH_COOLDOWN_MS) {
                Log.e(TAG, "Crash within cooldown window; bypassing repeated crash log write.", throwable)
                return false
            }
            prefs.edit().putLong(KEY_LAST_CRASH_MS, now).apply()

            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val timestamp = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSZ", Locale.US).format(Date(now))
            val entry = buildString {
                append("=== Silent Browser Crash Report [").append(timestamp).append("] ===\n")
                append("Thread: ").append(thread.name).append('\n')
                append("Version: ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")\n")
                append(sw.toString()).append('\n')
            }
            Log.e(TAG, entry)
            val logFile = File(context.filesDir, CRASH_LOG_FILE)
            if (logFile.exists() && logFile.length() > 128 * 1024L) {
                logFile.writeText(entry)
            } else {
                logFile.appendText(entry)
            }
            return true
        }

        fun readLastCrashReport(context: Context): String? {
            val file = File(context.filesDir, CRASH_LOG_FILE)
            return if (file.exists()) file.readText().takeIf { it.isNotBlank() } else null
        }

        fun clearCrashReports(context: Context) {
            runCatching {
                File(context.filesDir, CRASH_LOG_FILE).delete()
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
            }
        }

        internal fun sanitizeCorruptWebViewVariationsSeed(context: Context) {
            runCatching {
                val dataDirPath = context.applicationInfo?.dataDir ?: return
                val webviewDir = File(dataDirPath, "app_webview")
                if (!webviewDir.exists() || !webviewDir.isDirectory) return
                listOf("variations_seed", "variations_seed_new").forEach { seedName ->
                    val seedFile = File(webviewDir, seedName)
                    if (seedFile.isFile && seedFile.length() == 0L) {
                        seedFile.delete()
                    }
                }
            }
        }
    }
}
