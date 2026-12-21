package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.SpoofProfileId
import com.example.ui.theme.AppThemePreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.IOException

private val Context.silentBrowserPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "silent_browser_settings"
)

data class StoredAppearanceAndPanicSettings(
    val themePreset: AppThemePreset,
    val proximityPanicEnabled: Boolean,
    val biometricEnabled: Boolean = true,
    val onboardingCompleted: Boolean = false,
    val identityProfile: SpoofProfileId = SpoofProfileId.DEFAULT_ANDROID,
    val blockPopupsEnabled: Boolean = true,
    val newsFeedEnabled: Boolean = false,
    val newsFeedUpdatedAt: Long = 0L,
    val newsPromptDismissed: Boolean = false,
    val newsFeedRefreshMinutes: Int = 5,
    val startupBehavior: String = "home",
    val showHomePanicWipe: Boolean = false,
    val showHomeHistory: Boolean = false,
    val showSecondaryToolbar: Boolean = false
)

object BrowserPreferencesDataStore {
    val THEME_PRESET_KEY = stringPreferencesKey("theme_preset")
    val PROXIMITY_PANIC_KEY = booleanPreferencesKey("proximity_panic_enabled")
    val BIOMETRIC_ENABLED_KEY = booleanPreferencesKey("biometric_enabled")
    val ONBOARDING_COMPLETED_KEY = booleanPreferencesKey("onboarding_completed")
    val HAS_COMPLETED_ONBOARDING_KEY = booleanPreferencesKey("has_completed_onboarding")
    val IDENTITY_PROFILE_KEY = stringPreferencesKey("identity_profile")
    val BLOCK_POPUPS_KEY = booleanPreferencesKey("block_popups_enabled")
    val NEWS_FEED_ENABLED_KEY = booleanPreferencesKey("news_feed_enabled")
    val NEWS_FEED_UPDATED_AT_KEY = longPreferencesKey("news_feed_updated_at")
    val NEWS_PROMPT_DISMISSED_KEY = booleanPreferencesKey("news_prompt_dismissed")
    val NEWS_FEED_REFRESH_MINUTES_KEY = intPreferencesKey("news_feed_refresh_minutes")
    val STARTUP_BEHAVIOR_KEY = stringPreferencesKey("startup_behavior")
    val SHOW_HOME_PANIC_WIPE_KEY = booleanPreferencesKey("show_home_panic_wipe")
    val SHOW_HOME_HISTORY_KEY = booleanPreferencesKey("show_home_history")
    val SHOW_SECONDARY_TOOLBAR_KEY = booleanPreferencesKey("show_secondary_toolbar_enabled")

    private val ALLOWED_REFRESH_MINUTES = setOf(0, 5, 15, 30, 60)
    private val ALLOWED_STARTUP_BEHAVIORS = setOf("home", "restore_home", "incognito")

    fun normalizeRefreshMinutes(minutes: Int): Int {
        return if (minutes in ALLOWED_REFRESH_MINUTES) minutes else 5
    }

    fun normalizeStartupBehavior(behavior: String?): String {
        val clean = behavior?.trim()?.lowercase().orEmpty()
        return if (clean in ALLOWED_STARTUP_BEHAVIORS) clean else "home"
    }

    fun resolveThemePreset(id: String?): AppThemePreset {
        return when (id?.trim()?.lowercase()) {
            AppThemePreset.WHITE.id, "light" -> AppThemePreset.WHITE
            AppThemePreset.BLACK.id, "dark", "amoled" -> AppThemePreset.BLACK
            AppThemePreset.MIDNIGHT.id, "cyber_midnight" -> AppThemePreset.MIDNIGHT
            AppThemePreset.OBSIDIAN_MINT.id -> AppThemePreset.OBSIDIAN_MINT
            AppThemePreset.QUANTUM_VIOLET.id -> AppThemePreset.QUANTUM_VIOLET
            else -> AppThemePreset.WHITE
        }
    }

