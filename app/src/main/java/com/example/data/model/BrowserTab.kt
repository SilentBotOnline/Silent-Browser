package com.example.data.model

import com.example.model.TabDeviceMode
import java.util.UUID

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "New Tab",
    val url: String = "",
    val searchEngine: SearchEngine = SearchEngine.SILENT,
    val routedEngine: SearchEngine? = null,
    val isIncognito: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val lastAccessedAt: Long = System.currentTimeMillis(),
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val blockedTrackersCount: Int = 0,
    val engineMode: EngineMode = EngineMode.MULTI_ENGINE,
    val lastQuery: String = "",
    val requestDesktopSite: Boolean = false,
    val isReaderMode: Boolean = false,
    val isHome: Boolean = false,
    val profileId: String = "default",
    val profileName: String = "Primary Isolated Identity",
    val deviceMode: TabDeviceMode = TabDeviceMode.MOBILE_ANDROID
)

