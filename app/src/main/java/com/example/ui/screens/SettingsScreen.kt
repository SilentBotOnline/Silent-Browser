package com.example.ui.screens

import android.app.Activity
import android.net.Uri
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.example.SilentBrowserApplication
import com.example.data.security.SystemPermissionHelper
import com.aistudio.silentbrowser.xkpztv.BuildConfig
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.data.model.EngineMode
import com.example.data.model.SearchEngine
import com.example.data.network.ProxyMode
import com.example.data.network.ProxySettings
import com.example.data.download.ApkInstallerHelper
import com.example.data.download.DownloadPreferencesStore
import com.example.data.security.BiometricAvailability
import com.example.data.security.BiometricVaultAuthenticator
import com.example.data.security.PermissionOnboardingManager
import com.example.model.SpoofProfileCatalog
import com.example.model.SpoofProfileId
import com.example.ui.components.CyberCard
import com.example.ui.components.IdentitySpooferSection
import com.example.ui.components.QrSyncDialog
import com.example.ui.components.SecuritySetupWizardDialog
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.SilentMono
import com.example.ui.theme.SilentSans
import com.example.ui.theme.cyberAtmosphericBrush
import com.example.ui.theme.silentColors
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.ScreenDestination
import java.io.File

@Composable
fun SettingsScreen(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val silent = MaterialTheme.silentColors

    // Theme, Account & Setup State
    val themePreset by viewModel.selectedThemePreset.collectAsState()
    val showSetupWizardModal by viewModel.showSetupWizardModal.collectAsState()
    val isLoggedIn by viewModel.isLoggedIn.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val isUpdatingAccount by viewModel.isUpdatingAccount.collectAsState()

    // Privacy & Shields State
    val adblockEnabled by viewModel.adblockEnabled.collectAsState()
    val fingerprintShieldEnabled by viewModel.fingerprintShieldEnabled.collectAsState()
    val httpsEverywhereEnabled by viewModel.httpsEverywhereEnabled.collectAsState()
    val javascriptEnabled by viewModel.javascriptEnabled.collectAsState()
    val thirdPartyCookiesBlocked by viewModel.thirdPartyCookiesBlocked.collectAsState()
    val doNotTrackEnabled by viewModel.doNotTrackEnabled.collectAsState()
    val antiScamEnabled by viewModel.antiScamProtectionEnabled.collectAsState()
    val engineMode by viewModel.engineMode.collectAsState()
    val dntHeadersSent by viewModel.dntHeadersSentCount.collectAsState()
    val proximityPanicEnabled by viewModel.proximityPanicEnabled.collectAsState()

    // Real IP & Proxy Routing + Virtual Shielded IP State
    val shieldedIpEnabled by viewModel.shieldedIpEnabled.collectAsState()
    val activeRelayNode by viewModel.activeRelayNode.collectAsState()
    val proxySettings by viewModel.proxySettings.collectAsState()
    val proxyApplyMessage by viewModel.proxyApplyMessage.collectAsState()
    val networkCheckResult by viewModel.networkCheckResult.collectAsState()
    val isTestingNetwork by viewModel.isTestingNetwork.collectAsState()

    var proxyModeInput by remember(proxySettings) { mutableStateOf(proxySettings.mode) }
    var proxyHostInput by remember(proxySettings) { mutableStateOf(proxySettings.host) }
    var proxyPortInput by remember(proxySettings) { mutableStateOf(proxySettings.port.toString()) }
    var proxyUserInput by remember(proxySettings) { mutableStateOf(proxySettings.username) }
    var proxyPassInput by remember(proxySettings) { mutableStateOf(proxySettings.password) }
    var proxyBypassInput by remember(proxySettings) { mutableStateOf(proxySettings.bypassList) }

    // Incognito Private Browsing State
    val alwaysIncognito by viewModel.alwaysIncognito.collectAsState()
    val autoPurgeOnTabClosure by viewModel.autoPurgeOnTabClosure.collectAsState()

    // Password Vault & Autofill State
    val passwords by viewModel.passwords.collectAsState()
    val autofillEnabled by viewModel.autofillEnabled.collectAsState()
    val biometricEnabled by viewModel.biometricEnabled.collectAsState()

    // Extensions State
    val extensions by viewModel.extensions.collectAsState()

    // Search & Suggestions State
    val suggestionsEnabled by viewModel.suggestionsEnabled.collectAsState()
    val cleanStealthMode by viewModel.cleanStealthMode.collectAsState()
    val selectedUserAgent by viewModel.selectedUserAgent.collectAsState()
    val identityState by viewModel.identityState.collectAsState()
    val isolatedProfiles by viewModel.isolatedProfiles.collectAsState()
    val activeWorkspaceProfileId by viewModel.activeWorkspaceProfileId.collectAsState()
    val tabs by viewModel.tabs.collectAsState()
    val activeTabId by viewModel.activeTabId.collectAsState()
    val activeTab = remember(tabs, activeTabId) {
        tabs.find { it.id == activeTabId } ?: tabs.firstOrNull()
    }
    val blockPopupsEnabled by viewModel.blockPopupsEnabled.collectAsState()
    val activity = context as? Activity
    val activeSearchEngine by viewModel.activeSearchEngine.collectAsState()

    // Download & Storage State
    val downloadLocation by viewModel.downloadLocation.collectAsState()
    val downloadPrefs by viewModel.downloadPrefs.collectAsState()
    val downloadsSafLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            viewModel.setDownloadLocation(treeUri.toString())
            Toast.makeText(context, "Download folder updated!", Toast.LENGTH_SHORT).show()
        }
    }

    // Bookmarks & Ephemeral Encrypted QR Sync State
    val bookmarks by viewModel.bookmarks.collectAsState()
    val qrSyncSession by viewModel.qrSyncSession.collectAsState()
    val isGeneratingQrSync by viewModel.isGeneratingQrSync.collectAsState()
    val qrSyncIncludeBookmarks by viewModel.qrSyncIncludeBookmarks.collectAsState()
    val qrSyncIncludeSettings by viewModel.qrSyncIncludeSettings.collectAsState()
    val qrSyncIncludeTabs by viewModel.qrSyncIncludeTabs.collectAsState()
    val qrSyncError by viewModel.qrSyncError.collectAsState()
    val qrSyncImportPreview by viewModel.qrSyncImportPreview.collectAsState()
    val isDecryptingQrSync by viewModel.isDecryptingQrSync.collectAsState()
    val qrSyncImportStatus by viewModel.qrSyncImportStatus.collectAsState()
    val syncableTabsCount = remember(tabs) {
        com.example.data.security.QrSyncManager.filterSyncableTabs(tabs).size
    }

    // Dashboard Feed, Startup & Sync Metadata State
    val newsFeedEnabled by viewModel.newsFeedEnabled.collectAsState()
    val newsPromptDismissed by viewModel.newsPromptDismissed.collectAsState()
    val newsFeedRefreshMinutes by viewModel.newsFeedRefreshMinutes.collectAsState()
    val startupBehavior by viewModel.startupBehavior.collectAsState()
    val showHomePanicWipe by viewModel.showHomePanicWipe.collectAsState()
    val showHomeHistory by viewModel.showHomeHistory.collectAsState()
    val showSecondaryToolbar by viewModel.showSecondaryToolbar.collectAsState()
    val lastSyncResolution by viewModel.lastSyncResolution.collectAsState()
    val lastSyncedEpochMs by viewModel.lastSyncedEpochMs.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val syncStatusMessage by viewModel.syncStatusMessage.collectAsState()

    // Section Filter & Dialog States
    var activeSettingsSection by remember { mutableStateOf("all") }
    var showQrSyncDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showClearBookmarksDialog by remember { mutableStateOf(false) }
    var showClearPasswordsDialog by remember { mutableStateOf(false) }
    var showPanicDialog by remember { mutableStateOf(false) }
    var showResetDefaultsDialog by remember { mutableStateOf(false) }
    var showDownloadPathDialog by remember { mutableStateOf(false) }
    var showCrashDiagnosticsDialog by remember { mutableStateOf(false) }
    var crashDiagnosticsText by remember { mutableStateOf<String?>(null) }
    var customPathInput by remember { mutableStateOf(downloadLocation) }

    BackHandler {
        viewModel.navigateTo(ScreenDestination.BROWSER)
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(silent.screenBackground)
            .background(cyberAtmosphericBrush(themePreset)),
        containerColor = Color.Transparent,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(silent.topBarSurface)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(
                        onClick = { viewModel.navigateTo(ScreenDestination.BROWSER) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = silent.accentSuccess
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = "Settings",
                            color = silent.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )
                        Text(
                            text = "Privacy, security, appearance & network",
                            color = silent.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = SilentSans
                        )
                    }
                }

                IconButton(
                    onClick = { viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD) },
                    modifier = Modifier.size(48.dp).testTag("settings_top_privacy_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.PrivacyTip,
                        contentDescription = "Privacy Dashboard",
                        tint = silent.accentSuccess
                    )
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .testTag("settings_lazy_column"),
            contentPadding = PaddingValues(vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // CLASSIC SECTIONED SETTINGS NAVIGATION BAR
            item(key = "settings_section_nav") {
                val sections = listOf(
                    "all" to "All Sections",
                    "general" to "General",
                    "downloads" to "Downloads",
                    "feeds" to "Feeds",
                    "privacy" to "Privacy",
                    "sync" to "Sync",
                    "system" to "System & About"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sections.forEach { (secId, label) ->
                        val isSelected = activeSettingsSection == secId
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) silent.chipSelectedBackground else silent.cardBackground)
                                .border(
                                    1.dp,
                                    if (isSelected) silent.chipSelectedBorder else silent.cardBorder,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { activeSettingsSection = secId }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("settings_nav_tab_$secId"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (isSelected) silent.chipSelectedContent else silent.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = SilentSans
                            )
                        }
                    }
                }
            }

            // =================================================================
            // SECTION 1 — GENERAL & APPEARANCE
            // =================================================================
            if (activeSettingsSection == "all" || activeSettingsSection == "general") {
                item(key = "settings_sec1_general_appearance") {
                    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                        Text(
                            text = "Section 1 · General & Appearance",
                            color = silent.accentInfo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                            Column(
                                modifier = Modifier
                                    .padding(16.dp)
                                    .selectableGroup(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Palette, contentDescription = null, tint = silent.accentSuccess, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Theme Preview & Selection", color = silent.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    StatusBadge(text = themePreset.id.uppercase(), color = silent.accentInfo)
                                }

                                val themeOptions = listOf(
                                    AppThemePreset.WHITE to "White",
                                    AppThemePreset.BLACK to "Black",
                                    AppThemePreset.MIDNIGHT to "Midnight",
                                    AppThemePreset.OBSIDIAN_MINT to "Obsidian Stealth",
                                    AppThemePreset.QUANTUM_VIOLET to "Nocturnal Violet"
                                )
                                themeOptions.forEach { (preset, label) ->
                                    val isSelected = themePreset == preset
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) silent.chipSelectedBackground else silent.screenBackground)
                                            .border(1.dp, if (isSelected) silent.chipSelectedBorder else silent.cardBorder, RoundedCornerShape(8.dp))
                                            .selectable(
                                                selected = isSelected,
                                                onClick = { viewModel.setThemePreset(preset) },
                                                role = Role.RadioButton
                                            )
                                            .padding(horizontal = 10.dp, vertical = 8.dp)
                                            .testTag("appearance_radio_${preset.id}"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            androidx.compose.material3.RadioButton(
                                                selected = isSelected,
                                                onClick = null,
                                                colors = androidx.compose.material3.RadioButtonDefaults.colors(
                                                    selectedColor = silent.accentSuccess,
                                                    unselectedColor = silent.textMuted
                                                ),
                                                modifier = Modifier.testTag("radio_btn_${preset.id}")
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            // Live Theme Swatch Preview
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 34.dp, height = 22.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(preset.backgroundTop)
                                                    .border(1.5.dp, preset.primaryColor, RoundedCornerShape(6.dp))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .padding(3.dp)
                                                        .size(8.dp)
                                                        .clip(CircleShape)
                                                        .background(preset.primaryColor)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = label,
                                                    color = if (isSelected) silent.chipSelectedContent else silent.textPrimary,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(preset.subtitle, color = silent.textMuted, fontSize = 10.sp)
                                            }
                                        }
                                        if (isSelected) {
                                            StatusBadge(text = "ACTIVE", color = silent.accentSuccess)
                                        }
                                    }
                                }

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                Text(
                                    text = "Startup Behavior",
                                    color = silent.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                val startupModes = listOf(
                                    Triple("home", "Silent Multi-Engine Home", "Always launch directly to pinned Start Browsing Launchpad"),
                                    Triple("restore_home", "Home + Restore Workspace", "Open Silent Home alongside quick tools"),
                                    Triple("incognito", "Always Incognito Start", "Launch every initial tab in ephemeral incognito")
                                )
                                startupModes.forEach { (modeKey, modeTitle, modeDesc) ->
                                    val isModeSelected = startupBehavior == modeKey
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isModeSelected) silent.chipSelectedBackground else silent.screenBackground)
                                            .border(
                                                1.dp,
                                                if (isModeSelected) silent.chipSelectedBorder else silent.cardBorder,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                viewModel.setStartupBehavior(modeKey)
                                                Toast.makeText(context, "Startup mode: $modeTitle", Toast.LENGTH_SHORT).show()
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                            .testTag("settings_startup_$modeKey"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = modeTitle,
                                                color = if (isModeSelected) silent.chipSelectedContent else silent.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(text = modeDesc, color = silent.textMuted, fontSize = 10.sp)
                                        }
                                        if (isModeSelected) {
                                            StatusBadge(text = "DEFAULT", color = silent.accentSuccess)
                                        }
                                    }
                                }

                            }
                        }
                    }
                }

                // Toolbar & Address Bar Layout (Section 1 continued)
                item(key = "settings_sec1_toolbar_layout") {
                    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                        Text(
                            text = "Toolbar & Reading Viewport",
                            color = silent.accentInfo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                SettingSwitchRow(
                                    title = "Show Secondary Navigation Toolbar",
                                    description = "Pin Back, Forward, Bookmark, Shield, Hub & Settings in a second bar during active browsing (off by default for maximum reading space).",
                                    checked = showSecondaryToolbar,
                                    onCheckedChange = { enabled ->
                                        viewModel.setShowSecondaryToolbar(enabled)
                                        Toast.makeText(
                                            context,
                                            if (enabled) "Secondary navigation toolbar shown" else "Single top bar enabled",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    switchModifier = Modifier.testTag("settings_secondary_toolbar_switch")
                                )

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                SettingSwitchRow(
                                    title = "Auto-Hide Address Bar on Scroll",
                                    description = "Condense the top browsing bar smoothly while scrolling down webpages.",
                                    checked = downloadPrefs.autoHideAddressBarOnScroll,
                                    onCheckedChange = { enabled ->
                                        viewModel.setAutoHideAddressBarOnScroll(enabled)
                                        Toast.makeText(
                                            context,
                                            if (enabled) "Auto-hide address bar enabled" else "Address bar always pinned",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    switchModifier = Modifier.testTag("settings_autohide_bar_switch")
                                )
                            }
                        }
                    }
                }

                // Default Search Engine & Suggestions (Section 1 continued)
                item(key = "settings_sec1_search_engine") {
                    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                        Text(
                            text = "Default Search Engine & Suggestions",
                            color = silent.accentInfo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SettingSwitchRow(
                                    title = "Real-Time Multi-Engine Suggestions",
                                    description = "Fetches instant query completions from multiple engines as you type in the omnibox.",
                                    checked = suggestionsEnabled,
                                    onCheckedChange = {
                                        viewModel.toggleSuggestions(it)
                                        Toast.makeText(context, "Search suggestions ${if (it) "enabled" else "disabled"}", Toast.LENGTH_SHORT).show()
                                    }
                                )

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                SettingSwitchRow(
                                    title = "Clean Stealth Search Mode",
                                    description = "Uses Silent Multi-Engine by default without showing external browser corporate branding.",
                                    checked = cleanStealthMode,
                                    onCheckedChange = {
                                        viewModel.toggleCleanStealthMode(it)
                                        Toast.makeText(context, "Clean Stealth Mode ${if (it) "engaged" else "disabled"}", Toast.LENGTH_SHORT).show()
                                    }
                                )

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                Text(
                                    text = "Configured Default Search Engine:",
                                    color = silent.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SearchEngine.values().forEach { engine ->
                                        val isSelected = activeSearchEngine == engine
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isSelected) silent.chipSelectedBackground else silent.screenBackground)
                                                .border(
                                                    1.dp,
                                                    if (isSelected) silent.chipSelectedBorder else silent.cardBorder,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable {
                                                    viewModel.setSearchEngine(engine)
                                                    Toast.makeText(context, "Default search engine set to ${engine.displayName}", Toast.LENGTH_SHORT).show()
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                                .testTag("engine_option_${engine.id}"),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = engine.iconLetter,
                                                    fontSize = 14.sp,
                                                    color = if (isSelected) silent.accentSuccess else silent.textSecondary,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column {
                                                    Text(
                                                        text = engine.displayName,
                                                        color = if (isSelected) silent.chipSelectedContent else silent.textPrimary,
                                                        fontSize = 13.sp,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                    )
                                                    if (engine.isStealthPrivate) {
                                                        Text(
                                                            text = "Zero-logging, anti-tracking, clean private gateway",
                                                            color = silent.accentSuccess,
                                                            fontSize = 10.sp,
                                                            fontFamily = FontFamily.Monospace
                                                        )
                                                    }
                                                }
                                            }
                                            if (isSelected) {
                                                StatusBadge(text = "DEFAULT", color = silent.accentSuccess)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // =================================================================
            // SECTION 2 — DOWNLOADS & APP SAFEGUARDS
            // =================================================================
            if (activeSettingsSection == "all" || activeSettingsSection == "downloads") {
                item(key = "settings_sec_downloads") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .testTag("settings_section_downloads")
                    ) {
                        Text(
                            text = "Downloads & App Safeguards",
                            color = silent.accentInfo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Download Location",
                                            color = silent.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans
                                        )
                                        Text(
                                            text = downloadPrefs.downloadLocationLabel,
                                            color = silent.accentInfo,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = SilentSans
                                        )
                                        Text(
                                            text = downloadLocation,
                                            color = silent.textMuted,
                                            fontSize = 10.sp,
                                            fontFamily = SilentMono,
                                            maxLines = 1
                                        )
                                    }
                                    StatusBadge(
                                        text = if (downloadLocation.startsWith("content://")) "SAF" else "PRIVATE",
                                        color = silent.accentSuccess
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            runCatching { downloadsSafLauncher.launch(null) }.onFailure {
                                                customPathInput = downloadLocation
                                                showDownloadPathDialog = true
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("settings_change_download_location"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = silent.secondaryButtonBackground,
                                            contentColor = silent.secondaryButtonContent
                                        ),
                                        border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Folder, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Choose Folder", color = silent.secondaryButtonContent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            viewModel.resetDownloadLocationToDefault()
                                            Toast.makeText(context, "Reset to Silent Downloads folder", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("settings_reset_download_location_btn"),
                                        border = BorderStroke(1.dp, silent.cardBorder),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Reset", color = silent.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }

                                    Button(
                                        onClick = { viewModel.navigateTo(ScreenDestination.DOWNLOADS) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("settings_view_downloads_btn"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = silent.primaryButtonBackground,
                                            contentColor = silent.primaryButtonContent
                                        ),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, tint = silent.primaryButtonContent, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Downloads", color = silent.primaryButtonContent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                SettingSwitchRow(
                                    title = "Ask Where to Save Every Time",
                                    description = "Show the smart confirmation sheet with filename and folder options before downloading.",
                                    checked = downloadPrefs.askWhereToSave,
                                    onCheckedChange = { enabled ->
                                        viewModel.setAskWhereToSave(enabled)
                                    },
                                    switchModifier = Modifier.testTag("settings_ask_where_to_save_switch")
                                )
                            }
                        }
                    }
                }

                item(key = "settings_sec_downloads_safeguards") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                    ) {
                        CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_default_video_quality_section"),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Default Video Quality",
                                                color = silent.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = SilentSans
                                            )
                                            Text(
                                                text = "Pre-selected tier or instant download resolution for website videos.",
                                                color = silent.textMuted,
                                                fontSize = 11.sp,
                                                fontFamily = SilentSans
                                            )
                                        }
                                        StatusBadge(
                                            text = downloadPrefs.defaultVideoQuality,
                                            color = silent.accentInfo
                                        )
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        DownloadPreferencesStore.DEFAULT_VIDEO_QUALITY_OPTIONS.forEach { (key, label) ->
                                            val isSelected = downloadPrefs.defaultVideoQuality.equals(key, ignoreCase = true)
                                            Box(
                                                modifier = Modifier
                                                    .heightIn(min = 42.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (isSelected) silent.chipSelectedBackground
                                                        else silent.screenBackground
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (isSelected) silent.chipSelectedBorder else silent.cardBorder,
                                                        RoundedCornerShape(10.dp)
                                                    )
                                                    .clickable {
                                                        viewModel.setDefaultVideoQuality(key)
                                                        Toast.makeText(
                                                            context,
                                                            "Default video quality: $label",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                                    .testTag("settings_video_quality_${key.lowercase(Locale.US).replace(' ', '_')}"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    color = if (isSelected) silent.chipSelectedContent else silent.textPrimary,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                    fontFamily = SilentSans
                                                )
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                SettingSwitchRow(
                                    title = "Smart Website Video Detector",
                                    description = "Detect HTML5 videos and MP4/WebM streams on webpages with a floating Download Video pill.",
                                    checked = downloadPrefs.smartVideoSniffer,
                                    onCheckedChange = { enabled ->
                                        viewModel.setSmartVideoSniffer(enabled)
                                    },
                                    switchModifier = Modifier.testTag("settings_video_sniffer_switch")
                                )

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                SettingSwitchRow(
                                    title = "Download Over Wi-Fi Only",
                                    description = "Pause large transfers automatically when on metered mobile cellular networks.",
                                    checked = downloadPrefs.wifiOnlyDownloads,
                                    onCheckedChange = { enabled ->
                                        viewModel.setWifiOnlyDownloads(enabled)
                                    },
                                    switchModifier = Modifier.testTag("settings_wifi_only_downloads_switch")
                                )

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(silent.screenBackground)
                                        .border(1.dp, silent.badgeSuccessBorder, RoundedCornerShape(10.dp))
                                        .padding(12.dp)
                                        .testTag("settings_apk_safeguard_row"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = "Package Verification Mode",
                                        tint = silent.accentSuccess,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Package Verification & Creator Track Mode",
                                            color = silent.textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans
                                        )
                                        Text(
                                            text = ApkInstallerHelper.getCreatorProgramPolicySummary(),
                                            color = silent.textSecondary,
                                            fontSize = 11.sp,
                                            fontFamily = SilentSans
                                        )
                                    }
                                    StatusBadge(text = "SAFE", color = silent.accentSuccess)
                                }
                            }
                        }
                    }
                }
            }

            // =================================================================
            // SECTION 3 — DASHBOARD & CONTENT FEEDS (OPT-IN CONSENT)
            // =================================================================
            if (activeSettingsSection == "all" || activeSettingsSection == "feeds") {
                item(key = "settings_sec2_content_feeds") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .testTag("settings_section_feeds")
                    ) {
                        Text(
                            text = "Section 2 · Dashboard & Content Feeds",
                            color = silent.accentInfo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        CyberCard(
                            borderColor = if (newsFeedEnabled) silent.badgeSuccessBorder else silent.cardBorder,
                            backgroundColor = silent.cardBackground
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Article,
                                            contentDescription = null,
                                            tint = if (newsFeedEnabled) silent.accentSuccess else silent.accentInfo,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Opt-In Live News & GitHub Feed",
                                            color = silent.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    StatusBadge(
                                        text = if (newsFeedEnabled) "ENABLED" else "HIDDEN",
                                        color = if (newsFeedEnabled) silent.accentSuccess else silent.accentWarning
                                    )
                                }

                                SettingSwitchRow(
                                    title = "Show Tech News, Trending GitHub & Web Highlights",
                                    description = "Hidden by default. Zero background news API calls are made until you explicitly allow it.",
                                    checked = newsFeedEnabled,
                                    onCheckedChange = { enabled ->
                                        viewModel.setNewsFeedEnabled(enabled)
                                        Toast.makeText(
                                            context,
                                            if (enabled) "Live Tech & GitHub feed enabled" else "Live feed hidden · zero background requests",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    switchModifier = Modifier.testTag("settings_news_feed_switch")
                                )

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                Text(
                                    text = "Feed Auto-Refresh Interval",
                                    color = silent.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val refreshOptions = listOf(0 to "Manual", 5 to "5m", 15 to "15m", 30 to "30m", 60 to "60m")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    refreshOptions.forEach { (mins, label) ->
                                        val isChosen = newsFeedRefreshMinutes == mins
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isChosen) silent.chipSelectedBackground else silent.screenBackground)
                                                .border(
                                                    1.dp,
                                                    if (isChosen) silent.chipSelectedBorder else silent.cardBorder,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable { viewModel.setNewsFeedRefreshMinutes(mins) }
                                                .padding(horizontal = 4.dp, vertical = 10.dp)
                                                .testTag("settings_feed_refresh_$mins"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (isChosen) silent.chipSelectedContent else silent.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = if (isChosen) FontWeight.Bold else FontWeight.Medium,
                                                fontFamily = SilentMono
                                            )
                                        }
                                    }
                                }

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Dashboard Permission Prompt",
                                            color = silent.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = when {
                                                newsFeedEnabled -> "Feed is active (use Hide Feed on Home to collapse)"
                                                newsPromptDismissed -> "Prompt dismissed · tap Reset to show opt-in banner again"
                                                else -> "Opt-in banner is visible on Silent Home"
                                            },
                                            color = silent.textMuted,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.resetNewsPermissionPrompt()
                                            Toast.makeText(context, "Feed permission prompt reset.", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("settings_reset_news_prompt_btn"),
                                        border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Reset Prompt", color = silent.secondaryButtonContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                SettingSwitchRow(
                                    title = "Quick Panic Wipe Bar on Home",
                                    description = "Hidden on Start Browsing Home by default. Panic Wipe & proximity triggers always remain active in Section 3.",
                                    checked = showHomePanicWipe,
                                    onCheckedChange = { enabled ->
                                        viewModel.setShowHomePanicWipe(enabled)
                                        Toast.makeText(
                                            context,
                                            if (enabled) "Quick Panic Wipe shown on Home" else "Quick Panic Wipe hidden from Home",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    switchModifier = Modifier.testTag("settings_show_home_panic_switch")
                                )

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                SettingSwitchRow(
                                    title = "Recent History Strip on Home",
                                    description = "Hidden on Start Browsing Home by default. Full Bookmarks & History manager remains accessible from the navigation bar.",
                                    checked = showHomeHistory,
                                    onCheckedChange = { enabled ->
                                        viewModel.setShowHomeHistory(enabled)
                                        Toast.makeText(
                                            context,
                                            if (enabled) "Recent History shown on Home" else "Recent History hidden from Home",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    switchModifier = Modifier.testTag("settings_show_home_history_switch")
                                )
                            }
                        }
                    }
                }
            }

            // =================================================================
            // SECTION 4 — ACCOUNT & CROSS-DEVICE SYNC
            // =================================================================
            if (activeSettingsSection == "all" || activeSettingsSection == "sync") {
                item(key = "settings_sec4_account_sync") {
                    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                        Text(
                            text = "Section 4 · Account & Cross-Device Sync",
                            color = silent.accentInfo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        CyberCard(
                            borderColor = if (isLoggedIn) silent.accentSuccess.copy(alpha = 0.55f) else silent.cardBorder,
                            backgroundColor = silent.cardBackground
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(
                                            imageVector = Icons.Default.ManageAccounts,
                                            contentDescription = "Account and cloud sync",
                                            tint = if (isLoggedIn) silent.accentSuccess else silent.accentInfo,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = if (isLoggedIn) {
                                                    userProfile.displayName.ifBlank { userProfile.email }
                                                } else {
                                                    "Silent Account & Cloud Sync"
                                                },
                                                color = silent.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = if (isLoggedIn) {
                                                    "2FA ${if (userProfile.twoFactorEnabled) "ON" else "OFF"} • ${userProfile.activeSessionsCount} active session(s)"
                                                } else {
                                                    "Sign in to sync Theme, Opt-In Feed, Bookmarks & Shields"
                                                },
                                                color = silent.textSecondary,
                                                fontSize = 10.sp
                                            )
                                        }
                                    }
                                    StatusBadge(
                                        text = when {
                                            isSyncing -> "SYNCING..."
                                            isLoggedIn -> "SYNCED"
                                            else -> "LOCAL ONLY"
                                        },
                                        color = when {
                                            isSyncing -> silent.accentInfo
                                            isLoggedIn -> silent.accentSuccess
                                            else -> silent.accentWarning
                                        },
                                        isActivePulse = isSyncing,
                                        modifier = Modifier.testTag("settings_sync_status_pill")
                                    )
                                }

                                val lastSyncFormatted = remember(lastSyncedEpochMs) {
                                    if (lastSyncedEpochMs > 0L) {
                                        SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(lastSyncedEpochMs))
                                    } else {
                                        "Not synced yet"
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(silent.screenBackground)
                                        .border(1.dp, silent.cardBorder, RoundedCornerShape(8.dp))
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Last Sync: $lastSyncFormatted",
                                            color = silent.textPrimary,
                                            fontSize = 11.sp,
                                            fontFamily = SilentMono
                                        )
                                        Text(
                                            text = syncStatusMessage?.takeIf { it.isNotBlank() } ?: "Timestamp conflict resolution ready",
                                            color = silent.textMuted,
                                            fontSize = 10.sp
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    StatusBadge(
                                        text = if (isSyncing) "SYNCING..." else lastSyncResolution.uppercase().replace('_', ' '),
                                        color = if (isSyncing || lastSyncResolution == "remote_newer") silent.accentInfo else silent.accentSuccess,
                                        isActivePulse = isSyncing,
                                        modifier = Modifier.testTag("settings_sync_resolution_pill")
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.navigateTo(ScreenDestination.ACCOUNT) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_account_portal_btn"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = silent.primaryButtonBackground,
                                            contentColor = silent.primaryButtonContent
                                        ),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.ManageAccounts, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isLoggedIn) "Profile & 2FA" else "Account Sign In",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    if (isLoggedIn) {
                                        OutlinedButton(
                                            onClick = { viewModel.syncAllData() },
                                            enabled = !isSyncing && !isUpdatingAccount,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_sync_now_btn"),
                                            border = BorderStroke(1.dp, silent.accentSuccess.copy(alpha = 0.7f)),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.Sync, contentDescription = null, tint = silent.accentSuccess, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (isSyncing) "Syncing..." else "Sync Now", color = silent.accentSuccess, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (isLoggedIn) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.pushSystemSettingsToCloud { _, msg ->
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            enabled = !isUpdatingAccount,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_cloud_sync_now_btn"),
                                            border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = silent.accentSuccess, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Push Settings", color = silent.secondaryButtonContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                viewModel.pullAndApplyCloudSettings { _, msg ->
                                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                                }
                                            },
                                            enabled = !isUpdatingAccount,
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_cloud_pull_btn"),
                                            border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Icon(Icons.Default.CloudDownload, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(5.dp))
                                            Text("Pull Remote", color = silent.secondaryButtonContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Encrypted Desktop Handoff QR Sync (Section 4 continued)
                item(key = "settings_sec4_qr_sync") {
                    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                        Text(
                            text = "Desktop QR Sync",
                            color = silent.accentInfo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.QrCode2,
                                            contentDescription = null,
                                            tint = silent.accentInfo,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = "Encrypted Desktop Handoff",
                                                color = silent.textPrimary,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Transfers ${bookmarks.size} saved bookmarks & active privacy shields via 5-min ephemeral AES-256-GCM QR.",
                                                color = silent.textSecondary,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    StatusBadge(text = "AES-256", color = silent.accentSuccess)
                                }

                                Button(
                                    onClick = {
                                        viewModel.generateQrSyncSession()
                                        showQrSyncDialog = true
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("settings_sync_via_qr_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.primaryButtonBackground,
                                        contentColor = silent.primaryButtonContent
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QrCode2,
                                        contentDescription = null,
                                        tint = silent.primaryButtonContent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Sync via QR (Generate Temporary Code)",
                                        color = silent.primaryButtonContent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // =================================================================
            // SECTION 3 — PRIVACY & SHIELD CONTROLS (VAULT CARD)
            // =================================================================
            if (activeSettingsSection == "all" || activeSettingsSection == "privacy") {
                item(key = "settings_sec3_vault") {
                    Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                        Text(
                            text = "Section 3 · Privacy & Shield Controls",
                            color = silent.accentInfo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )

                        Spacer(modifier = Modifier.height(6.dp))

                        Text(
                            text = "Password Vault & Autofill",
                            color = silent.textSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = SilentSans
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                SettingSwitchRow(
                                    title = "Biometric Vault Unlock",
                                    description = "Requires BiometricPrompt (fingerprint, face, or device PIN) to open the Password Vault (biometric_enabled).",
                                    checked = biometricEnabled,
                                    switchModifier = Modifier.testTag("settings_biometric_enabled_switch"),
                                    onCheckedChange = { targetEnabled ->
                                        val availability = BiometricVaultAuthenticator.checkAvailability(context)
                                        if (availability == BiometricAvailability.AVAILABLE) {
                                            BiometricVaultAuthenticator.authenticate(
                                                context = context,
                                                title = if (targetEnabled) "Enable Biometric Vault Unlock" else "Disable Biometric Vault Unlock",
                                                subtitle = "Verify identity to update biometric_enabled setting",
                                                onSuccess = {
                                                    viewModel.setBiometricEnabled(targetEnabled)
                                                    Toast.makeText(
                                                        context,
                                                        "Biometric Vault Unlock ${if (targetEnabled) "Enabled" else "Disabled"}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                },
                                                onError = { _, msg ->
                                                    Toast.makeText(context, "Authentication cancelled: $msg", Toast.LENGTH_SHORT).show()
                                                },
                                                onFailed = {
                                                    Toast.makeText(context, "Biometric unrecognized.", Toast.LENGTH_SHORT).show()
                                                },
                                                onUnavailable = {
                                                    viewModel.setBiometricEnabled(targetEnabled)
                                                }
                                            )
                                        } else {
                                            viewModel.setBiometricEnabled(targetEnabled)
                                            Toast.makeText(
                                                context,
                                                if (targetEnabled) {
                                                    "biometric_enabled enabled. Enroll fingerprint or PIN in Android Settings to enforce lock."
                                                } else {
                                                    "Biometric Vault Unlock Disabled"
                                                },
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                )

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                SettingSwitchRow(
                                    title = "Login Form Auto-Fill Engine",
                                    description = "Detects login fields and injects AES-256 GCM decrypted credentials cleanly.",
                                    checked = autofillEnabled,
                                    onCheckedChange = {
                                        viewModel.toggleAutofill(it)
                                        Toast.makeText(context, "Auto-Fill ${if (it) "Enabled" else "Disabled"}", Toast.LENGTH_SHORT).show()
                                    }
                                )

                                HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.VpnKey, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text("Encrypted Logins Stored", color = silent.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            Text("PBKDF2 + AES-256 GCM Local Store", color = silent.textMuted, fontSize = 10.sp)
                                        }
                                    }
                                    StatusBadge(text = "${passwords.size} SAVED", color = silent.accentSuccess)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { viewModel.navigateTo(ScreenDestination.PASSWORD_VAULT) },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_open_vault_button"),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = silent.primaryButtonBackground,
                                            contentColor = silent.primaryButtonContent
                                        ),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.VpnKey, contentDescription = null, tint = silent.primaryButtonContent, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Open Vault", color = silent.primaryButtonContent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }

                                    OutlinedButton(
                                        onClick = { showClearPasswordsDialog = true },
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_clear_passwords_button"),
                                        border = BorderStroke(1.dp, silent.accentError.copy(alpha = 0.7f)),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = silent.accentError, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Clear Vault", color = silent.accentError, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. REAL IP & PROXY ROUTING (Section 3 continued)
            if (activeSettingsSection == "all" || activeSettingsSection == "privacy") {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    Text(
                        text = "Proxy & Network Routing",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    CyberCard(
                    borderColor = if (proxySettings.isProxyEnabled) silent.badgeSuccessBorder else silent.cardBorder,
                    backgroundColor = silent.cardBackground
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Real Network & WebView Proxy Routing",
                                    color = silent.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Applies via AndroidX ProxyController (WebView) + OkHttp Socket Proxy. Encrypted credentials stored with AES-256 GCM.",
                                    color = silent.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            StatusBadge(
                                text = if (proxySettings.isProxyEnabled) proxySettings.mode.id.uppercase() else "DIRECT",
                                color = if (proxySettings.isProxyEnabled) silent.accentSuccess else silent.accentInfo
                            )
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                listOf(ProxyMode.DIRECT, ProxyMode.SYSTEM),
                                listOf(ProxyMode.HTTP, ProxyMode.HTTPS, ProxyMode.SOCKS5)
                            ).forEach { rowModes ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowModes.forEach { mode ->
                                        val isSelected = proxyModeInput == mode
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (isSelected) silent.chipSelectedBackground else silent.screenBackground)
                                                .border(
                                                    1.dp,
                                                    if (isSelected) silent.chipSelectedBorder else silent.cardBorder,
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .clickable {
                                                    proxyModeInput = mode
                                                    if (mode == ProxyMode.SOCKS5 && proxyPortInput == "8080") {
                                                        proxyPortInput = "1080"
                                                    } else if ((mode == ProxyMode.HTTP || mode == ProxyMode.HTTPS) && proxyPortInput == "1080") {
                                                        proxyPortInput = "8080"
                                                    }
                                                }
                                                .padding(horizontal = 6.dp, vertical = 10.dp)
                                                .testTag("proxy_mode_${mode.id}"),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = when (mode) {
                                                    ProxyMode.DIRECT -> "Direct"
                                                    ProxyMode.SYSTEM -> "System"
                                                    ProxyMode.HTTP -> "HTTP"
                                                    ProxyMode.HTTPS -> "HTTPS"
                                                    ProxyMode.SOCKS5 -> "SOCKS5"
                                                },
                                                color = if (isSelected) silent.chipSelectedContent else silent.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (proxyModeInput != ProxyMode.DIRECT && proxyModeInput != ProxyMode.SYSTEM) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = proxyHostInput,
                                    onValueChange = { proxyHostInput = it },
                                    label = { Text("Proxy Host / IP", fontSize = 11.sp) },
                                    placeholder = { Text("proxy.example.com", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.8f).testTag("proxy_host_input"),
                                    textStyle = TextStyle(color = silent.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = silent.accentSuccess,
                                        unfocusedBorderColor = silent.cardBorder,
                                        focusedContainerColor = silent.screenBackground,
                                        unfocusedContainerColor = silent.screenBackground
                                    )
                                )
                                OutlinedTextField(
                                    value = proxyPortInput,
                                    onValueChange = { next -> proxyPortInput = next.filter { ch -> ch.isDigit() }.take(5) },
                                    label = { Text("Port", fontSize = 11.sp) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f).testTag("proxy_port_input"),
                                    textStyle = TextStyle(color = silent.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = silent.accentSuccess,
                                        unfocusedBorderColor = silent.cardBorder,
                                        focusedContainerColor = silent.screenBackground,
                                        unfocusedContainerColor = silent.screenBackground
                                    )
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = proxyUserInput,
                                    onValueChange = { proxyUserInput = it },
                                    label = { Text("Username (opt.)", fontSize = 11.sp) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("proxy_user_input"),
                                    textStyle = TextStyle(color = silent.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = silent.accentSuccess,
                                        unfocusedBorderColor = silent.cardBorder,
                                        focusedContainerColor = silent.screenBackground,
                                        unfocusedContainerColor = silent.screenBackground
                                    )
                                )
                                OutlinedTextField(
                                    value = proxyPassInput,
                                    onValueChange = { proxyPassInput = it },
                                    label = { Text("Password (opt.)", fontSize = 11.sp) },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation(),
                                    modifier = Modifier.weight(1f).testTag("proxy_pass_input"),
                                    textStyle = TextStyle(color = silent.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = silent.accentSuccess,
                                        unfocusedBorderColor = silent.cardBorder,
                                        focusedContainerColor = silent.screenBackground,
                                        unfocusedContainerColor = silent.screenBackground
                                    )
                                )
                            }

                            OutlinedTextField(
                                value = proxyBypassInput,
                                onValueChange = { proxyBypassInput = it },
                                label = { Text("Bypass Hosts (comma-separated)", fontSize = 11.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("proxy_bypass_input"),
                                textStyle = TextStyle(color = silent.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = silent.accentSuccess,
                                    unfocusedBorderColor = silent.cardBorder,
                                    focusedContainerColor = silent.screenBackground,
                                    unfocusedContainerColor = silent.screenBackground
                                )
                            )
                        }

                        if (!proxyApplyMessage.isNullOrBlank()) {
                            Text(
                                text = proxyApplyMessage ?: "",
                                color = silent.accentSuccess,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val parsedPort = proxyPortInput.toIntOrNull()
                                        ?: if (proxyModeInput == ProxyMode.SOCKS5) 1080 else 8080
                                    if (proxyModeInput != ProxyMode.DIRECT && proxyModeInput != ProxyMode.SYSTEM && proxyHostInput.isBlank()) {
                                        Toast.makeText(context, "Enter a proxy host/IP or select Direct/System mode.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        viewModel.updateProxyConfiguration(
                                            mode = proxyModeInput,
                                            host = proxyHostInput,
                                            port = parsedPort,
                                            username = proxyUserInput,
                                            password = proxyPassInput,
                                            bypassList = proxyBypassInput
                                        )
                                        Toast.makeText(context, "Proxy routing updated (${proxyModeInput.label})", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_apply_proxy_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = silent.primaryButtonBackground,
                                    contentColor = silent.primaryButtonContent
                                ),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Apply Routing", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    val parsedPort = proxyPortInput.toIntOrNull()
                                        ?: if (proxyModeInput == ProxyMode.SOCKS5) 1080 else 8080
                                    viewModel.testIpAndProxyConnection(
                                        ProxySettings(
                                            mode = proxyModeInput,
                                            host = proxyHostInput,
                                            port = parsedPort,
                                            username = proxyUserInput,
                                            password = proxyPassInput,
                                            bypassList = proxyBypassInput
                                        )
                                    )
                                },
                                enabled = !isTestingNetwork,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_test_proxy_button"),
                                border = BorderStroke(1.dp, silent.accentInfo),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                if (isTestingNetwork) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = silent.accentInfo)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Testing...", color = silent.accentInfo, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Test IP & Proxy", color = silent.accentInfo, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        networkCheckResult?.let { diag ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(silent.screenBackground)
                                    .border(
                                        1.dp,
                                        if (diag.reachable) silent.badgeSuccessBorder else silent.accentError.copy(alpha = 0.6f),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(10.dp)
                                    .testTag("settings_network_diagnostic_card"),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (diag.reachable) "LIVE NETWORK DIAGNOSTIC" else "CONNECTION FAILED",
                                        color = if (diag.reachable) silent.accentSuccess else silent.accentError,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "${diag.latencyMs} ms",
                                        color = silent.textMuted,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                val geoParts = listOfNotNull(diag.city, diag.country).joinToString(", ")
                                Text(
                                    text = "Public IP: ${diag.publicIp}" + (if (geoParts.isNotBlank()) " ($geoParts)" else ""),
                                    color = silent.textPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "Route: ${diag.proxyEndpoint} • TLS: ${diag.tlsProtocol}",
                                    color = silent.textSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "Headers: DNT=${diag.dntHeader} • Sec-GPC=${diag.secGpcHeader}" +
                                        (diag.isp?.let { " • ISP: $it" } ?: "") +
                                        (if (diag.source.isNotBlank() && diag.source != "none") " • ${diag.source}" else ""),
                                    color = silent.accentInfo,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                if (!diag.errorMessage.isNullOrBlank()) {
                                    Text(
                                        text = diag.errorMessage,
                                        color = silent.accentError,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }

            // 4.5. PRIVACY PRESETS & HEADER ENFORCEMENT
            item {
                CyberCard(
                    modifier = Modifier.widthIn(max = 720.dp),
                    borderColor = if (shieldedIpEnabled) silent.badgeSuccessBorder else silent.cardBorder,
                    backgroundColor = silent.cardBackground
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SettingSwitchRow(
                            title = "WebRTC Leak Guard & Relay Profile",
                            description = "Enforces relay-only WebRTC ICE & header hardening alongside configured proxy routing.",
                            checked = shieldedIpEnabled,
                            onCheckedChange = {
                                viewModel.toggleShieldedIp(it)
                                Toast.makeText(context, "Privacy Leak Guard ${if (it) "Enabled" else "Disabled"}", Toast.LENGTH_SHORT).show()
                            }
                        )
                        if (shieldedIpEnabled) {
                            Text(
                                text = "Selected Relay Profile: ${activeRelayNode.flag} ${activeRelayNode.location} (${activeRelayNode.protocol})",
                                color = silent.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = SilentMono
                            )
                        }
                    }
                }
            }

            // 5. PRIVATE BROWSING (INCOGNITO) CONTROLS
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    Text(
                        text = "Private Browsing",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingSwitchRow(
                            title = "Always Incognito Mode",
                            description = "Opens all new tabs in private mode by default. History and form data are never recorded to disk.",
                            checked = alwaysIncognito,
                            onCheckedChange = {
                                viewModel.toggleAlwaysIncognito(it)
                                Toast.makeText(context, "Always Incognito ${if (it) "Active" else "Disabled"}", Toast.LENGTH_SHORT).show()
                            }
                        )

                        HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                        SettingSwitchRow(
                            title = "Auto-Purge on Tab Closure",
                            description = "Automatically destroys session cookies, local web cache, and authentication tokens whenever an individual tab is closed.",
                            checked = autoPurgeOnTabClosure,
                            onCheckedChange = {
                                viewModel.toggleAutoPurgeOnTabClosure(it)
                                Toast.makeText(context, "Tab Auto-Purge ${if (it) "Active" else "Disabled"}", Toast.LENGTH_SHORT).show()
                            }
                        )
                    }
                }
                }
            }

            // 6. BROWSER EXTENSIONS & USERSCRIPTS HUB
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    Text(
                        text = "Extensions & Userscripts",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Extension, contentDescription = null, tint = silent.accentWarning, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("WebExtension Runtime Engine", color = silent.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    val activeCount = extensions.count { it.isEnabled }
                                    Text("$activeCount active / ${extensions.size} installed", color = silent.textMuted, fontSize = 10.sp)
                                }
                            }
                            StatusBadge(text = "COMPATIBLE", color = silent.accentWarning)
                        }

                        Button(
                            onClick = { viewModel.navigateTo(ScreenDestination.EXTENSIONS) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = silent.secondaryButtonBackground,
                                contentColor = silent.secondaryButtonContent
                            ),
                            border = BorderStroke(1.dp, silent.accentWarning),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Extension, contentDescription = null, tint = silent.accentWarning, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Manage Installed Extensions & Scripts", color = silent.secondaryButtonContent, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    }
                }
                }
            }

            // 7. ACTIVE PRIVACY, ANTI-SCAM & DNT:1 MATRIX
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    Text(
                        text = "Privacy & Tracker Shields",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        SettingSwitchRow(
                            title = "Network Do Not Track (DNT: 1) Interceptor",
                            description = "Automatically appends 'DNT: 1' & 'Sec-GPC: 1' to outgoing traffic ($dntHeadersSent intercepted).",
                            checked = doNotTrackEnabled,
                            onCheckedChange = { viewModel.toggleDoNotTrack(it) }
                        )

                        HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                        SettingSwitchRow(
                            title = "Anti-Scammer, Phishing & Bot Attack Shield",
                            description = "Blocks suspicious homograph phishing URLs, cryptominers, and bot telemetry payloads.",
                            checked = antiScamEnabled,
                            onCheckedChange = { viewModel.toggleAntiScamProtection(it) }
                        )

                        HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                        SettingSwitchRow(
                            title = "Ad & Telemetry Blocker",
                            description = "Intercepts tracking beacons, analytics scripts, and ads before connection.",
                            checked = adblockEnabled,
                            onCheckedChange = { viewModel.toggleAdblock(it) }
                        )

                        HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                        SettingSwitchRow(
                            title = "Canvas, WebGL & WebRTC Poisoning",
                            description = "Injects undetectable noise and masks WebRTC leaks to defeat browser fingerprinting.",
                            checked = fingerprintShieldEnabled,
                            onCheckedChange = { viewModel.toggleFingerprintShield(it) }
                        )

                        HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                        SettingSwitchRow(
                            title = "HTTPS Everywhere",
                            description = "Automatically upgrades unencrypted HTTP requests to encrypted HTTPS.",
                            checked = httpsEverywhereEnabled,
                            onCheckedChange = { viewModel.toggleHttpsEverywhere(it) }
                        )

                        HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                        SettingSwitchRow(
                            title = "Block Third-Party Cookies",
                            description = "Isolates site cookie jars to prevent cross-site identity tracking.",
                            checked = thirdPartyCookiesBlocked,
                            onCheckedChange = { viewModel.toggleThirdPartyCookies(it) }
                        )

                        HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                        SettingSwitchRow(
                            title = "JavaScript Execution",
                            description = "Controls dynamic web scripts. Disable for high-security, text-only HTML viewing.",
                            checked = javascriptEnabled,
                            onCheckedChange = { viewModel.toggleJavascript(it) }
                        )
                    }
                }
                }
            }

            // 7.5. PRIVACY ENGINE PROFILE PRESETS
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    Text(
                        text = "Privacy Engine Profile",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        EngineMode.entries.forEach { mode ->
                            val isSelected = engineMode == mode
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSelected) silent.chipSelectedBackground else silent.screenBackground)
                                    .border(
                                        1.dp,
                                        if (isSelected) silent.chipSelectedBorder else silent.cardBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable {
                                        viewModel.setEngineMode(mode)
                                        Toast.makeText(context, "Privacy Engine: ${mode.title}", Toast.LENGTH_SHORT).show()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("settings_engine_mode_${mode.name.lowercase()}"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.title,
                                        color = if (isSelected) silent.chipSelectedContent else silent.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = mode.subtitle,
                                        color = silent.textMuted,
                                        fontSize = 10.sp
                                    )
                                }
                                StatusBadge(
                                    text = if (isSelected) "ACTIVE" else mode.badge,
                                    color = if (isSelected) silent.accentSuccess else silent.accentInfo
                                )
                            }
                        }
                    }
                }
                }
            }

            // 8. PRIVACY & IDENTITY PROFILES + USER AGENT EMULATION
            item(key = "identity_user_agent_section") {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Privacy & Identity Profiles",
                            color = silent.accentInfo,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )
                        TextButton(
                            onClick = { viewModel.navigateTo(ScreenDestination.WORKSPACE_HUB) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .testTag("settings_open_workspace_profiles_btn")
                        ) {
                            Text(
                                text = "Manage Profiles",
                                color = silent.accentInfo,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = SilentSans
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // Active Workspace Identity Profile selector
                        val currentProfileId = activeTab?.profileId ?: activeWorkspaceProfileId
                        val currentDeviceMode = activeTab?.deviceMode ?: com.example.model.TabDeviceMode.MOBILE_ANDROID
                        val profileChoices: List<Pair<String, String>> = if (isolatedProfiles.isNotEmpty()) {
                            isolatedProfiles.map { it.id to it.name }
                        } else {
                            listOf("default" to "Primary Isolated Identity")
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Active Identity Profile",
                                color = silent.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = SilentSans
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                profileChoices.forEach { (profileId, profileName) ->
                                    val isSelected = profileId == currentProfileId
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isSelected) silent.chipSelectedBackground else silent.screenBackground,
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) silent.chipSelectedBorder else silent.cardBorder
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 42.dp)
                                            .clickable {
                                                viewModel.selectActiveWorkspaceProfile(profileId)
                                                Toast.makeText(
                                                    context,
                                                    "Active identity: $profileName",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            .testTag("settings_identity_profile_$profileId")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.VerifiedUser,
                                                contentDescription = null,
                                                tint = if (isSelected) silent.chipSelectedContent else silent.textMuted,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = profileName,
                                                color = if (isSelected) silent.chipSelectedContent else silent.textPrimary,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                fontFamily = SilentSans,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Device / User-Agent Emulation (Android, iPhone/iOS, Desktop)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Device / User-Agent Emulation (Active & New Tabs)",
                                color = silent.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = SilentSans
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    com.example.model.TabDeviceMode.MOBILE_ANDROID to "Android",
                                    com.example.model.TabDeviceMode.MOBILE_IOS to "iPhone / iOS",
                                    com.example.model.TabDeviceMode.DESKTOP_WINDOWS to "Desktop"
                                ).forEach { (mode, label) ->
                                    val isSelected = if (mode == com.example.model.TabDeviceMode.DESKTOP_WINDOWS) {
                                        !currentDeviceMode.isMobile
                                    } else {
                                        currentDeviceMode == mode
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (isSelected) silent.chipSelectedBackground else silent.screenBackground)
                                            .border(
                                                1.dp,
                                                if (isSelected) silent.chipSelectedBorder else silent.cardBorder,
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                viewModel.switchActiveTabDeviceMode(mode)
                                                Toast.makeText(
                                                    context,
                                                    "Device emulation: $label",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            .padding(horizontal = 8.dp, vertical = 10.dp)
                                            .testTag("settings_device_mode_${mode.storageKey}"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            color = if (isSelected) silent.chipSelectedContent else silent.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            fontFamily = SilentSans,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                        IdentitySpooferSection(
                            state = identityState,
                            onSelectProfile = { profileId ->
                                viewModel.selectSpoofProfile(profileId, activity)
                                val title = SpoofProfileCatalog.byId(profileId).title
                                Toast.makeText(context, "Identity switched to $title", Toast.LENGTH_SHORT).show()
                            },
                            onSelectRotation = { mode ->
                                viewModel.setRotationMode(mode, activity)
                                Toast.makeText(context, "Orientation: ${mode.label}", Toast.LENGTH_SHORT).show()
                            },
                            onUpdateCustomUserAgent = { customUa ->
                                viewModel.setCustomUserAgent(customUa, activity)
                                Toast.makeText(context, "Custom User-Agent applied", Toast.LENGTH_SHORT).show()
                            }
                        )

                        HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                        // Active Resolved User-Agent Preview
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(silent.screenBackground)
                                .border(1.dp, silent.cardBorder, RoundedCornerShape(8.dp))
                                .padding(10.dp)
                                .testTag("settings_active_user_agent_banner"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Active User-Agent (${selectedUserAgent})",
                                    color = silent.textSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                StatusBadge(
                                    text = if (identityState.activeProfileId == SpoofProfileId.IPHONE_SAFARI) {
                                        "SAFARI ENGINE"
                                    } else {
                                        identityState.activeProfileId.storageKey.uppercase()
                                    },
                                    color = silent.accentSuccess
                                )
                            }
                            Text(
                                text = viewModel.getUserAgentString(activeTab),
                                color = silent.textMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                        SettingSwitchRow(
                            title = "Auto-Apply Profile Orientation",
                            description = "Off by default so Global Rotate follows your device's system rotation setting across all profiles.",
                            checked = identityState.lockRotationOnApply,
                            onCheckedChange = { enabled ->
                                viewModel.setLockRotationOnApply(enabled, activity)
                            },
                            switchModifier = Modifier.testTag("settings_profile_rotation_lock_switch")
                        )

                        if (identityState.activeProfileId == SpoofProfileId.IPHONE_SAFARI) {
                            HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(silent.screenBackground)
                                    .border(1.dp, silent.accentInfo.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .padding(12.dp)
                                    .testTag("safari_system_settings_card"),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "iPhone Safari Engine & ITP",
                                        color = silent.accentInfo,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SilentSans
                                    )
                                    StatusBadge(text = "iOS 18.1 ACTIVE", color = silent.accentSuccess)
                                }

                                SettingSwitchRow(
                                    title = "Prevent Cross-Site Tracking (ITP)",
                                    description = "Blocks third-party cookies and cross-site tracker scripts like Safari ITP.",
                                    checked = thirdPartyCookiesBlocked && adblockEnabled,
                                    onCheckedChange = { enabled ->
                                        viewModel.toggleItpCrossSiteTracking(enabled)
                                    },
                                    switchModifier = Modifier.testTag("safari_itp_switch")
                                )

                                SettingSwitchRow(
                                    title = "Hide IP Address from Trackers",
                                    description = "Routes requests through Silent Relay Shield (${activeRelayNode.virtualIp}).",
                                    checked = shieldedIpEnabled,
                                    onCheckedChange = { enabled ->
                                        viewModel.toggleShieldedIp(enabled)
                                    },
                                    switchModifier = Modifier.testTag("safari_hide_ip_switch")
                                )

                                SettingSwitchRow(
                                    title = "Block Pop-ups",
                                    description = "Suppresses uninitiated JavaScript window.open pop-ups.",
                                    checked = blockPopupsEnabled,
                                    onCheckedChange = { enabled ->
                                        viewModel.toggleBlockPopups(enabled)
                                    },
                                    switchModifier = Modifier.testTag("safari_block_popups_switch")
                                )

                                SettingSwitchRow(
                                    title = "Fraudulent Website Warning",
                                    description = "Enables Chromium Safe Browsing & phishing URL blocking.",
                                    checked = antiScamEnabled,
                                    onCheckedChange = { enabled ->
                                        viewModel.toggleAntiScamProtection(enabled)
                                    },
                                    switchModifier = Modifier.testTag("safari_fraud_warning_switch")
                                )

                                SettingSwitchRow(
                                    title = "Request Desktop Website (Active Tab)",
                                    description = "Switches active tab between Mobile iOS 18.1 and macOS Desktop Safari 18.1.",
                                    checked = activeTab?.requestDesktopSite == true,
                                    onCheckedChange = { enabled ->
                                        viewModel.setActiveTabDesktopSite(enabled)
                                    },
                                    switchModifier = Modifier.testTag("safari_request_desktop_switch")
                                )

                                OutlinedButton(
                                    onClick = { viewModel.navigateTo(ScreenDestination.EXTENSIONS) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("safari_content_blockers_button"),
                                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Extension,
                                        contentDescription = null,
                                        tint = silent.accentInfo,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Content Blockers & Extensions",
                                        color = silent.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
                }
            }
            }

            // =================================================================
            // SECTION 5 — SYSTEM, PERMISSIONS & ABOUT
            // =================================================================
            if (activeSettingsSection == "all" || activeSettingsSection == "system") {
            // 9. SYSTEM PERMISSIONS & GOVERNANCE CHECKS
            item(key = "settings_sec5_permissions") {
                val systemPerms by viewModel.systemPermissionState.collectAsState()
                val defaultBrowserLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.StartActivityForResult()
                ) {
                    viewModel.refreshSystemPermissions()
                }
                val notifPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    viewModel.refreshSystemPermissions()
                    if (!granted) {
                        viewModel.openNotificationSettings(context)
                    }
                }

                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    Text(
                        text = "Section 5 · System, Permissions & About",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    CyberCard(borderColor = silent.accentSuccess.copy(alpha = 0.5f), backgroundColor = silent.cardBackground) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            // 1. Default Browser App row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Security,
                                        contentDescription = "Default Browser App",
                                        tint = if (systemPerms.isDefaultBrowser) Color(0xFF16A34A) else Color(0xFFD97706),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "Default Browser App",
                                            color = silent.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans
                                        )
                                        Text(
                                            text = if (systemPerms.isDefaultBrowser) "Silent Browser handles web links" else "Open web links in Silent Browser",
                                            color = silent.textMuted,
                                            fontSize = 11.sp,
                                            fontFamily = SilentSans
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (systemPerms.isDefaultBrowser) Color(0xFF16A34A).copy(alpha = 0.12f) else Color(0xFFD97706).copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, if (systemPerms.isDefaultBrowser) Color(0xFF16A34A) else Color(0xFFD97706))
                                    ) {
                                        Text(
                                            text = if (systemPerms.isDefaultBrowser) "Default" else "Not Default",
                                            color = if (systemPerms.isDefaultBrowser) Color(0xFF16A34A) else Color(0xFFD97706),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            runCatching {
                                                defaultBrowserLauncher.launch(
                                                    SystemPermissionHelper.createRequestDefaultBrowserIntent(context)
                                                )
                                            }.onFailure {
                                                viewModel.openDefaultBrowserSettings(context)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = silent.primaryButtonBackground,
                                            contentColor = silent.primaryButtonContent
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 38.dp)
                                            .testTag("settings_set_default_browser_btn")
                                    ) {
                                        Text(
                                            text = "Set Default",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = silent.cardBorder)

                            // 2. System Notifications row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Notifications,
                                        contentDescription = "System Notifications",
                                        tint = if (systemPerms.areNotificationsEnabled) Color(0xFF16A34A) else Color(0xFFD97706),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "System Notifications",
                                            color = silent.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans
                                        )
                                        Text(
                                            text = "Download alerts & privacy warnings",
                                            color = silent.textMuted,
                                            fontSize = 11.sp,
                                            fontFamily = SilentSans
                                        )
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (systemPerms.areNotificationsEnabled) Color(0xFF16A34A).copy(alpha = 0.12f) else Color(0xFFD97706).copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, if (systemPerms.areNotificationsEnabled) Color(0xFF16A34A) else Color(0xFFD97706))
                                    ) {
                                        Text(
                                            text = if (systemPerms.areNotificationsEnabled) "Enabled" else "Disabled",
                                            color = if (systemPerms.areNotificationsEnabled) Color(0xFF16A34A) else Color(0xFFD97706),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            if (!systemPerms.areNotificationsEnabled) {
                                                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                                    notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                                                } else {
                                                    viewModel.openNotificationSettings(context)
                                                }
                                            } else {
                                                viewModel.openNotificationSettings(context)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = silent.primaryButtonBackground,
                                            contentColor = silent.primaryButtonContent
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .heightIn(min = 38.dp)
                                            .testTag("settings_notifications_action_btn")
                                    ) {
                                        Text(
                                            text = if (!systemPerms.areNotificationsEnabled) "Allow" else "Manage",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = silent.cardBorder)

                            // 3. System App Info & Device Permissions row (Camera, Mic, Location, Biometric)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_system_permissions_row"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Android App Info & Hardware Access",
                                        color = silent.textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SilentSans
                                    )
                                    val capSummary = buildString {
                                        append("API ${systemPerms.androidApiLevel} • ")
                                        append("Cam: ${if (systemPerms.cameraGranted) "On" else "Off"} • ")
                                        append("Mic: ${if (systemPerms.audioGranted) "On" else "Off"} • ")
                                        append("Loc: ${if (systemPerms.locationGranted) "On" else "Off"}")
                                    }
                                    Text(
                                        text = capSummary,
                                        color = silent.textMuted,
                                        fontSize = 11.sp,
                                        fontFamily = SilentSans
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = { viewModel.openAppSystemSettings(context) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.secondaryButtonBackground,
                                        contentColor = silent.secondaryButtonContent
                                    ),
                                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .testTag("settings_open_app_info_btn")
                                ) {
                                    Text(
                                        text = "App Info",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SilentSans
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.navigateTo(ScreenDestination.LEGAL) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_legal_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.secondaryButtonBackground,
                                        contentColor = silent.secondaryButtonContent
                                    ),
                                    border = BorderStroke(1.dp, CyberPurple.copy(alpha = 0.6f)),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.Gavel, contentDescription = null, tint = CyberPurple, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Legal & Policy", color = silent.secondaryButtonContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }

                                Button(
                                    onClick = { viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("settings_privacy_dash_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.secondaryButtonBackground,
                                        contentColor = silent.secondaryButtonContent
                                    ),
                                    border = BorderStroke(1.dp, silent.accentSuccess.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Icon(Icons.Default.PrivacyTip, contentDescription = null, tint = silent.accentSuccess, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Privacy HUD", color = silent.secondaryButtonContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = { viewModel.openOnboardingGate() },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_permissions_onboarding_btn"),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = silent.secondaryButtonBackground,
                                    contentColor = silent.secondaryButtonContent
                                ),
                                border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Review Permissions & Onboarding", color = silent.secondaryButtonContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }

                            val productionReady = doNotTrackEnabled && antiScamEnabled && adblockEnabled
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(silent.chipDefaultBackground)
                                    .border(
                                        1.dp,
                                        if (productionReady) silent.badgeSuccessBorder else silent.badgeWarningBorder,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { viewModel.openSetupWizard() }
                                    .padding(10.dp)
                                    .testTag("settings_setup_wizard_row"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = if (productionReady) silent.accentSuccess else silent.accentWarning,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = if (productionReady) "Production Security Profile Active" else "Custom Security Profile",
                                            color = silent.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Panic Wipe armed • Tap to calibrate search & shield profile",
                                            color = silent.textSecondary,
                                            fontSize = 10.sp
                                        )
                                    }
                                }
                                StatusBadge(
                                    text = if (productionReady) "ACTIVE" else "CUSTOM",
                                    color = if (productionReady) silent.accentSuccess else silent.accentWarning
                                )
                            }
                        }
                    }
                }
            }

            // 10. DATA, CACHE & STORAGE MANAGEMENT
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    Text(
                        text = "Browsing Data & Cleaners",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(silent.screenBackground)
                                .border(1.dp, silent.cardBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.clearBrowsingCache(context)
                                    Toast.makeText(context, "Web cache and DOM storage cleared!", Toast.LENGTH_SHORT).show()
                                }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CleaningServices, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Clear Web Cache & DOM Storage", color = silent.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Frees internal cached web assets", color = silent.textMuted, fontSize = 10.sp)
                                }
                            }
                            Text("Clear", color = silent.accentInfo, fontSize = 12.sp, fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(silent.screenBackground)
                                .border(1.dp, silent.cardBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.clearCookies()
                                    Toast.makeText(context, "Cookies and active sessions wiped!", Toast.LENGTH_SHORT).show()
                                }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Cookie, contentDescription = null, tint = silent.accentWarning, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Clear Cookies & Session Tokens", color = silent.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Signs out of all web logins", color = silent.textMuted, fontSize = 10.sp)
                                }
                            }
                            Text("Wipe", color = silent.accentWarning, fontSize = 12.sp, fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(silent.screenBackground)
                                .border(1.dp, silent.cardBorder, RoundedCornerShape(8.dp))
                                .clickable { showClearHistoryDialog = true }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = silent.accentError, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Clear Browsing History", color = silent.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Deletes all visited page records", color = silent.textMuted, fontSize = 10.sp)
                                }
                            }
                            Text("Delete", color = silent.accentError, fontSize = 12.sp, fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(silent.screenBackground)
                                .border(1.dp, silent.cardBorder, RoundedCornerShape(8.dp))
                                .clickable { showClearBookmarksDialog = true }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.BookmarkRemove, contentDescription = null, tint = CyberPurple, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Clear Saved Bookmarks", color = silent.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Removes all organized folder bookmarks", color = silent.textMuted, fontSize = 10.sp)
                                }
                            }
                            Text("Delete", color = CyberPurple, fontSize = 12.sp, fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                }
            }
            }

            // 11. PANIC WIPE PROXIMITY SENSOR TRIGGER (Section 3)
            if (activeSettingsSection == "all" || activeSettingsSection == "privacy") {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Panic Wipe",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans
                    )

                    CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            SettingSwitchRow(
                                title = "Panic Wipe",
                                description = "Automatically triggers Panic Wipe when the proximity sensor is covered or the device is held face-down, clearing tabs, cookies, site storage, and history.",
                                checked = proximityPanicEnabled,
                                onCheckedChange = {
                                    viewModel.toggleProximityPanic(it)
                                    Toast.makeText(
                                        context,
                                        "Panic Wipe proximity trigger ${if (it) "enabled" else "disabled"}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                switchModifier = Modifier.testTag("settings_proximity_panic_switch")
                            )
                        }
                    }

                    Button(
                        onClick = { showPanicDialog = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("settings_panic_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = silent.panicArmedBackground,
                            contentColor = silent.panicArmedContent
                        ),
                        border = BorderStroke(1.dp, silent.panicArmedBackground),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Trigger Panic Wipe",
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans,
                            fontSize = 13.sp
                        )
                    }
                }
            }
            }

            // 12. ABOUT, RESET DEFAULTS & PORTAL SUPPORT SECTION (Section 5 continued)
            if (activeSettingsSection == "all" || activeSettingsSection == "system") {
            item {
                Column(modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)) {
                    Text(
                        text = "About, Diagnostics & Reset",
                        color = silent.accentInfo,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Silent Browser v0.8.0 (Android ${BuildConfig.VERSION_NAME})",
                                    color = silent.accentSuccess,
                                    fontSize = 14.sp,
                                    fontFamily = SilentSans,
                                    fontWeight = FontWeight.Bold
                                )
                                StatusBadge(text = "Active", color = silent.accentSuccess)
                            }

                            RoadmapMilestoneRow("Phase 1 — Core Stealth & Shielded IP", "Relay routing headers, DNT: 1 interceptor, Incognito auto-purge", "Active", silent.accentSuccess)
                            RoadmapMilestoneRow("Phase 2 — Encrypted Vault & Extensions", "AES-256 GCM Password Manager, WebExtension runtime, Bookmarks SQLite", "Active", silent.accentSuccess)
                            RoadmapMilestoneRow("Phase 3 — Anti-Scam & Bot Defense", "Phishing guard, Canvas/WebGL noise, WebRTC leak prevention", "Active", silent.accentInfo)
                            RoadmapMilestoneRow("Phase 4 — Cross-Device Timestamp Sync", "Local-first conflict resolution, OpenSearch XML & encrypted QR sync", "Active", silent.accentSuccess)

                            HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.navigateTo(ScreenDestination.DEVOPS_CENTER) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.primaryButtonBackground,
                                        contentColor = silent.primaryButtonContent
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = silent.primaryButtonContent, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("Sync Diagnostics", color = silent.primaryButtonContent, fontFamily = SilentSans, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }

                                Button(
                                    onClick = { viewModel.navigateTo(ScreenDestination.ABOUT) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.secondaryButtonBackground,
                                        contentColor = silent.secondaryButtonContent
                                    ),
                                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Info, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text("About", color = silent.secondaryButtonContent, fontFamily = SilentSans, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }

                            HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Publisher:", color = silent.textSecondary, fontSize = 12.sp, fontFamily = SilentSans)
                                Text("Silent Bot LLC", color = silent.textPrimary, fontSize = 12.sp, fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Publish Portal:", color = silent.textSecondary, fontSize = 12.sp, fontFamily = SilentSans)
                                Text("browser.silentbot.online", color = silent.accentSuccess, fontSize = 12.sp, fontFamily = SilentMono)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.openSupportEmail(context) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.secondaryButtonBackground,
                                        contentColor = silent.secondaryButtonContent
                                    ),
                                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Email, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Email Support", color = silent.secondaryButtonContent, fontFamily = SilentSans, fontSize = 12.sp)
                                }

                                Button(
                                    onClick = { viewModel.callSupportPhone(context) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.secondaryButtonBackground,
                                        contentColor = silent.secondaryButtonContent
                                    ),
                                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Phone, contentDescription = null, tint = silent.accentSuccess, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Call Hotline", color = silent.secondaryButtonContent, fontFamily = SilentSans, fontSize = 12.sp)
                                }
                            }

                            HorizontalDivider(color = silent.cardBorder, thickness = 0.5.dp)

                            OutlinedButton(
                                onClick = {
                                    crashDiagnosticsText = SilentBrowserApplication.readLastCrashReport(context)
                                    showCrashDiagnosticsDialog = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_crash_diagnostics_btn"),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = silent.secondaryButtonBackground,
                                    contentColor = silent.secondaryButtonContent
                                ),
                                border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Article, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Device & Crash Diagnostics",
                                    color = silent.secondaryButtonContent,
                                    fontFamily = SilentSans,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }

                            OutlinedButton(
                                onClick = { showResetDefaultsDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_reset_defaults_btn"),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = silent.secondaryButtonBackground,
                                    contentColor = silent.accentError
                                ),
                                border = BorderStroke(1.dp, silent.accentError.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.RestartAlt, contentDescription = null, tint = silent.accentError, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Reset All Settings to Default",
                                    color = silent.accentError,
                                    fontFamily = SilentSans,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    if (showCrashDiagnosticsDialog) {
        val currentSystemPerms = remember { SystemPermissionHelper.getSnapshot(context) }
        AlertDialog(
            onDismissRequest = { showCrashDiagnosticsDialog = false },
            containerColor = silent.cardBackground,
            title = {
                Text(
                    text = "Device & Crash Diagnostics",
                    color = silent.textPrimary,
                    fontFamily = SilentSans,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("settings_crash_diagnostics_dialog_title")
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Build v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) • Android API ${currentSystemPerms.androidApiLevel} • ${SearchEngine.entries.size} Engines • ${extensions.size} Extensions",
                        color = silent.accentInfo,
                        fontSize = 11.sp,
                        fontFamily = SilentMono
                    )
                    Text(
                        text = crashDiagnosticsText ?: "No recorded uncaught crashes. CrashGuard & WebView renderer recovery active.",
                        color = silent.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = SilentMono
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showCrashDiagnosticsDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.primaryButtonBackground,
                        contentColor = silent.primaryButtonContent
                    )
                ) {
                    Text("Close", fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                if (crashDiagnosticsText != null) {
                    TextButton(
                        onClick = {
                            SilentBrowserApplication.clearCrashReports(context)
                            crashDiagnosticsText = null
                            Toast.makeText(context, "Crash diagnostics cleared.", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("settings_clear_crash_log_btn")
                    ) {
                        Text("Clear Logs", color = silent.accentError, fontFamily = SilentSans)
                    }
                }
            }
        )
    }

    if (showResetDefaultsDialog) {
        AlertDialog(
            onDismissRequest = { showResetDefaultsDialog = false },
            containerColor = silent.cardBackground,
            title = {
                Text(
                    text = "Reset All Settings to Default?",
                    color = silent.accentError,
                    fontFamily = SilentSans,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "This restores White Theme, Silent Multi-Engine Home startup, Hidden News Feed, Hidden Home Panic Wipe & History, and all default privacy shields without deleting your saved Password Vault.",
                    color = silent.textSecondary,
                    fontFamily = SilentSans
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetAllSettings()
                        showResetDefaultsDialog = false
                        Toast.makeText(context, "All settings reset to v0.8.0 defaults.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("settings_reset_defaults_confirm_btn"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.panicArmedBackground,
                        contentColor = silent.panicArmedContent
                    )
                ) {
                    Text("Reset Defaults", fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDefaultsDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = silent.textSecondary, fontFamily = SilentSans)
                }
            }
        )
    }

    if (showSetupWizardModal) {
        SecuritySetupWizardDialog(
            viewModel = viewModel,
            onDismiss = { viewModel.dismissSetupWizard() }
        )
    }

    if (showQrSyncDialog) {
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
            onDismiss = {
                showQrSyncDialog = false
                viewModel.clearQrSyncImportPreview()
                viewModel.invalidateQrSyncSession("QR Sync modal closed.")
            },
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

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = silent.cardBackground,
            title = { Text("Clear Browsing History?", color = silent.accentError, fontFamily = SilentSans, fontWeight = FontWeight.Bold) },
            text = { Text("This will permanently remove all visited page URLs and timestamps from your device.", color = silent.textSecondary, fontFamily = SilentSans) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearHistory()
                        showClearHistoryDialog = false
                        Toast.makeText(context, "History cleared.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = silent.panicArmedBackground, contentColor = silent.panicArmedContent)
                ) {
                    Text("Clear All", fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearHistoryDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = silent.textSecondary, fontFamily = SilentSans)
                }
            }
        )
    }

    if (showClearBookmarksDialog) {
        AlertDialog(
            onDismissRequest = { showClearBookmarksDialog = false },
            containerColor = silent.cardBackground,
            title = { Text("Delete All Bookmarks?", color = silent.accentError, fontFamily = SilentSans, fontWeight = FontWeight.Bold) },
            text = { Text("All saved bookmarks and custom folders will be deleted permanently.", color = silent.textSecondary, fontFamily = SilentSans) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllBookmarks()
                        showClearBookmarksDialog = false
                        Toast.makeText(context, "Bookmarks deleted.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = silent.panicArmedBackground, contentColor = silent.panicArmedContent)
                ) {
                    Text("Delete All", fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearBookmarksDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = silent.textSecondary, fontFamily = SilentSans)
                }
            }
        )
    }

    if (showClearPasswordsDialog) {
        AlertDialog(
            onDismissRequest = { showClearPasswordsDialog = false },
            containerColor = silent.cardBackground,
            title = { Text("Clear Password Vault?", color = silent.accentError, fontFamily = SilentSans, fontWeight = FontWeight.Bold) },
            text = { Text("This permanently deletes all ${passwords.size} AES-256 encrypted login entries from local storage.", color = silent.textSecondary, fontFamily = SilentSans) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllPasswords()
                        showClearPasswordsDialog = false
                        Toast.makeText(context, "Password vault cleared.", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = silent.panicArmedBackground, contentColor = silent.panicArmedContent)
                ) {
                    Text("Clear Vault", fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearPasswordsDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = silent.textSecondary, fontFamily = SilentSans)
                }
            }
        )
    }

    if (showPanicDialog) {
        AlertDialog(
            onDismissRequest = { showPanicDialog = false },
            containerColor = silent.cardBackground,
            title = { Text("Trigger Panic Wipe?", color = silent.accentError, fontFamily = SilentSans, fontWeight = FontWeight.Bold) },
            text = { Text("This will instantly close all open tabs, wipe all browser cookies, delete HTML5 storage, and erase all navigation history.", color = silent.textSecondary, fontFamily = SilentSans) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.panicPurge()
                        showPanicDialog = false
                        Toast.makeText(context, "Panic wipe complete. Session data cleared.", Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = silent.panicArmedBackground, contentColor = silent.panicArmedContent)
                ) {
                    Text("Wipe Now", fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showPanicDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = silent.textSecondary, fontFamily = SilentSans)
                }
            }
        )
    }

    if (showDownloadPathDialog) {
        val internalPrivatePath = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
            "SilentDownloads"
        ).absolutePath
        val vaultSubPath = File(context.filesDir, "EncryptedVaultDownloads").absolutePath

        AlertDialog(
            onDismissRequest = { showDownloadPathDialog = false },
            containerColor = silent.cardBackground,
            title = { Text("Configure Download Folder", color = silent.textPrimary, fontFamily = SilentSans, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .imePadding(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Quick Location Presets:", color = silent.textSecondary, fontSize = 11.sp, fontFamily = SilentSans)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { customPathInput = internalPrivatePath },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Standard", color = silent.accentInfo, fontSize = 11.sp, fontFamily = SilentSans)
                        }
                        OutlinedButton(
                            onClick = { customPathInput = vaultSubPath },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                            border = BorderStroke(1.dp, silent.badgeSuccessBorder),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Sandbox", color = silent.accentSuccess, fontSize = 11.sp, fontFamily = SilentSans)
                        }
                    }

                    Text("Custom Directory Path:", color = silent.textSecondary, fontSize = 12.sp, fontFamily = SilentSans)
                    OutlinedTextField(
                        value = customPathInput,
                        onValueChange = { customPathInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        textStyle = TextStyle(color = silent.textPrimary, fontSize = 11.sp, fontFamily = SilentMono),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = silent.accentSuccess,
                            unfocusedBorderColor = silent.cardBorder,
                            focusedContainerColor = silent.screenBackground,
                            unfocusedContainerColor = silent.screenBackground
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (customPathInput.isNotBlank()) {
                            viewModel.setDownloadLocation(customPathInput.trim())
                            showDownloadPathDialog = false
                            Toast.makeText(context, "Download location updated!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.primaryButtonBackground,
                        contentColor = silent.primaryButtonContent
                    )
                ) {
                    Text("Save", fontFamily = SilentSans, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDownloadPathDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = silent.textSecondary, fontFamily = SilentSans)
                }
            }
        )
    }
}

@Composable
private fun RoadmapMilestoneRow(
    title: String,
    details: String,
    status: String,
    color: Color
) {
    val silent = MaterialTheme.silentColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(silent.screenBackground)
            .border(1.dp, silent.cardBorder, RoundedCornerShape(8.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = silent.textPrimary, fontSize = 12.sp, fontFamily = SilentSans, fontWeight = FontWeight.Bold)
            Text(details, color = silent.textSecondary, fontSize = 10.sp, fontFamily = SilentSans)
        }
        Spacer(modifier = Modifier.width(8.dp))
        StatusBadge(text = status, color = color, isPulsing = false)
    }
}

@Composable
fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchModifier: Modifier = Modifier
) {
    val silent = MaterialTheme.silentColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = silent.textPrimary, fontSize = 13.sp, fontFamily = SilentSans, fontWeight = FontWeight.SemiBold)
            Text(text = description, color = silent.textSecondary, fontSize = 11.sp, fontFamily = SilentSans)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = switchModifier,
            colors = SwitchDefaults.colors(
                checkedThumbColor = silent.primaryButtonContent,
                checkedTrackColor = silent.accentSuccess,
                uncheckedThumbColor = silent.textMuted,
                uncheckedTrackColor = silent.chipDefaultBackground
            )
        )
    }
}
