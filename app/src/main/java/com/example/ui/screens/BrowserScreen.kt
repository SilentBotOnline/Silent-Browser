package com.example.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneIphone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.filled.Movie
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.QrCode2
import com.example.data.download.ApkInstallerHelper
import com.example.data.download.MediaSnifferBridge
import com.example.data.model.DownloadStatus
import com.example.data.privacy.PrivacyEngine
import com.example.data.security.QrSyncManager
import com.example.model.SpoofProfileId
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.BrowserWebView
import com.example.ui.components.CommandHubModal
import com.example.ui.components.DetectedVideosSheet
import com.example.ui.components.DownloadConfirmationBottomSheet
import com.example.ui.components.Omnibox
import com.example.ui.components.QrSyncDialog
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.silentColors
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.ScreenDestination

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val silent = MaterialTheme.silentColors
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val tabs by viewModel.tabs.collectAsState()
    val currentActiveTabId by viewModel.activeTabId.collectAsState()
    val isBrowsing by viewModel.isBrowsing.collectAsState()
    val themePreset by viewModel.selectedThemePreset.collectAsState()
    val identityState by viewModel.identityState.collectAsState()
    val adblockEnabled by viewModel.adblockEnabled.collectAsState()
    val fingerprintEnabled by viewModel.fingerprintShieldEnabled.collectAsState()
    val javascriptEnabled by viewModel.javascriptEnabled.collectAsState()
    val doNotTrackEnabled by viewModel.doNotTrackEnabled.collectAsState()
    val httpsEverywhereEnabled by viewModel.httpsEverywhereEnabled.collectAsState()
    val thirdPartyCookiesBlocked by viewModel.thirdPartyCookiesBlocked.collectAsState()
    val antiScamEnabled by viewModel.antiScamProtectionEnabled.collectAsState()
    val showCommandHubModal by viewModel.showCommandHubModal.collectAsState()
    val activeSearchEngine by viewModel.activeSearchEngine.collectAsState()
    val searchSuggestions by viewModel.searchSuggestions.collectAsState()
    val isFetchingSuggestions by viewModel.isFetchingSuggestions.collectAsState()
    val cleanStealthMode by viewModel.cleanStealthMode.collectAsState()
    val currentAutofillCandidate by viewModel.currentAutofillCandidate.collectAsState()
    val showAutofillPrompt by viewModel.showAutofillPrompt.collectAsState()
    val autofillEnabled by viewModel.autofillEnabled.collectAsState()
    val allowedHttpHosts by viewModel.allowedHttpHosts.collectAsState()
    val blockPopupsEnabled by viewModel.blockPopupsEnabled.collectAsState()
    val showSecondaryToolbar by viewModel.showSecondaryToolbar.collectAsState()
    val totalBlockedTrackers by viewModel.totalBlockedTrackers.collectAsState()
    val safariReaderFontSize by viewModel.safariReaderFontSize.collectAsState()
    val safariReaderTheme by viewModel.safariReaderTheme.collectAsState()
    val downloadPrefs by viewModel.downloadPrefs.collectAsState()
    val pendingDownloadRequest by viewModel.pendingDownloadRequest.collectAsState()
    val downloadSnackbarEvent by viewModel.downloadSnackbarEvent.collectAsState()
    val detectedMediaByTab by viewModel.detectedMediaByTab.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val showQrSyncModal by viewModel.showQrSyncModal.collectAsState()
    val qrSyncSession by viewModel.qrSyncSession.collectAsState()
    val isGeneratingQrSync by viewModel.isGeneratingQrSync.collectAsState()
    val qrSyncIncludeBookmarks by viewModel.qrSyncIncludeBookmarks.collectAsState()
    val qrSyncIncludeSettings by viewModel.qrSyncIncludeSettings.collectAsState()
    val qrSyncIncludeTabs by viewModel.qrSyncIncludeTabs.collectAsState()
    val qrSyncError by viewModel.qrSyncError.collectAsState()
    val qrSyncImportPreview by viewModel.qrSyncImportPreview.collectAsState()
    val isDecryptingQrSync by viewModel.isDecryptingQrSync.collectAsState()
    val qrSyncImportStatus by viewModel.qrSyncImportStatus.collectAsState()
    val syncableTabsCount = remember(tabs) { QrSyncManager.filterSyncableTabs(tabs).size }
    val tabRecoverySnackbar by viewModel.tabRecoverySnackbar.collectAsState()
    val isSafariMode = identityState.activeProfileId == SpoofProfileId.IPHONE_SAFARI
    val activeTab = remember(tabs, currentActiveTabId) {
        tabs.find { it.id == currentActiveTabId } ?: tabs.firstOrNull()
    }
    val activeTabId = activeTab?.id ?: "default_tab"
    val detectedStreams = detectedMediaByTab[activeTabId].orEmpty()
    val activeDownloadsCount = remember(downloads) {
        downloads.count { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.PAUSED }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showMenuSheet by remember { mutableStateOf(false) }
    var showDetectedVideosSheet by remember { mutableStateOf(false) }
    var isTopChromeCondensed by remember(activeTabId, isBrowsing, isSafariMode) { mutableStateOf(false) }
    var showSafariPageSettingsSheet by remember { mutableStateOf(false) }
    var showSafariAddressDialog by remember { mutableStateOf(false) }
    var safariAddressDraft by remember(activeTabId, activeTab?.url) {
        mutableStateOf(
            activeTab?.url?.takeIf { it.isNotBlank() && it != "about:blank" } ?: ""
        )
    }

    LaunchedEffect(downloadPrefs.autoHideAddressBarOnScroll) {
        if (!downloadPrefs.autoHideAddressBarOnScroll) {
            isTopChromeCondensed = false
        }
    }

    LaunchedEffect(downloadSnackbarEvent?.id) {
        if (downloadSnackbarEvent != null) {
            kotlinx.coroutines.delay(5000L)
            viewModel.dismissDownloadSnackbar()
        }
    }

    LaunchedEffect(tabRecoverySnackbar) {
        if (tabRecoverySnackbar != null) {
            kotlinx.coroutines.delay(4000L)
            viewModel.dismissTabRecoverySnackbar()
        }
    }

    DisposableEffect(activeTabId) {
        onDispose {
            viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
        }
    }

    // Intercept hardware/system back button cleanly: dismiss modals -> WebView history -> Start Dashboard
    BackHandler(enabled = true) {
        when {
            showSafariAddressDialog -> showSafariAddressDialog = false
            showSafariPageSettingsSheet -> showSafariPageSettingsSheet = false
            showDetectedVideosSheet -> showDetectedVideosSheet = false
            showMenuSheet -> showMenuSheet = false
            showQrSyncModal -> viewModel.closeQrSyncModal()
            showCommandHubModal -> viewModel.closeCommandHub()
            pendingDownloadRequest != null -> viewModel.dismissPendingDownload()
            activeTab?.canGoBack == true -> runCatching { webViewRef?.goBack() }
            else -> {
                viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                viewModel.navigateTo(ScreenDestination.DASHBOARD)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(silent.screenBackground)
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(silent.screenBackground)
    ) {
        // Scroll-aware Top Chrome (Single 48dp Omnibox by default; optional Secondary Toolbar when enabled)
        AnimatedVisibility(
            visible = !isTopChromeCondensed || !isBrowsing || isSafariMode || showMenuSheet,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Omnibox(
                    activeTab = activeTab,
                    openTabsCount = tabs.size,
                    currentSearchEngine = activeTab?.searchEngine ?: activeSearchEngine,
                    suggestions = searchSuggestions,
                    isFetchingSuggestions = isFetchingSuggestions,
                    isIncognito = activeTab?.isIncognito == true,
                    cleanStealthMode = cleanStealthMode,
                    onToggleIncognito = { viewModel.toggleActiveTabIncognito() },
                    onSearchEngineSelected = { viewModel.setSearchEngine(it) },
                    onUrlSubmit = { url ->
                        val sameUrl = url.trim().equals(activeTab?.url?.trim(), ignoreCase = true)
                        viewModel.openUrl(url)
                        if (sameUrl) {
                            webViewRef?.reload()
                        }
                    },
                    onSearchWithEngine = { query, engine ->
                        viewModel.openUrl(query, engine)
                    },
                    onQueryChanged = { viewModel.onSearchInputChanged(it) },
                    onClearSuggestions = { viewModel.clearSuggestions() },
                    onReload = { webViewRef?.reload() },
                    onStopLoading = {
                        webViewRef?.stopLoading()
                        viewModel.updateActiveTabProgress(100, false)
                    },
                    onOpenDashboard = {
                        viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                        viewModel.navigateTo(ScreenDestination.DASHBOARD)
                    },
                    onOpenTabsOverview = {
                        viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                        viewModel.navigateTo(ScreenDestination.TABS_OVERVIEW)
                    },
                    onOpenMenu = { showMenuSheet = true },
                    doNotTrackEnabled = doNotTrackEnabled,
                    adblockEnabled = adblockEnabled,
                    blockedCount = totalBlockedTrackers,
                    onToggleAdblock = { viewModel.toggleAdblock(!adblockEnabled) },
                    onOpenPrivacyDashboard = {
                        viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                        viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD)
                    }
                )

                // Active Browser Action Bar (hidden by default unless showSecondaryToolbar is enabled)
                if (!isSafariMode && showSecondaryToolbar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(silent.topBarSurface)
                .border(width = 0.5.dp, color = silent.barDivider)
                .padding(horizontal = 6.dp, vertical = if (isLandscape) 0.dp else 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { webViewRef?.goBack() },
                    enabled = activeTab?.canGoBack == true,
                    modifier = Modifier.size(48.dp).testTag("browser_bar_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = if (activeTab?.canGoBack == true) silent.accentInfo else silent.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = { webViewRef?.goForward() },
                    enabled = activeTab?.canGoForward == true,
                    modifier = Modifier.size(48.dp).testTag("browser_bar_forward_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Forward",
                        tint = if (activeTab?.canGoForward == true) silent.accentInfo else silent.textMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = {
                        val url = activeTab?.url ?: ""
                        val title = activeTab?.title ?: ""
                        if (url.isNotBlank() && url != "about:blank") {
                            viewModel.toggleBookmark(url, title)
                            Toast.makeText(context, "Bookmark saved/updated", Toast.LENGTH_SHORT).show()
                        } else {
                            viewModel.navigateTo(ScreenDestination.BOOKMARKS_HISTORY)
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("browser_bar_bookmark_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = "Bookmark Current Page",
                        tint = silent.accentSuccess,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                // Tap for Privacy Dashboard; Long-Press triggers instant Panic Wipe
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .heightIn(min = 48.dp)
                        .combinedClickable(
                            onClick = { viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD) },
                            onLongClick = {
                                viewModel.panicPurge()
                                Toast.makeText(context, "Session cleared", Toast.LENGTH_SHORT).show()
                            }
                        )
                        .padding(horizontal = 8.dp)
                        .testTag("browser_panic_long_press"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = buildString {
                            append(if (antiScamEnabled) "Protected" else "Standard")
                            if (doNotTrackEnabled) append(" · DNT")
                        },
                        color = if (antiScamEnabled) silent.accentSuccess else silent.textMuted,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                IconButton(
                    onClick = { viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD) },
                    modifier = Modifier.size(48.dp).testTag("browser_bar_privacy_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PrivacyTip,
                        contentDescription = "Privacy Dashboard",
                        tint = silent.accentSuccess,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.openCommandHub() },
                    modifier = Modifier.size(48.dp).testTag("browser_bar_command_hub_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Apps,
                        contentDescription = "Open Command Hub",
                        tint = silent.accentInfo,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = { viewModel.navigateTo(ScreenDestination.SETTINGS) },
                    modifier = Modifier.size(48.dp).testTag("browser_bar_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Browser Settings",
                        tint = silent.textPrimary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
        }
            }
        }
        if (isTopChromeCondensed && isBrowsing && !isSafariMode && !showMenuSheet) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .background(silent.topBarSurface.copy(alpha = 0.92f))
                    .clickable { isTopChromeCondensed = false }
                    .testTag("omnibox_reveal_bar"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(silent.textMuted.copy(alpha = 0.5f))
                )
            }
        }

        // Loading Progress Bar
        if (activeTab?.isLoading == true) {
            LinearProgressIndicator(
                progress = { (activeTab.progress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = silent.accentSuccess,
                trackColor = silent.barDivider
            )
        } else {
            Spacer(modifier = Modifier.height(2.dp))
        }

        // Interactive Credentials Autofill Banner
        AnimatedVisibility(visible = autofillEnabled && showAutofillPrompt && currentAutofillCandidate != null) {
            currentAutofillCandidate?.let { candidate ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(silent.cardBackground)
                        .border(1.dp, silent.chipSelectedBorder)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.VpnKey,
                            contentDescription = "Autofill",
                            tint = silent.accentInfo,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Fill saved login for ${candidate.domain}?",
                                color = silent.textPrimary,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Account: ${candidate.username}",
                                color = silent.accentSuccess,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = {
                                val script = viewModel.getAutofillInjectionScript(candidate)
                                webViewRef?.evaluateJavascript(script, null)
                                viewModel.dismissAutofillPrompt()
                                Toast.makeText(context, "Login credentials filled", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = silent.primaryButtonBackground,
                                contentColor = silent.primaryButtonContent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = "Fill",
                                color = silent.primaryButtonContent,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        IconButton(
                            onClick = { viewModel.dismissAutofillPrompt() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss",
                                tint = silent.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Isolated Tab rendering keyed strictly to activeTabId
        val pullThresholdPx = with(LocalDensity.current) { 84.dp.toPx() }
        val edgeSwipeZonePx = with(LocalDensity.current) { 44.dp.toPx() }
        val edgeSwipeTriggerPx = with(LocalDensity.current) { 72.dp.toPx() }
        var pullOffsetPx by remember(activeTabId) { mutableStateOf(0f) }

        androidx.compose.runtime.key(activeTabId) {
            val activeUrl = activeTab?.url ?: ""
            if (activeUrl.isBlank()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(silent.screenBackground)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 640.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = if (activeTab?.isIncognito == true) "Private Tab" else "Silent Browser",
                            color = silent.textPrimary,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (activeTab?.isIncognito == true) "Browsing history and cookies will not be saved." else "Enter URL or search query in the Omnibox above",
                            color = silent.textSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            com.example.data.model.SearchEngine.values().forEach { engine ->
                                val isSelected = engine == (activeTab?.searchEngine ?: activeSearchEngine)
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) silent.chipSelectedBackground else silent.chipDefaultBackground)
                                        .border(1.dp, if (isSelected) silent.chipSelectedBorder else silent.chipDefaultBorder, CircleShape)
                                        .clickable {
                                            viewModel.switchSearchEngineForActiveTab(engine)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(engine.iconLetter, fontSize = 12.sp)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = engine.displayName,
                                            color = if (isSelected) silent.chipSelectedContent else silent.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(silent.screenBackground)
                        .then(if (isBrowsing && !isSafariMode) Modifier.navigationBarsPadding() else Modifier)
                        .pointerInput(activeTabId, pullThresholdPx, edgeSwipeZonePx, edgeSwipeTriggerPx) {
                            awaitPointerEventScope {
                                var trackingPull = false
                                var startX = 0f
                                var startY = 0f
                                var lastX = 0f
                                var lastY = 0f
                                var totalPull = 0f
                                var trackingEdgeSwipe = false
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Final)
                                    val change = event.changes.firstOrNull()
                                    if (change == null) {
                                        trackingPull = false
                                        trackingEdgeSwipe = false
                                        pullOffsetPx = 0f
                                        continue
                                    }
                                    if (change.pressed && !trackingPull && !trackingEdgeSwipe) {
                                        startX = change.position.x
                                        startY = change.position.y
                                        lastX = startX
                                        lastY = startY
                                        if (startX <= edgeSwipeZonePx || startX >= size.width - edgeSwipeZonePx) {
                                            trackingEdgeSwipe = true
                                        }
                                        if ((webViewRef?.scrollY ?: 0) <= 0 && activeTab?.isLoading != true) {
                                            trackingPull = true
                                            totalPull = 0f
                                        }
                                    } else if (change.pressed) {
                                        lastX = change.position.x
                                        lastY = change.position.y
                                        if (trackingPull) {
                                            if ((webViewRef?.scrollY ?: 0) > 0) {
                                                trackingPull = false
                                                pullOffsetPx = 0f
                                            } else {
                                                val dy = change.position.y - startY
                                                totalPull = if (dy > 0f) dy.coerceAtMost(pullThresholdPx * 1.4f) else 0f
                                                pullOffsetPx = if (totalPull > 24f) totalPull else 0f
                                            }
                                        }
                                    } else {
                                        if (trackingPull && totalPull >= pullThresholdPx) {
                                            webViewRef?.reload()
                                        }
                                        if (trackingEdgeSwipe) {
                                            val dx = lastX - startX
                                            val dy = kotlin.math.abs(lastY - startY)
                                            if (kotlin.math.abs(dx) > edgeSwipeTriggerPx && kotlin.math.abs(dx) > dy * 1.5f) {
                                                if (dx > 0f && startX <= edgeSwipeZonePx && activeTab?.canGoBack == true) {
                                                    webViewRef?.goBack()
                                                } else if (dx < 0f && startX >= size.width - edgeSwipeZonePx && activeTab?.canGoForward == true) {
                                                    webViewRef?.goForward()
                                                }
                                            }
                                        }
                                        trackingPull = false
                                        trackingEdgeSwipe = false
                                        totalPull = 0f
                                        pullOffsetPx = 0f
                                    }
                                }
                            }
                        }
                ) {
                    val effectiveUserAgent = remember(
                        identityState.activeProfileId,
                        identityState.customUserAgent,
                        activeTab?.requestDesktopSite,
                        activeTab?.deviceMode,
                        activeTab?.profileId
                    ) {
                        viewModel.getUserAgentString(activeTab)
                    }

                    val profileShim = remember(
                        activeTab?.id,
                        activeTab?.profileId,
                        activeTab?.deviceMode
                    ) {
                        viewModel.getFingerprintShimForTab(activeTab)
                    }

                    BrowserWebView(
                        url = activeUrl,
                        tabId = activeTabId,
                        isIncognito = activeTab?.isIncognito == true,
                        javascriptEnabled = javascriptEnabled,
                        adblockEnabled = adblockEnabled,
                        fingerprintEnabled = fingerprintEnabled,
                        doNotTrackEnabled = doNotTrackEnabled,
                        httpsEverywhereEnabled = httpsEverywhereEnabled,
                        thirdPartyCookiesBlocked = thirdPartyCookiesBlocked,
                        antiScamEnabled = antiScamEnabled,
                        extensionScripts = viewModel.getInjectedExtensionScripts(),
                        userAgent = effectiveUserAgent,
                        isIphoneSafariProfile = isSafariMode || activeTab?.deviceMode == com.example.model.TabDeviceMode.MOBILE_IOS,
                        requestDesktopSite = activeTab?.requestDesktopSite == true || activeTab?.deviceMode?.isMobile == false,
                        profileFingerprintShim = profileShim,
                        deviceModeKey = activeTab?.deviceMode?.storageKey ?: "",
                        blockPopupsEnabled = blockPopupsEnabled,
                        isReaderMode = activeTab?.isReaderMode == true,
                        readerFontSize = safariReaderFontSize,
                        readerTheme = safariReaderTheme,
                        onProgressChanged = { progress, isLoading ->
                            viewModel.updateActiveTabProgress(progress, isLoading)
                        },
                        onPageFinished = { url, title, canGoBack, canGoForward ->
                            viewModel.updateActiveTabDetails(url, title, canGoBack, canGoForward)
                            viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                        },
                        onOpenNewTab = { targetUrl ->
                            viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                            viewModel.createNewTab(initialUrl = targetUrl)
                        },
                        onOpenPrivateTab = { targetUrl ->
                            viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                            viewModel.createNewTab(initialUrl = targetUrl, isIncognito = true)
                        },
                        allowedHttpHosts = allowedHttpHosts,
                        onAllowHttpHost = { host ->
                            viewModel.allowHttpHost(host)
                        },
                        onSearchFallback = { failedUrl ->
                            viewModel.openUrl(failedUrl)
                        },
                        onBlockedTracker = { blockedUrl ->
                            viewModel.recordBlockedRequest(blockedUrl)
                        },
                        onBlockedThreat = { threatUrl ->
                            viewModel.incrementScamBotBlockedCount(threatUrl)
                        },
                        onDownloadRequested = { url, ua, contentDisposition, mimetype, contentLength ->
                            viewModel.requestWebDownload(
                                url = url,
                                userAgent = ua,
                                contentDisposition = contentDisposition,
                                mimeType = mimetype,
                                contentLength = contentLength,
                                refererUrl = activeTab?.url.orEmpty()
                            )
                        },
                        onDownloadWithContext = { url, ua, disp, mime, len, ref, cookies ->
                            viewModel.requestWebDownload(
                                url = url,
                                userAgent = ua,
                                contentDisposition = disp,
                                mimeType = mime,
                                contentLength = len,
                                refererUrl = ref,
                                cookieHeader = cookies
                            )
                        },
                        onBlobDownloadReady = { fn, mime, b64, src ->
                            viewModel.handleBlobOrDataDownload(fn, mime, b64, src)
                        },
                        smartVideoSnifferEnabled = downloadPrefs.smartVideoSniffer,
                        onMediaDetected = { stream ->
                            viewModel.onMediaStreamDetected(activeTabId, stream)
                        },
                        onWebViewCreated = { webView ->
                            webViewRef = webView
                        },
                        onRendererRecovered = {
                            viewModel.notifyRendererRecovered()
                        },
                        onVerticalScrollDelta = { deltaY, scrollY ->
                            if (downloadPrefs.autoHideAddressBarOnScroll && isBrowsing && !isSafariMode && !showMenuSheet) {
                                if (scrollY <= 12 || deltaY < -10) {
                                    isTopChromeCondensed = false
                                } else if (deltaY > 18 && scrollY > 80) {
                                    isTopChromeCondensed = true
                                }
                            }
                        },
                        savedState = viewModel.getSavedWebViewState(activeTabId),
                        backgroundColor = silent.screenBackground.toArgb(),
                        themeKey = themePreset.id,
                        modifier = Modifier.fillMaxSize()
                    )

                    if (pullOffsetPx > 28f) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 10.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(silent.cardBackground.copy(alpha = 0.94f))
                                .border(1.dp, silent.accentSuccess, RoundedCornerShape(16.dp))
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (pullOffsetPx >= pullThresholdPx) "Release to refresh" else "Pull down to refresh",
                                color = silent.accentSuccess,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Safari Bottom Floating Capsule Toolbar (when IPHONE_SAFARI profile is active)
        if (isSafariMode) {
            SafariBottomCapsuleToolbar(
                activeUrl = activeTab?.url.orEmpty(),
                isLoading = activeTab?.isLoading == true,
                canGoBack = activeTab?.canGoBack == true,
                canGoForward = activeTab?.canGoForward == true,
                isIncognito = activeTab?.isIncognito == true,
                isReaderMode = activeTab?.isReaderMode == true,
                isDesktopSite = activeTab?.requestDesktopSite == true,
                tabsCount = tabs.size,
                onBack = { webViewRef?.goBack() },
                onForward = { webViewRef?.goForward() },
                onOpenPageSettings = { showSafariPageSettingsSheet = true },
                onClickAddressPill = {
                    safariAddressDraft = activeTab?.url?.takeIf { it.isNotBlank() && it != "about:blank" } ?: ""
                    showSafariAddressDialog = true
                },
                onReloadOrStop = {
                    if (activeTab?.isLoading == true) {
                        webViewRef?.stopLoading()
                        viewModel.updateActiveTabProgress(100, false)
                    } else {
                        webViewRef?.reload()
                    }
                },
                onShare = {
                    val shareUrl = activeTab?.url?.takeIf { it.isNotBlank() && it != "about:blank" } ?: ""
                    if (shareUrl.isNotBlank()) {
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, shareUrl)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Link"))
                    } else {
                        Toast.makeText(context, "Open a page to share its URL", Toast.LENGTH_SHORT).show()
                    }
                },
                onBookmarks = {
                    viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                    viewModel.navigateTo(ScreenDestination.BOOKMARKS_HISTORY)
                },
                onTabsOverview = {
                    viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                    viewModel.navigateTo(ScreenDestination.TABS_OVERVIEW)
                }
            )
        } else {
            // Auto-collapsing Bottom Navigation Bar (hidden while active page is loaded/browsing)
            AnimatedVisibility(
                visible = !isBrowsing,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                BrowserBottomBar(
                    openTabsCount = tabs.size,
                    isHomeSelected = false,
                    isAccountSelected = false,
                    onHome = {
                        viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                        viewModel.navigateTo(ScreenDestination.DASHBOARD)
                    },
                    onBookmarks = {
                        viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                        viewModel.navigateTo(ScreenDestination.BOOKMARKS_HISTORY)
                    },
                    onTabs = {
                        viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                        viewModel.navigateTo(ScreenDestination.TABS_OVERVIEW)
                    },
                    onAccount = {
                        viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                        viewModel.navigateTo(ScreenDestination.ACCOUNT)
                    }
                )
            }
        }
    }

        // Floating Smart Video Download Pill
        AnimatedVisibility(
            visible = isBrowsing && downloadPrefs.smartVideoSniffer && detectedStreams.isNotEmpty(),
            enter = fadeIn() + slideInVertically(initialOffsetY = { it / 2 }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it / 2 }),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .navigationBarsPadding()
                .padding(
                    end = 16.dp,
                    bottom = when {
                        isSafariMode -> 144.dp
                        downloadSnackbarEvent != null -> 78.dp
                        else -> 16.dp
                    }
                )
        ) {
            Surface(
                onClick = {
                    if (detectedStreams.size == 1) {
                        val stream = detectedStreams.first()
                        viewModel.requestWebDownload(
                            url = stream.url,
                            userAgent = viewModel.getUserAgentString(activeTab),
                            mimeType = stream.mimeType,
                            contentLength = stream.sizeBytes,
                            refererUrl = activeTab?.url.orEmpty(),
                            detectedResolution = stream.resolutionLabel
                        )
                    } else {
                        showDetectedVideosSheet = true
                    }
                },
                shape = CircleShape,
                color = silent.primaryButtonBackground,
                contentColor = silent.primaryButtonContent,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("floating_video_download_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Movie,
                        contentDescription = "Download Video",
                        modifier = Modifier.size(18.dp)
                    )
                    val highestVideoBadge = remember(detectedStreams) {
                        MediaSnifferBridge.highestResolutionLabel(detectedStreams)
                    }
                    Text(
                        text = buildString {
                            append("Download Video")
                            if (highestVideoBadge.isNotBlank()) {
                                append(" · ")
                                append(highestVideoBadge)
                            }
                            if (detectedStreams.size > 1) {
                                append(" (")
                                append(detectedStreams.size)
                                append(")")
                            }
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Non-blocking bottom Download Snackbar
        AnimatedVisibility(
            visible = downloadSnackbarEvent != null,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = if (isSafariMode) 142.dp else 14.dp
                )
        ) {
            downloadSnackbarEvent?.let { evt ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = silent.cardBackground,
                    border = BorderStroke(1.dp, silent.accentSuccess.copy(alpha = 0.6f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 540.dp)
                        .testTag("download_snackbar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = null,
                            tint = silent.accentSuccess,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = evt.message,
                            color = silent.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = {
                                viewModel.dismissDownloadSnackbar()
                                viewModel.navigateTo(ScreenDestination.DOWNLOADS)
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("download_snackbar_view_btn")
                        ) {
                            Text(
                                text = "View",
                                color = silent.primaryButtonBackground,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        IconButton(
                            onClick = { viewModel.dismissDownloadSnackbar() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss download alert",
                                tint = silent.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // Non-blocking Tab Renderer Recovery Snackbar
        AnimatedVisibility(
            visible = tabRecoverySnackbar != null && downloadSnackbarEvent == null,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = 16.dp,
                    end = 16.dp,
                    bottom = if (isSafariMode) 142.dp else 14.dp
                )
        ) {
            tabRecoverySnackbar?.let { notice ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = silent.cardBackground,
                    border = BorderStroke(1.dp, silent.accentWarning.copy(alpha = 0.6f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 540.dp)
                        .testTag("tab_recovery_snackbar")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = silent.accentWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = notice,
                            color = silent.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.dismissTabRecoverySnackbar() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss recovery notice",
                                tint = silent.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCommandHubModal) {
        CommandHubModal(
            viewModel = viewModel,
            onDismiss = { viewModel.closeCommandHub() }
        )
    }

    if (showQrSyncModal) {
        QrSyncDialog(
            session = qrSyncSession,
            isGenerating = isGeneratingQrSync,
            includeBookmarks = qrSyncIncludeBookmarks,
            includeSettings = qrSyncIncludeSettings,
            totalBookmarksCount = bookmarks.size,
            errorMessage = qrSyncError,
            onToggleIncludeBookmarks = { viewModel.toggleQrSyncIncludeBookmarks(it) },
            onToggleIncludeSettings = { viewModel.toggleQrSyncIncludeSettings(it) },
            onRegenerate = { viewModel.generateQrSyncSession() },
            onBurn = { viewModel.invalidateQrSyncSession("Burned by user / TTL expired.") },
            onDismiss = { viewModel.closeQrSyncModal() },
            includeTabs = qrSyncIncludeTabs,
            totalTabsCount = syncableTabsCount,
            onToggleIncludeTabs = { viewModel.toggleQrSyncIncludeTabs(it) },
            importPreview = qrSyncImportPreview,
            isDecryptingImport = isDecryptingQrSync,
            importStatusMessage = qrSyncImportStatus,
            onDecryptScannedQr = { qrInput, code -> viewModel.decryptScannedQrSync(qrInput, code) },
            onConfirmImport = { viewModel.confirmImportQrSyncPayload() },
            onClearImportPreview = { viewModel.clearQrSyncImportPreview() }
        )
    }

    // Classic Modal Menu Sheet
    if (showMenuSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMenuSheet = false },
            containerColor = silent.cardBackground,
            contentColor = silent.textPrimary,
            sheetState = rememberModalBottomSheetState()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Browser Menu",
                    color = silent.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                // Quick Navigation & Action Row (equal-width 48dp touch targets)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(silent.chipDefaultBackground)
                        .border(1.dp, silent.cardBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            showMenuSheet = false
                            webViewRef?.goBack()
                        },
                        enabled = activeTab?.canGoBack == true,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("menu_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = if (activeTab?.canGoBack == true) silent.accentInfo else silent.textMuted
                        )
                    }

                    IconButton(
                        onClick = {
                            showMenuSheet = false
                            webViewRef?.goForward()
                        },
                        enabled = activeTab?.canGoForward == true,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("menu_forward_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Forward",
                            tint = if (activeTab?.canGoForward == true) silent.accentInfo else silent.textMuted
                        )
                    }

                    IconButton(
                        onClick = {
                            showMenuSheet = false
                            webViewRef?.reload()
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("menu_reload_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reload Page",
                            tint = silent.primaryButtonBackground
                        )
                    }

                    IconButton(
                        onClick = {
                            showMenuSheet = false
                            val url = activeTab?.url ?: ""
                            val title = activeTab?.title ?: ""
                            if (url.isNotBlank() && url != "about:blank") {
                                viewModel.toggleBookmark(url, title)
                                Toast.makeText(context, "Bookmark saved/updated", Toast.LENGTH_SHORT).show()
                            } else {
                                viewModel.navigateTo(ScreenDestination.BOOKMARKS_HISTORY)
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("menu_bookmark_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Bookmark,
                            contentDescription = "Bookmark Current Page",
                            tint = silent.accentSuccess
                        )
                    }

                    IconButton(
                        onClick = {
                            showMenuSheet = false
                            viewModel.saveWebViewStateSnapshot(webViewRef, activeTabId)
                            viewModel.navigateTo(ScreenDestination.DASHBOARD)
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("menu_home_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Dashboard,
                            contentDescription = "Start Page",
                            tint = silent.accentInfo
                        )
                    }
                }

                BrowserMenuRow(
                    icon = Icons.Default.Apps,
                    iconTint = silent.accentInfo,
                    title = "Command Hub (Hub)",
                    subtitle = "Identities, DNT/GPC shield, tools & quick controls",
                    modifier = Modifier.testTag("menu_command_hub_btn"),
                    onClick = {
                        showMenuSheet = false
                        viewModel.openCommandHub()
                    }
                )

                if (detectedStreams.isNotEmpty()) {
                    BrowserMenuRow(
                        icon = Icons.Default.Movie,
                        iconTint = CyberBlue,
                        title = "Download Page Video (${detectedStreams.size})",
                        subtitle = detectedStreams.first().title.ifBlank { "Detected HTML5/MP4 stream" },
                        modifier = Modifier.testTag("menu_download_video_btn"),
                        onClick = {
                            showMenuSheet = false
                            if (detectedStreams.size == 1) {
                                val stream = detectedStreams.first()
                                viewModel.requestWebDownload(
                                    url = stream.url,
                                    userAgent = viewModel.getUserAgentString(activeTab),
                                    mimeType = stream.mimeType,
                                    contentLength = stream.sizeBytes,
                                    refererUrl = activeTab?.url.orEmpty(),
                                    detectedResolution = stream.resolutionLabel
                                )
                            } else {
                                showDetectedVideosSheet = true
                            }
                        }
                    )
                }

                BrowserMenuRow(
                    icon = Icons.Default.Download,
                    iconTint = silent.accentInfo,
                    title = if (activeDownloadsCount > 0) "Downloads ($activeDownloadsCount active)" else "Downloads",
                    subtitle = "${downloads.size} saved · ${downloadPrefs.downloadLocationLabel}",
                    modifier = Modifier.testTag("menu_downloads_btn"),
                    onClick = {
                        showMenuSheet = false
                        viewModel.navigateTo(ScreenDestination.DOWNLOADS)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.Security,
                    iconTint = silent.accentSuccess,
                    title = "Privacy Dashboard",
                    subtitle = "Trackers blocked, rules, and shield score",
                    onClick = {
                        showMenuSheet = false
                        viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.Dashboard,
                    iconTint = silent.accentInfo,
                    title = "New Tab",
                    onClick = {
                        showMenuSheet = false
                        viewModel.createNewTab()
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.VisibilityOff,
                    iconTint = CyberPurple,
                    title = "New Private Tab",
                    subtitle = "No saved history or persistent cookies",
                    titleColor = CyberPurple,
                    onClick = {
                        showMenuSheet = false
                        viewModel.createNewTab(isIncognito = true)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.Bookmark,
                    iconTint = silent.accentSuccess,
                    title = "Bookmarks & History",
                    onClick = {
                        showMenuSheet = false
                        viewModel.navigateTo(ScreenDestination.BOOKMARKS_HISTORY)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.VpnKey,
                    iconTint = silent.accentInfo,
                    title = "Password Vault",
                    subtitle = "Encrypted logins and automatic form fill",
                    onClick = {
                        showMenuSheet = false
                        viewModel.navigateTo(ScreenDestination.PASSWORD_VAULT)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.Extension,
                    iconTint = silent.accentSuccess,
                    title = "Extensions & Scripts",
                    onClick = {
                        showMenuSheet = false
                        viewModel.navigateTo(ScreenDestination.EXTENSIONS)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.Terminal,
                    iconTint = silent.accentInfo,
                    title = "Network Diagnostics",
                    onClick = {
                        showMenuSheet = false
                        viewModel.navigateTo(ScreenDestination.DEVOPS_CENTER)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.QrCode2,
                    iconTint = silent.accentSuccess,
                    title = "Desktop QR Sync",
                    subtitle = "Encrypted AES-256 transfer to Desktop or Portal",
                    modifier = Modifier.testTag("menu_qr_sync_btn"),
                    onClick = {
                        showMenuSheet = false
                        viewModel.openQrSyncModal()
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.Settings,
                    iconTint = silent.textPrimary,
                    title = "Settings",
                    modifier = Modifier.testTag("menu_settings_btn"),
                    onClick = {
                        showMenuSheet = false
                        viewModel.navigateTo(ScreenDestination.SETTINGS)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.Info,
                    iconTint = silent.accentInfo,
                    title = "About Silent Browser",
                    onClick = {
                        showMenuSheet = false
                        viewModel.navigateTo(ScreenDestination.ABOUT)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.Share,
                    iconTint = silent.textSecondary,
                    title = "Share Page",
                    onClick = {
                        showMenuSheet = false
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, activeTab?.url ?: "")
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share Link"))
                    }
                )

                BrowserMenuRow(
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    iconTint = silent.accentSuccess,
                    title = "Open in External App",
                    onClick = {
                        showMenuSheet = false
                        viewModel.openInExternalApp(context)
                    }
                )

                // Panic Wipe
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(silent.panicArmedBackground.copy(alpha = 0.12f))
                        .border(1.dp, silent.accentError.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .clickable {
                            showMenuSheet = false
                            viewModel.panicPurge()
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = silent.accentError)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Panic Wipe",
                            color = silent.accentError,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Clear tabs, cookies, and history immediately",
                            color = silent.textSecondary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

        Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Safari aA Page Settings & Reader View Sheet
    if (showSafariPageSettingsSheet) {
        val currentReaderMode = activeTab?.isReaderMode == true
        val currentDesktopMode = activeTab?.requestDesktopSite == true
        val hostLabel = PrivacyEngine.extractHost(activeTab?.url.orEmpty())?.ifBlank { "New Tab" } ?: "New Tab"
        ModalBottomSheet(
            onDismissRequest = { showSafariPageSettingsSheet = false },
            containerColor = silent.cardBackground,
            contentColor = silent.textPrimary,
            sheetState = rememberModalBottomSheetState()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp)
                    .navigationBarsPadding()
                    .testTag("safari_page_settings_sheet"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Page Settings · iPhone Safari",
                            color = silent.textPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = hostLabel,
                            color = silent.textMuted,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    StatusBadge(text = "iOS 18.1", color = silent.accentInfo)
                }

                // Show / Exit Reader View
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (currentReaderMode) silent.chipSelectedBackground else silent.chipDefaultBackground)
                        .border(
                            1.dp,
                            if (currentReaderMode) silent.chipSelectedBorder else silent.cardBorder,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            viewModel.toggleActiveTabReaderMode()
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("safari_reader_mode_toggle"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Article,
                            contentDescription = "Reader View",
                            tint = if (currentReaderMode) silent.accentSuccess else silent.accentInfo,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (currentReaderMode) "Hide Reader View" else "Show Reader View",
                                color = silent.textPrimary,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Distraction-free article reader with theme controls",
                                color = silent.textMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Switch(
                        checked = currentReaderMode,
                        onCheckedChange = { viewModel.toggleActiveTabReaderMode() }
                    )
                }

                // Reader Typography & Theme Controls
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = silent.screenBackground,
                    border = BorderStroke(1.dp, silent.cardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Reader Text Size (${safariReaderFontSize}px)",
                                color = silent.textPrimary,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.adjustSafariReaderFontSize(-2) },
                                    modifier = Modifier.heightIn(min = 42.dp).testTag("safari_reader_font_dec"),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("A-", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.adjustSafariReaderFontSize(2) },
                                    modifier = Modifier.heightIn(min = 42.dp).testTag("safari_reader_font_inc"),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("A+", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("light" to "Light", "sepia" to "Sepia", "dark" to "Dark").forEach { (key, label) ->
                                val selected = safariReaderTheme == key
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 42.dp)
                                        .testTag("safari_reader_theme_$key")
                                        .clickable { viewModel.setSafariReaderTheme(key) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (selected) silent.chipSelectedBackground else silent.cardBackground,
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) silent.chipSelectedBorder else silent.cardBorder
                                    )
                                ) {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 8.dp)) {
                                        Text(
                                            text = label,
                                            color = if (selected) silent.chipSelectedContent else silent.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Per-Tab Request Desktop / Mobile Website
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (currentDesktopMode) silent.chipSelectedBackground else silent.chipDefaultBackground)
                        .border(
                            1.dp,
                            if (currentDesktopMode) silent.chipSelectedBorder else silent.cardBorder,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { viewModel.toggleActiveTabDesktopSite() }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("safari_desktop_website_toggle"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (currentDesktopMode) Icons.Default.PhoneIphone else Icons.Default.Computer,
                            contentDescription = "Desktop Website Toggle",
                            tint = silent.accentInfo,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (currentDesktopMode) "Request Mobile Website" else "Request Desktop Website",
                                color = silent.textPrimary,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = if (currentDesktopMode) "Currently spoofing macOS Safari 18.1" else "Switch active tab to macOS Safari Desktop UA",
                                color = silent.textMuted,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    Switch(
                        checked = currentDesktopMode,
                        onCheckedChange = { viewModel.setActiveTabDesktopSite(it) }
                    )
                }

                BrowserMenuRow(
                    icon = Icons.Default.Shield,
                    iconTint = silent.accentSuccess,
                    title = "Privacy Report (ITP Active)",
                    subtitle = "Inspect trackers prevented on websites",
                    onClick = {
                        showSafariPageSettingsSheet = false
                        viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.Extension,
                    iconTint = silent.accentInfo,
                    title = "Content Blockers & Extensions",
                    subtitle = "Manage ad blockers and Safari userscripts",
                    onClick = {
                        showSafariPageSettingsSheet = false
                        viewModel.navigateTo(ScreenDestination.EXTENSIONS)
                    }
                )

                BrowserMenuRow(
                    icon = Icons.Default.Settings,
                    iconTint = silent.textPrimary,
                    title = "Safari System Settings",
                    subtitle = "Configure ITP, Hide IP, Pop-up Blocker & Identity",
                    onClick = {
                        showSafariPageSettingsSheet = false
                        viewModel.navigateTo(ScreenDestination.SETTINGS)
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Quick Bottom Capsule Address Input Dialog
    if (showSafariAddressDialog) {
        AlertDialog(
            onDismissRequest = { showSafariAddressDialog = false },
            containerColor = silent.cardBackground,
            title = {
                Text(
                    text = "Search or Enter Website",
                    color = silent.textPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = safariAddressDraft,
                    onValueChange = { safariAddressDraft = it },
                    singleLine = true,
                    placeholder = { Text("Search or type URL...", color = silent.textMuted) },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            if (safariAddressDraft.isNotBlank()) {
                                viewModel.openUrl(safariAddressDraft)
                            }
                            showSafariAddressDialog = false
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("safari_address_dialog_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (safariAddressDraft.isNotBlank()) {
                            viewModel.openUrl(safariAddressDraft)
                        }
                        showSafariAddressDialog = false
                    },
                    modifier = Modifier.testTag("safari_address_dialog_go")
                ) {
                    Text("Go", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSafariAddressDialog = false }) {
                    Text("Cancel", color = silent.textSecondary)
                }
            }
        )
    }

    pendingDownloadRequest?.let { pending ->
        DownloadConfirmationBottomSheet(
            request = pending,
            currentLocationUri = downloadPrefs.downloadLocationUri,
            currentLocationLabel = downloadPrefs.downloadLocationLabel,
            onDismiss = { viewModel.dismissPendingDownload() },
            onConfirmDownload = { fileName, locationUri, alwaysSave, selectedQuality ->
                viewModel.confirmPendingDownload(
                    customFileName = fileName,
                    targetLocationUri = locationUri,
                    alwaysSaveWithoutAsking = alwaysSave,
                    selectedQuality = selectedQuality
                )
            }
        )
    }

    if (showDetectedVideosSheet && detectedStreams.isNotEmpty()) {
        DetectedVideosSheet(
            streams = detectedStreams,
            onDismiss = { showDetectedVideosSheet = false },
            onDownloadStream = { stream ->
                showDetectedVideosSheet = false
                viewModel.requestWebDownload(
                    url = stream.url,
                    userAgent = viewModel.getUserAgentString(activeTab),
                    mimeType = stream.mimeType,
                    contentLength = stream.sizeBytes,
                    refererUrl = activeTab?.url.orEmpty(),
                    detectedResolution = stream.resolutionLabel
                )
            }
        )
    }
}

@Composable
private fun SafariBottomCapsuleToolbar(
    activeUrl: String,
    isLoading: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isIncognito: Boolean,
    isReaderMode: Boolean,
    isDesktopSite: Boolean,
    tabsCount: Int,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onOpenPageSettings: () -> Unit,
    onClickAddressPill: () -> Unit,
    onReloadOrStop: () -> Unit,
    onShare: () -> Unit,
    onBookmarks: () -> Unit,
    onTabsOverview: () -> Unit
) {
    val silent = MaterialTheme.silentColors
    val displayHost = remember(activeUrl) {
        if (activeUrl.isBlank() || activeUrl == "about:blank") {
            "Search or enter website name"
        } else {
            PrivacyEngine.extractHost(activeUrl)?.ifBlank { activeUrl } ?: activeUrl
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("safari_bottom_capsule_bar"),
        color = silent.topBarSurface.copy(alpha = 0.97f),
        tonalElevation = 6.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(width = 0.5.dp, color = silent.barDivider)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Floating Safari Capsule Address Pill
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("safari_capsule_address_pill"),
                shape = RoundedCornerShape(24.dp),
                color = if (isIncognito) CyberPurple.copy(alpha = 0.14f) else silent.cardBackground,
                border = BorderStroke(
                    1.dp,
                    if (isIncognito) CyberPurple.copy(alpha = 0.55f) else silent.cardBorder
                ),
                shadowElevation = 2.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onOpenPageSettings,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("safari_page_settings_button")
                    ) {
                        Text(
                            text = "aA",
                            color = if (isReaderMode || isDesktopSite) silent.accentInfo else silent.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable(onClick = onClickAddressPill)
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Connection Security",
                            tint = if (isIncognito) CyberPurple else silent.accentSuccess,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = displayHost,
                            color = silent.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onReloadOrStop,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("safari_capsule_reload_button")
                    ) {
                        Icon(
                            imageVector = if (isLoading) Icons.Default.Close else Icons.Default.Refresh,
                            contentDescription = if (isLoading) "Stop Loading" else "Reload Page",
                            tint = silent.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Safari Bottom Navigation Icons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = canGoBack,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("safari_bottom_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = if (canGoBack) silent.accentInfo else silent.textMuted,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = onForward,
                    enabled = canGoForward,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("safari_bottom_forward_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Forward",
                        tint = if (canGoForward) silent.accentInfo else silent.textMuted,
                        modifier = Modifier.size(21.dp)
                    )
                }

                IconButton(
                    onClick = onShare,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("safari_bottom_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Share Page",
                        tint = silent.accentInfo,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onBookmarks,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("safari_bottom_bookmarks_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Bookmark,
                        contentDescription = "Bookmarks",
                        tint = silent.accentInfo,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onTabsOverview)
                        .testTag("safari_bottom_tabs_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .border(1.8.dp, silent.accentInfo, RoundedCornerShape(5.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tabsCount.toString(),
                            color = silent.accentInfo,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserMenuRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    titleColor: Color? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val silent = MaterialTheme.silentColors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(silent.chipDefaultBackground)
            .border(1.dp, silent.cardBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            Text(
                text = title,
                color = titleColor ?: silent.textPrimary,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = silent.textMuted,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}
