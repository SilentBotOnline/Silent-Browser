package com.example.rotation

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.webkit.WebView
import com.example.model.BrowserIdentityState
import com.example.model.RotationMode
import com.example.model.SpoofProfileCatalog
import com.example.model.SpoofProfileConfig
import com.example.model.SpoofProfileId
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RotationAndSpoofController(private val context: Context) {
    private val prefs = context.getSharedPreferences("silent_browser_identity_prefs", Context.MODE_PRIVATE)
    private val persistentDir: File = File(
        context.getExternalFilesDir(null) ?: context.filesDir,
        "silent_browser_state"
    ).apply { if (!exists()) mkdirs() }

    private val _state = MutableStateFlow(loadInitialState())
    val state: StateFlow<BrowserIdentityState> = _state.asStateFlow()

    private fun loadInitialState(): BrowserIdentityState {
        val savedProfile = SpoofProfileId.fromKey(prefs.getString("active_profile_id", SpoofProfileId.DEFAULT_ANDROID.storageKey))
        val savedRotation = RotationMode.entries.firstOrNull {
            it.storageKey == prefs.getString("rotation_mode", RotationMode.SENSOR_AUTO.storageKey)
        } ?: RotationMode.SENSOR_AUTO
        val lockOnApply = prefs.getBoolean("lock_rotation_on_apply", false)
        val savedCustomUa = prefs.getString("custom_user_agent", SpoofProfileCatalog.DEFAULT_CUSTOM_USER_AGENT)
            ?.takeIf { it.isNotBlank() }
            ?: SpoofProfileCatalog.DEFAULT_CUSTOM_USER_AGENT

        return BrowserIdentityState(
            activeProfileId = savedProfile,
            rotationMode = savedRotation,
            lockRotationOnApply = lockOnApply,
            storagePath = persistentDir.absolutePath,
            customUserAgent = savedCustomUa
        )
    }

    fun currentProfile(): SpoofProfileConfig {
        val base = SpoofProfileCatalog.byId(_state.value.activeProfileId)
        return if (base.id == SpoofProfileId.CUSTOM) {
            base.copy(
                userAgent = _state.value.customUserAgent.ifBlank { SpoofProfileCatalog.DEFAULT_CUSTOM_USER_AGENT }
            )
        } else {
            base
        }
    }

    fun syncPersistedProfile(profileId: SpoofProfileId) {
        if (_state.value.activeProfileId == profileId) return
        prefs.edit().putString("active_profile_id", profileId.storageKey).apply()
        _state.value = _state.value.copy(activeProfileId = profileId)
    }

    fun selectSpoofProfile(profileId: SpoofProfileId, activity: Activity? = null, webView: WebView? = null) {
        prefs.edit().putString("active_profile_id", profileId.storageKey).apply()

        val updated = _state.value.copy(activeProfileId = profileId)
        _state.value = updated
        val config = currentProfile()

        webView?.let { applyUserAgentToWebView(it, config) }
        if (_state.value.lockRotationOnApply && activity != null) {
            applyOrientationToActivity(activity, updated.rotationMode, config)
        }
    }

    fun setCustomUserAgent(rawUserAgent: String, activity: Activity? = null, webView: WebView? = null) {
        val cleanUa = rawUserAgent.trim().ifBlank { SpoofProfileCatalog.DEFAULT_CUSTOM_USER_AGENT }
        prefs.edit()
            .putString("custom_user_agent", cleanUa)
            .putString("active_profile_id", SpoofProfileId.CUSTOM.storageKey)
            .apply()
        val updated = _state.value.copy(
            activeProfileId = SpoofProfileId.CUSTOM,
            customUserAgent = cleanUa
        )
        _state.value = updated
        val config = currentProfile()
        webView?.let { applyUserAgentToWebView(it, config) }
        if (updated.lockRotationOnApply && activity != null) {
            applyOrientationToActivity(activity, updated.rotationMode, config)
        }
    }

    fun setRotationMode(mode: RotationMode, activity: Activity? = null) {
        prefs.edit().putString("rotation_mode", mode.storageKey).apply()
        val updated = _state.value.copy(rotationMode = mode)
        _state.value = updated
        activity?.let { applyOrientationToActivity(it, mode, currentProfile()) }
    }

    fun setLockRotationOnApply(enabled: Boolean, activity: Activity? = null) {
        prefs.edit().putBoolean("lock_rotation_on_apply", enabled).apply()
        val updated = _state.value.copy(lockRotationOnApply = enabled)
        _state.value = updated
        if (enabled && activity != null) {
            applyOrientationToActivity(activity, updated.rotationMode, currentProfile())
        } else if (!enabled && activity != null && updated.rotationMode == RotationMode.FOLLOW_PROFILE) {
            applyOrientationToActivity(activity, RotationMode.SENSOR_AUTO, currentProfile())
        }
    }

    fun syncProfileFromTitle(title: String, activity: Activity? = null, webView: WebView? = null) {
        val profileId = SpoofProfileId.fromTitle(title)
        if (_state.value.activeProfileId != profileId) {
            selectSpoofProfile(profileId, activity, webView)
        }
    }

    fun applyUserAgentToWebView(
        webView: WebView,
        config: SpoofProfileConfig = currentProfile(),
        reload: Boolean = true
    ) {
        webView.settings.apply {
            if (userAgentString != config.userAgent) {
                userAgentString = config.userAgent
            }
        }
        if (reload) {
            webView.reload()
        }
    }

    fun applyOrientationToActivity(
        activity: Activity,
        mode: RotationMode = _state.value.rotationMode,
        profile: SpoofProfileConfig = currentProfile()
    ) {
        val effectiveMode = if (mode == RotationMode.FOLLOW_PROFILE) {
            if (_state.value.lockRotationOnApply) profile.preferredRotation else RotationMode.SENSOR_AUTO
        } else {
            mode
        }
        val targetOrientation = when (effectiveMode) {
            RotationMode.PORTRAIT_LOCK -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            RotationMode.LANDSCAPE_LOCK -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            RotationMode.SENSOR_AUTO, RotationMode.FOLLOW_PROFILE -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (activity.requestedOrientation != targetOrientation) {
            activity.requestedOrientation = targetOrientation
        }
    }
}
