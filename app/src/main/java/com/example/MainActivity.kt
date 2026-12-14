package com.example

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.fragment.app.FragmentActivity
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.aistudio.silentbrowser.xkpztv.BuildConfig
import com.example.data.security.PanicSensorDetector
import kotlinx.coroutines.launch
import com.example.ui.components.AccountAuthModal
import com.example.ui.components.PermissionGateDialog
import com.example.ui.components.SyncConflictDialog
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AccountScreen
import com.example.ui.screens.BookmarksHistoryScreen
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DevOpsScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.ExtensionsScreen
import com.example.ui.screens.LegalScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PasswordVaultScreen
import com.example.ui.screens.PrivacyDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TabsOverviewScreen
import com.example.ui.screens.WorkspaceHubScreen
import com.example.model.SpoofProfileCatalog
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.BrowserThemeMode
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.SilentColors
import com.example.ui.theme.cyberAtmosphericBrush
import com.example.ui.theme.silentColors
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.ScreenDestination

class MainActivity : FragmentActivity(), SensorEventListener {

    private val viewModel: BrowserViewModel by viewModels()

    private val sensorManager: SensorManager? by lazy {
        applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    }
    private val proximitySensor: Sensor? by lazy {
        sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
    }
    private val accelerometerSensor: Sensor? by lazy {
        sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }
    private val panicSensorDetector: PanicSensorDetector by lazy {
        PanicSensorDetector(
            maxProximityRangeCm = proximitySensor?.maximumRange ?: 5.0f
        )
    }
    private var isPanicListenerRegistered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG) }
        viewModel.restoreWebViewStateFromBundle(savedInstanceState?.getBundle(KEY_WEBVIEW_STATE))
        applyEdgeToEdgeTheme(viewModel.selectedThemePreset.value)

        handleIntent(intent)

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                viewModel.proximityPanicEnabled.collect { enabled ->
                    if (enabled) {
                        registerPanicSensors()
                    } else {
                        unregisterPanicSensors()
                    }
                }
            }
        }

        setContent {
            val themePreset by viewModel.selectedThemePreset.collectAsState()
            val identityState by viewModel.identityState.collectAsState()

            LaunchedEffect(
                identityState.activeProfileId,
                identityState.rotationMode,
                identityState.lockRotationOnApply
            ) {
                viewModel.rotationAndSpoofController.applyOrientationToActivity(
                    activity = this@MainActivity,
                    mode = identityState.rotationMode,
                    profile = SpoofProfileCatalog.byId(identityState.activeProfileId)
                )
            }

            LaunchedEffect(themePreset) {
                applyEdgeToEdgeTheme(themePreset)
            }

            MyApplicationTheme(themePreset = themePreset) {
                val silent = MaterialTheme.silentColors
                val currentScreen by viewModel.currentScreen.collectAsState()
                val authUiState by viewModel.authUiState.collectAsState()
                val showSyncConflictDialog by viewModel.showSyncConflictDialog.collectAsState()
                val syncConflicts by viewModel.syncConflicts.collectAsState()
                val hasCompletedOnboarding by viewModel.hasCompletedOnboarding.collectAsState()
                val showOnboardingGate by viewModel.showOnboardingGate.collectAsState()

                BackHandler(
                    enabled = hasCompletedOnboarding &&
                        currentScreen != ScreenDestination.DASHBOARD &&
                        currentScreen != ScreenDestination.BROWSER
                ) {
                    viewModel.navigateTo(ScreenDestination.DASHBOARD)
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = silent.screenBackground
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(cyberAtmosphericBrush(themePreset))
                            .statusBarsPadding()
                    ) {
                        if (!hasCompletedOnboarding) {
                            OnboardingScreen(viewModel = viewModel)
                        } else {
                            Crossfade(targetState = currentScreen, label = "screen_transition") { screen ->
                                when (screen) {
                                    ScreenDestination.BROWSER -> BrowserScreen(viewModel)
                                    ScreenDestination.DASHBOARD -> DashboardScreen(viewModel)
                                    ScreenDestination.PRIVACY_DASHBOARD -> PrivacyDashboardScreen(viewModel)
                                    ScreenDestination.TABS_OVERVIEW -> TabsOverviewScreen(viewModel)
                                    ScreenDestination.DEVOPS_CENTER -> DevOpsScreen(viewModel)
                                    ScreenDestination.BOOKMARKS_HISTORY -> BookmarksHistoryScreen(viewModel)
                                    ScreenDestination.PASSWORD_VAULT -> PasswordVaultScreen(viewModel)
                                    ScreenDestination.DOWNLOADS -> DownloadsScreen(viewModel)
                                    ScreenDestination.SETTINGS -> SettingsScreen(viewModel)
                                    ScreenDestination.EXTENSIONS -> ExtensionsScreen(viewModel)
                                    ScreenDestination.LEGAL -> LegalScreen(viewModel)
                                    ScreenDestination.ABOUT -> AboutScreen(viewModel)
                                    ScreenDestination.ACCOUNT -> AccountScreen(viewModel)
                                    ScreenDestination.WORKSPACE_HUB -> WorkspaceHubScreen(viewModel)
                                }
                            }

                            if (authUiState.isSheetOpen) {
                                AccountAuthModal(viewModel = viewModel)
                            }

                            if (showSyncConflictDialog && syncConflicts.isNotEmpty()) {
                                SyncConflictDialog(
                                    viewModel = viewModel,
                                    onDismiss = { viewModel.dismissSyncConflictDialog() }
                                )
                            }

                            if (showOnboardingGate) {
                                PermissionGateDialog(
                                    onOpenTerms = {
                                        viewModel.dismissOnboardingGate()
                                        viewModel.navigateTo(ScreenDestination.LEGAL)
                                    },
                                    onComplete = { viewModel.completeOnboarding() },
                                    onDismiss = { viewModel.completeOnboarding() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshSystemPermissions()
        if (viewModel.proximityPanicEnabled.value) {
            registerPanicSensors()
        }
    }

    override fun onPause() {
        super.onPause()
        unregisterPanicSensors()
    }

    override fun onStop() {
        super.onStop()
        viewModel.lockVault()
    }

    override fun onDestroy() {
        unregisterPanicSensors()
        super.onDestroy()
    }

    private fun registerPanicSensors() {
        if (isPanicListenerRegistered || !viewModel.proximityPanicEnabled.value) return
        val manager = sensorManager ?: return
        if (proximitySensor == null && accelerometerSensor == null) return

        panicSensorDetector.reset()
        var registeredAny = false
        proximitySensor?.let { sensor ->
            if (manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)) {
                registeredAny = true
            }
        }
        accelerometerSensor?.let { sensor ->
            if (manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)) {
                registeredAny = true
            }
        }
        isPanicListenerRegistered = registeredAny
    }

    private fun unregisterPanicSensors() {
        if (!isPanicListenerRegistered) return
        sensorManager?.unregisterListener(this)
        panicSensorDetector.reset()
        isPanicListenerRegistered = false
    }

    @androidx.annotation.VisibleForTesting
    internal fun isPanicSensorRegistered(): Boolean = isPanicListenerRegistered

    override fun onSensorChanged(event: SensorEvent) {
        if (!viewModel.proximityPanicEnabled.value) return
        val shouldTrigger = when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val distance = event.values.firstOrNull() ?: return
                panicSensorDetector.onProximityReading(distance)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                if (event.values.size < 3) return
                panicSensorDetector.onAccelerometerReading(
                    x = event.values[0],
                    y = event.values[1],
                    z = event.values[2]
                )
            }
            else -> false
        }
        if (shouldTrigger) {
            runOnUiThread {
                viewModel.triggerPanicWipe()
                Toast.makeText(
                    this,
                    "Panic Wipe triggered: Device covered or face-down",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        viewModel.exportWebViewStateForOutState()?.let { bundle ->
            outState.putBundle(KEY_WEBVIEW_STATE, bundle)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyEdgeToEdgeTheme(viewModel.selectedThemePreset.value)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun applyEdgeToEdgeTheme(themePreset: AppThemePreset) {
        val ext = when (themePreset.mode) {
            BrowserThemeMode.BLACK -> SilentColors.BlackExtended
            BrowserThemeMode.WHITE -> SilentColors.WhiteExtended
            BrowserThemeMode.MIDNIGHT -> SilentColors.MidnightExtended
        }
        val topArgb = ext.topBarSurface.toArgb()
        val bottomArgb = ext.bottomBarSurface.toArgb()
        enableEdgeToEdge(
            statusBarStyle = if (ext.isDark) {
                SystemBarStyle.dark(topArgb)
            } else {
                SystemBarStyle.light(topArgb, topArgb)
            },
            navigationBarStyle = if (ext.isDark) {
                SystemBarStyle.dark(bottomArgb)
            } else {
                SystemBarStyle.light(bottomArgb, bottomArgb)
            }
        )
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            val url = intent.dataString
            if (!url.isNullOrBlank()) {
                viewModel.openUrl(url)
            }
        }
    }

    companion object {
        private const val KEY_WEBVIEW_STATE = "silent_webview_state"
    }
}