    suspend fun seedFromLegacyPrefsIfNeeded(
        context: Context,
        legacyPrefs: SharedPreferences,
        identityPrefs: SharedPreferences? = null
    ) {
        val legacyThemeId = legacyPrefs.getString("theme_preset", AppThemePreset.WHITE.id)
        val legacyPanicEnabled = legacyPrefs.getBoolean("proximity_panic_enabled", false)
        val legacyBiometricEnabled = legacyPrefs.getBoolean("biometric_enabled", true)
        val legacyOnboardingCompleted =
            legacyPrefs.getBoolean("has_completed_onboarding", false) ||
                legacyPrefs.getBoolean("onboarding_completed", false)
        val legacyBlockPopups = legacyPrefs.getBoolean("block_popups_enabled", true)
        val legacyNewsFeedEnabled = legacyPrefs.getBoolean("news_feed_enabled", false)
        val legacyNewsFeedUpdatedAt = legacyPrefs.getLong("news_feed_updated_at", 0L)
        val legacyNewsPromptDismissed = legacyPrefs.getBoolean("news_prompt_dismissed", false)
        val legacyNewsRefreshMinutes = normalizeRefreshMinutes(
            legacyPrefs.getInt("news_feed_refresh_minutes", 5)
        )
        val legacyStartupBehavior = normalizeStartupBehavior(
            legacyPrefs.getString("startup_behavior", "home")
        )
        val legacyShowHomePanicWipe = legacyPrefs.getBoolean("show_home_panic_wipe", false)
        val legacyShowHomeHistory = legacyPrefs.getBoolean("show_home_history", false)
        val legacyShowSecondaryToolbar = legacyPrefs.getBoolean("show_secondary_toolbar_enabled", false)
        val legacyIdentityKey = identityPrefs?.getString("active_profile_id", null)
            ?.takeIf { it.isNotBlank() }
            ?: SpoofProfileId.DEFAULT_ANDROID.storageKey
        withContext(Dispatchers.IO) {
            context.applicationContext.silentBrowserPreferencesDataStore.edit { prefs ->
            if (THEME_PRESET_KEY !in prefs) {
                prefs[THEME_PRESET_KEY] = resolveThemePreset(legacyThemeId).id
            }
            if (PROXIMITY_PANIC_KEY !in prefs) {
                prefs[PROXIMITY_PANIC_KEY] = legacyPanicEnabled
            }
            if (BIOMETRIC_ENABLED_KEY !in prefs) {
                prefs[BIOMETRIC_ENABLED_KEY] = legacyBiometricEnabled
            }
            if (HAS_COMPLETED_ONBOARDING_KEY !in prefs) {
                prefs[HAS_COMPLETED_ONBOARDING_KEY] = legacyOnboardingCompleted
            }
            if (ONBOARDING_COMPLETED_KEY !in prefs) {
                prefs[ONBOARDING_COMPLETED_KEY] = legacyOnboardingCompleted
            }
            if (IDENTITY_PROFILE_KEY !in prefs) {
                prefs[IDENTITY_PROFILE_KEY] = SpoofProfileId.fromKey(legacyIdentityKey).storageKey
            }
            if (BLOCK_POPUPS_KEY !in prefs) {
                prefs[BLOCK_POPUPS_KEY] = legacyBlockPopups
            }
            if (NEWS_FEED_ENABLED_KEY !in prefs) {
                prefs[NEWS_FEED_ENABLED_KEY] = legacyNewsFeedEnabled
            }
            if (NEWS_FEED_UPDATED_AT_KEY !in prefs) {
                prefs[NEWS_FEED_UPDATED_AT_KEY] = legacyNewsFeedUpdatedAt
            }
            if (NEWS_PROMPT_DISMISSED_KEY !in prefs) {
                prefs[NEWS_PROMPT_DISMISSED_KEY] = legacyNewsPromptDismissed
            }
            if (NEWS_FEED_REFRESH_MINUTES_KEY !in prefs) {
                prefs[NEWS_FEED_REFRESH_MINUTES_KEY] = legacyNewsRefreshMinutes
            }
            if (STARTUP_BEHAVIOR_KEY !in prefs) {
                prefs[STARTUP_BEHAVIOR_KEY] = legacyStartupBehavior
            }
            if (SHOW_HOME_PANIC_WIPE_KEY !in prefs) {
                prefs[SHOW_HOME_PANIC_WIPE_KEY] = legacyShowHomePanicWipe
            }
            if (SHOW_HOME_HISTORY_KEY !in prefs) {
                prefs[SHOW_HOME_HISTORY_KEY] = legacyShowHomeHistory
            }
            if (SHOW_SECONDARY_TOOLBAR_KEY !in prefs) {
                prefs[SHOW_SECONDARY_TOOLBAR_KEY] = legacyShowSecondaryToolbar
            }
            }
        }
    }

