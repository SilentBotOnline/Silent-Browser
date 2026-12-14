package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.example.data.security.SystemPermissionHelper
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.silentbrowser.xkpztv.R
import com.example.data.model.SearchEngine
import com.example.ui.theme.AppThemePreset
import com.example.ui.theme.SilentSans
import com.example.ui.viewmodel.BrowserViewModel

private val ObsidianTop = Color(0xFF06090F)
private val ObsidianBottom = Color(0xFF0A1320)
private val ObsidianCard = Color(0xFF0F1726)
private val ObsidianSurface = Color(0xFF141E30)
private val ObsidianBorder = Color(0xFF233248)
private val CyanAccent = Color(0xFF22D3EE)
private val GoldAccent = Color(0xFFFBBF24)
private val TextLight = Color(0xFFF8FAFC)
private val TextMuted = Color(0xFF94A3B8)

/**
 * Lightweight, skippable 1-screen first-install setup.
 * Saves essential privacy & search defaults and routes straight to Silent Multi-Engine Home.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    var selectedEngine by remember { mutableStateOf(SearchEngine.SILENT) }
    var shieldEnabled by remember { mutableStateOf(true) }
    var selectedTheme by remember { mutableStateOf(AppThemePreset.WHITE) }

    val bgGradient = when (selectedTheme) {
        AppThemePreset.WHITE -> listOf(Color(0xFFF8FAFC), Color(0xFFF1F5F9))
        AppThemePreset.BLACK -> listOf(Color(0xFF000000), Color(0xFF070707))
        else -> listOf(ObsidianTop, ObsidianBottom)
    }
    val cardBg = when (selectedTheme) {
        AppThemePreset.WHITE -> Color(0xFFFFFFFF)
        AppThemePreset.BLACK -> Color(0xFF101010)
        else -> ObsidianCard
    }
    val surfaceBg = when (selectedTheme) {
        AppThemePreset.WHITE -> Color(0xFFF1F5F9)
        AppThemePreset.BLACK -> Color(0xFF181818)
        else -> ObsidianSurface
    }
    val borderColor = when (selectedTheme) {
        AppThemePreset.WHITE -> Color(0xFFE2E8F0)
        AppThemePreset.BLACK -> Color(0xFF262626)
        else -> ObsidianBorder
    }
    val primaryAccent = when (selectedTheme) {
        AppThemePreset.WHITE -> Color(0xFF0284C7)
        AppThemePreset.BLACK -> Color(0xFF22C55E)
        else -> CyanAccent
    }
    val secondaryAccent = when (selectedTheme) {
        AppThemePreset.WHITE -> Color(0xFF0EA5E9)
        AppThemePreset.BLACK -> Color(0xFF38BDF8)
        else -> GoldAccent
    }
    val textPrimary = when (selectedTheme) {
        AppThemePreset.WHITE -> Color(0xFF0F172A)
        AppThemePreset.BLACK -> Color(0xFFFFFFFF)
        else -> TextLight
    }
    val textSecondary = when (selectedTheme) {
        AppThemePreset.WHITE -> Color(0xFF475569)
        AppThemePreset.BLACK -> Color(0xFF9CA3AF)
        else -> TextMuted
    }
    val selectedFill = when (selectedTheme) {
        AppThemePreset.WHITE -> Color(0xFFE0F2FE)
        AppThemePreset.BLACK -> Color(0xFF22C55E).copy(alpha = 0.16f)
        else -> CyanAccent.copy(alpha = 0.16f)
    }
    val ctaTextColor = when (selectedTheme) {
        AppThemePreset.WHITE -> Color(0xFFFFFFFF)
        AppThemePreset.BLACK -> Color(0xFF000000)
        else -> ObsidianTop
    }

    val availableEngines = remember {
        listOf(
            SearchEngine.SILENT,
            SearchEngine.DUCKDUCKGO,
            SearchEngine.BRAVE,
            SearchEngine.STARTPAGE,
            SearchEngine.GOOGLE
        )
    }

    val availableThemes = remember {
        listOf(
            AppThemePreset.WHITE to "White",
            AppThemePreset.BLACK to "Black",
            AppThemePreset.MIDNIGHT to "Midnight"
        )
    }

    val context = LocalContext.current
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(bgGradient))
            .padding(horizontal = 20.dp, vertical = 16.dp)
            .testTag("onboarding_screen"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top-right Skip action
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.silent_browser_logo),
                            contentDescription = "Silent Browser Emblem",
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .border(1.dp, primaryAccent.copy(alpha = 0.45f), RoundedCornerShape(9.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "FIRST-RUN SETUP",
                            color = primaryAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            fontFamily = SilentSans
                        )
                    }

                    TextButton(
                        onClick = { viewModel.skipFirstRunSetup(defaultTheme = selectedTheme) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("onboarding_skip_button")
                    ) {
                        Text(
                            text = "Skip",
                            color = primaryAccent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = SilentSans
                        )
                    }
                }

                // Header
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Private Search. Ready Now.",
                        color = textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans
                    )
                    Text(
                        text = "Choose your essentials once and start browsing on Silent Multi-Engine Home.",
                        color = textSecondary,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        fontFamily = SilentSans
                    )
                }

                // 1. Default Search Engine selector
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Default Search Engine",
                                tint = primaryAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Default Search Engine",
                                color = textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = SilentSans
                            )
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableEngines.forEach { engine ->
                                val selected = engine == selectedEngine
                                Surface(
                                    onClick = { selectedEngine = engine },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) selectedFill else surfaceBg,
                                    border = BorderStroke(1.dp, if (selected) primaryAccent else borderColor),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("onboarding_engine_${engine.id}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = engine.displayName,
                                            color = if (selected) primaryAccent else textPrimary,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            fontFamily = SilentSans
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Background Privacy Shield toggle
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Background Privacy Shield",
                                tint = secondaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Background Privacy Shield",
                                    color = textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = SilentSans
                                )
                                Text(
                                    text = "Silently blocks ads, trackers & DNT/GPC leaks with zero popups",
                                    color = textSecondary,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontFamily = SilentSans
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = shieldEnabled,
                            onCheckedChange = { shieldEnabled = it },
                            modifier = Modifier.testTag("onboarding_shield_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = ctaTextColor,
                                checkedTrackColor = primaryAccent,
                                uncheckedThumbColor = textSecondary,
                                uncheckedTrackColor = surfaceBg
                            )
                        )
                    }
                }

                // 3. Theme selector
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Appearance Theme",
                            color = textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = SilentSans
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            availableThemes.forEach { (preset, label) ->
                                val selected = preset == selectedTheme
                                Surface(
                                    onClick = { selectedTheme = preset },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) selectedFill else surfaceBg,
                                    border = BorderStroke(1.dp, if (selected) primaryAccent else borderColor),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("onboarding_theme_${preset.id}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = label,
                                            color = if (selected) primaryAccent else textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            fontFamily = SilentSans
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. System Permissions & Defaults (Notifications & Default Browser)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "System Permissions & Defaults",
                            color = textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = SilentSans
                        )

                        // Allow Notifications row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Notifications",
                                    tint = if (systemPerms.areNotificationsEnabled) Color(0xFF16A34A) else primaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Allow Notifications",
                                        color = textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = SilentSans
                                    )
                                    Text(
                                        text = "Download progress & security alerts",
                                        color = textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = SilentSans
                                    )
                                }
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
                                    containerColor = if (systemPerms.areNotificationsEnabled) Color(0xFF16A34A).copy(alpha = 0.15f) else primaryAccent,
                                    contentColor = if (systemPerms.areNotificationsEnabled) Color(0xFF16A34A) else ctaTextColor
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 36.dp).testTag("onboarding_allow_notifications_btn")
                            ) {
                                Text(
                                    text = if (systemPerms.areNotificationsEnabled) "Enabled" else "Allow",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = SilentSans
                                )
                            }
                        }

                        // Set as Default Browser row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Security,
                                    contentDescription = "Default Browser",
                                    tint = if (systemPerms.isDefaultBrowser) Color(0xFF16A34A) else primaryAccent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Set as Default Browser",
                                        color = textPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFamily = SilentSans
                                    )
                                    Text(
                                        text = "Open web links in Silent Browser",
                                        color = textSecondary,
                                        fontSize = 11.sp,
                                        fontFamily = SilentSans
                                    )
                                }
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
                                    containerColor = if (systemPerms.isDefaultBrowser) Color(0xFF16A34A).copy(alpha = 0.15f) else primaryAccent,
                                    contentColor = if (systemPerms.isDefaultBrowser) Color(0xFF16A34A) else ctaTextColor
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.heightIn(min = 36.dp).testTag("onboarding_set_default_browser_btn")
                            ) {
                                Text(
                                    text = if (systemPerms.isDefaultBrowser) "Default" else "Set Default",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = SilentSans
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Primary bottom action: Start Browsing
            Button(
                onClick = {
                    viewModel.completeFirstRunSetup(
                        selectedEngine = selectedEngine,
                        privacyShieldEnabled = shieldEnabled,
                        selectedTheme = selectedTheme
                    )
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = primaryAccent,
                    contentColor = ctaTextColor
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("onboarding_start_browsing_button")
            ) {
                Text(
                    text = "Start Browsing",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SilentSans
                )
            }
        }
    }
}