    fun observeSettings(
        context: Context,
        defaultTheme: AppThemePreset = AppThemePreset.WHITE,
        defaultProximityPanic: Boolean = false,
        defaultBiometricEnabled: Boolean = true,
        defaultOnboardingCompleted: Boolean = false,
        defaultIdentityProfile: SpoofProfileId = SpoofProfileId.DEFAULT_ANDROID,
        defaultBlockPopups: Boolean = true,
        defaultNewsFeedEnabled: Boolean = false,
        defaultNewsFeedUpdatedAt: Long = 0L,
        defaultNewsPromptDismissed: Boolean = false,
        defaultNewsFeedRefreshMinutes: Int = 5,
        defaultStartupBehavior: String = "home",
        defaultShowHomePanicWipe: Boolean = false,
        defaultShowHomeHistory: Boolean = false,
        defaultShowSecondaryToolbar: Boolean = false
    ): Flow<StoredAppearanceAndPanicSettings> {
        return context.applicationContext.silentBrowserPreferencesDataStore.data
            .catch { exception ->
                if (exception is IOException) {
                    emit(emptyPreferences())
                } else {
                    throw exception
                }
            }
            .map { prefs ->
                val theme = prefs[THEME_PRESET_KEY]?.let(::resolveThemePreset) ?: defaultTheme
                val panic = prefs[PROXIMITY_PANIC_KEY] ?: defaultProximityPanic
                val biometric = prefs[BIOMETRIC_ENABLED_KEY] ?: defaultBiometricEnabled
                val onboardingDone = prefs[HAS_COMPLETED_ONBOARDING_KEY]
                    ?: prefs[ONBOARDING_COMPLETED_KEY]
                    ?: defaultOnboardingCompleted
                val identityProfile = prefs[IDENTITY_PROFILE_KEY]?.let { SpoofProfileId.fromKey(it) }
                    ?: defaultIdentityProfile
                val blockPopups = prefs[BLOCK_POPUPS_KEY] ?: defaultBlockPopups
                val newsFeedEnabled = prefs[NEWS_FEED_ENABLED_KEY] ?: defaultNewsFeedEnabled
                val newsFeedUpdatedAt = prefs[NEWS_FEED_UPDATED_AT_KEY] ?: defaultNewsFeedUpdatedAt
                val newsPromptDismissed = prefs[NEWS_PROMPT_DISMISSED_KEY] ?: defaultNewsPromptDismissed
                val newsRefreshMinutes = normalizeRefreshMinutes(
                    prefs[NEWS_FEED_REFRESH_MINUTES_KEY] ?: defaultNewsFeedRefreshMinutes
                )
                val startupBehavior = normalizeStartupBehavior(
                    prefs[STARTUP_BEHAVIOR_KEY] ?: defaultStartupBehavior
                )
                val showHomePanicWipe = prefs[SHOW_HOME_PANIC_WIPE_KEY] ?: defaultShowHomePanicWipe
                val showHomeHistory = prefs[SHOW_HOME_HISTORY_KEY] ?: defaultShowHomeHistory
                val showSecondaryToolbar = prefs[SHOW_SECONDARY_TOOLBAR_KEY] ?: defaultShowSecondaryToolbar
                StoredAppearanceAndPanicSettings(
                    themePreset = theme,
                    proximityPanicEnabled = panic,
                    biometricEnabled = biometric,
                    onboardingCompleted = onboardingDone,
                    identityProfile = identityProfile,
                    blockPopupsEnabled = blockPopups,
                    newsFeedEnabled = newsFeedEnabled,
                    newsFeedUpdatedAt = newsFeedUpdatedAt,
                    newsPromptDismissed = newsPromptDismissed,
                    newsFeedRefreshMinutes = newsRefreshMinutes,
                    startupBehavior = startupBehavior,
                    showHomePanicWipe = showHomePanicWipe,
                    showHomeHistory = showHomeHistory,
                    showSecondaryToolbar = showSecondaryToolbar
                )
            }
    }

    private suspend fun editPrefs(
        context: Context,
        transform: (androidx.datastore.preferences.core.MutablePreferences) -> Unit
    ) {
        withContext(Dispatchers.IO) {
            context.applicationContext.silentBrowserPreferencesDataStore.edit(transform)
        }
    }

    suspend fun saveThemePreset(context: Context, preset: AppThemePreset) {
        editPrefs(context) { prefs ->
            prefs[THEME_PRESET_KEY] = preset.id
        }
    }

    suspend fun saveProximityPanicEnabled(context: Context, enabled: Boolean) {
        editPrefs(context) { prefs ->
            prefs[PROXIMITY_PANIC_KEY] = enabled
        }
    }

    suspend fun saveBiometricEnabled(context: Context, enabled: Boolean) {
        editPrefs(context) { prefs ->
            prefs[BIOMETRIC_ENABLED_KEY] = enabled
        }
    }

    suspend fun saveOnboardingCompleted(context: Context, completed: Boolean) {
        editPrefs(context) { prefs ->
            prefs[HAS_COMPLETED_ONBOARDING_KEY] = completed
            prefs[ONBOARDING_COMPLETED_KEY] = completed
        }
    }

    suspend fun saveIdentityProfile(context: Context, profileId: SpoofProfileId) {
        editPrefs(context) { prefs ->
            prefs[IDENTITY_PROFILE_KEY] = profileId.storageKey
        }
    }

    suspend fun saveBlockPopupsEnabled(context: Context, enabled: Boolean) {
        editPrefs(context) { prefs ->
            prefs[BLOCK_POPUPS_KEY] = enabled
        }
    }

    suspend fun saveNewsFeedPermission(context: Context, enabled: Boolean, updatedAtMs: Long) {
        editPrefs(context) { prefs ->
            prefs[NEWS_FEED_ENABLED_KEY] = enabled
            prefs[NEWS_FEED_UPDATED_AT_KEY] = updatedAtMs
        }
    }

    suspend fun saveNewsPromptDismissed(context: Context, dismissed: Boolean) {
        editPrefs(context) { prefs ->
            prefs[NEWS_PROMPT_DISMISSED_KEY] = dismissed
        }
    }

    suspend fun saveNewsFeedRefreshMinutes(context: Context, minutes: Int) {
        editPrefs(context) { prefs ->
            prefs[NEWS_FEED_REFRESH_MINUTES_KEY] = normalizeRefreshMinutes(minutes)
        }
    }

    suspend fun saveStartupBehavior(context: Context, behavior: String) {
        editPrefs(context) { prefs ->
            prefs[STARTUP_BEHAVIOR_KEY] = normalizeStartupBehavior(behavior)
        }
    }

    suspend fun saveShowHomePanicWipe(context: Context, show: Boolean) {
        editPrefs(context) { prefs ->
            prefs[SHOW_HOME_PANIC_WIPE_KEY] = show
        }
    }

    suspend fun saveShowHomeHistory(context: Context, show: Boolean) {
        editPrefs(context) { prefs ->
            prefs[SHOW_HOME_HISTORY_KEY] = show
        }
    }

    suspend fun saveShowSecondaryToolbar(context: Context, show: Boolean) {
        editPrefs(context) { prefs ->
            prefs[SHOW_SECONDARY_TOOLBAR_KEY] = show
        }
    }
}
