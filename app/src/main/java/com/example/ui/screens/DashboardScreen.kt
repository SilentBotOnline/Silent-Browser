package com.example.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.aistudio.silentbrowser.xkpztv.BuildConfig
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import coil.compose.AsyncImage
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aistudio.silentbrowser.xkpztv.R
import com.example.data.model.EngineMode
import com.example.data.model.SearchEngine
import com.example.data.network.BackendFeedSection
import com.example.data.network.DiscoveryCategory
import com.example.data.network.ProxyMode
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.CommandHubModal
import com.example.ui.components.CyberCard
import com.example.ui.components.StatusBadge
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import com.example.ui.viewmodel.SectionFeedUiState
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.CyberOrange
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.SilentMono
import com.example.ui.theme.SilentSans
import com.example.ui.theme.cyberAtmosphericBrush
import com.example.ui.theme.silentColors
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.ScreenDestination

@Composable
fun DashboardScreen(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val themePreset by viewModel.selectedThemePreset.collectAsState()
    val engineMode by viewModel.engineMode.collectAsState()
    val totalBlocked by viewModel.totalBlockedTrackers.collectAsState()
    val dntHeadersSent by viewModel.dntHeadersSentCount.collectAsState()
    val tabs by viewModel.tabs.collectAsState()
    val activeTab = viewModel.activeTab
    val activeSearchEngine by viewModel.activeSearchEngine.collectAsState()
    val searchSuggestions by viewModel.searchSuggestions.collectAsState()
    val isFetchingSuggestions by viewModel.isFetchingSuggestions.collectAsState()
    val cleanStealthMode by viewModel.cleanStealthMode.collectAsState()
    val shieldedIpEnabled by viewModel.shieldedIpEnabled.collectAsState()
    val extensions by viewModel.extensions.collectAsState()
    val bookmarks by viewModel.bookmarks.collectAsState()
    val frequentlyVisited by viewModel.frequentlyVisited.collectAsState()
    val pinnedBookmarks by viewModel.pinnedBookmarks.collectAsState()
    val passwords by viewModel.passwords.collectAsState()
    val doNotTrackEnabled by viewModel.doNotTrackEnabled.collectAsState()
    val antiScamEnabled by viewModel.antiScamProtectionEnabled.collectAsState()
    val discoveryFeedItems by viewModel.discoveryFeedItems.collectAsState()
    val sectionFeeds by viewModel.sectionFeeds.collectAsState()
    val proxySettings by viewModel.proxySettings.collectAsState()
    val selectedFeedCategory by viewModel.selectedFeedCategory.collectAsState()
    val isLoadingFeed by viewModel.isLoadingFeed.collectAsState()
    val feedError by viewModel.feedError.collectAsState()
    val newsFeedEnabled by viewModel.newsFeedEnabled.collectAsState()
    val newsPromptDismissed by viewModel.newsPromptDismissed.collectAsState()
    val showHomePanicWipe by viewModel.showHomePanicWipe.collectAsState()
    val showHomeHistory by viewModel.showHomeHistory.collectAsState()
    val showCommandHubModal by viewModel.showCommandHubModal.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var showEngineMenu by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val searchInteractionSource = remember { MutableInteractionSource() }
    val isSearchFocused by searchInteractionSource.collectIsFocusedAsState()
    val silent = MaterialTheme.silentColors
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(silent.screenBackground)
            .background(cyberAtmosphericBrush(themePreset)),
        containerColor = silent.screenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            BrowserBottomBar(
                openTabsCount = tabs.size,
                isHomeSelected = true,
                isAccountSelected = false,
                onHome = { /* Already on Default Home */ },
                onBookmarks = { viewModel.navigateTo(ScreenDestination.BOOKMARKS_HISTORY) },
                onTabs = { viewModel.navigateTo(ScreenDestination.TABS_OVERVIEW) },
                onAccount = { viewModel.navigateTo(ScreenDestination.ACCOUNT) }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // Sticky Header Row + Search / Omnibox + Engine & Action Chips
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(silent.topBarSurface)
                    .padding(
                        start = 16.dp,
                        top = if (isLandscape) 6.dp else 10.dp,
                        end = 16.dp,
                        bottom = 0.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 10.dp)
                ) {
                // Header row: Brand + Privacy, Command Hub & Settings quick actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.silent_browser_logo),
                            contentDescription = "Silent Browser Logo",
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, silent.cardBorder, RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Silent Browser",
                                color = silent.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = SilentSans,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} · ${engineMode.badge}",
                                color = silent.accentSuccess,
                                fontSize = 11.sp,
                                fontFamily = SilentSans,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD) },
                            modifier = Modifier.size(48.dp).testTag("top_privacy_dashboard_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Shield Status & Privacy Dashboard",
                                tint = if (antiScamEnabled && doNotTrackEnabled) silent.accentSuccess else silent.accentWarning,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Row(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (showCommandHubModal) silent.chipSelectedBackground
                                    else silent.chipDefaultBackground
                                )
                                .border(
                                    1.dp,
                                    if (showCommandHubModal) silent.chipSelectedBorder
                                    else silent.chipDefaultBorder,
                                    CircleShape
                                )
                                .clickable { viewModel.toggleCommandHub() }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("top_command_hub_btn"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Apps,
                                contentDescription = if (showCommandHubModal) "Hide Command Hub" else "Open Command Hub",
                                tint = if (showCommandHubModal) silent.chipSelectedContent else silent.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (showCommandHubModal) "Hide Hub" else "Hub",
                                color = if (showCommandHubModal) silent.chipSelectedContent else silent.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = SilentSans,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                softWrap = false
                            )
                        }

                        IconButton(
                            onClick = { viewModel.navigateTo(ScreenDestination.SETTINGS) },
                            modifier = Modifier.size(48.dp).testTag("top_browser_settings_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Browser Settings",
                                tint = silent.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = silent.barDivider, thickness = 1.dp)
            }
            }

            // Single Bounded Scrollable Hero Search Launchpad & Feed Area above Bottom Navigation Bar
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = if (isLandscape) 10.dp else 20.dp,
                    end = 16.dp,
                    bottom = 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item(key = "hero_start_browsing_module") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Centered Hero Headline Lockup aligned symmetrically over the Search Capsule
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val isUltraNarrow = maxWidth < 330.dp
                            val isWideHeadline = maxWidth >= 560.dp
                            val line1FontSize = when {
                                isWideHeadline -> 22.sp
                                isUltraNarrow -> 15.5.sp
                                else -> 17.5.sp
                            }
                            val line1LineHeight = when {
                                isWideHeadline -> 28.sp
                                isUltraNarrow -> 21.sp
                                else -> 23.sp
                            }
                            val line2FontSize = when {
                                isWideHeadline -> 15.sp
                                isUltraNarrow -> 12.sp
                                else -> 13.sp
                            }
                            val line2LineHeight = when {
                                isWideHeadline -> 21.sp
                                isUltraNarrow -> 17.sp
                                else -> 18.sp
                            }
                            val headlineLetterSpacing = if (maxWidth < 400.dp) (-0.2).sp else (-0.1).sp

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_hero_headline"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Start Browsing - Without Footprint",
                                    color = silent.textPrimary,
                                    fontSize = line1FontSize,
                                    lineHeight = line1LineHeight,
                                    letterSpacing = headlineLetterSpacing,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = SilentSans,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "Self Control Manage Privacy & Security",
                                    color = silent.accentInfo,
                                    fontSize = line2FontSize,
                                    lineHeight = line2LineHeight,
                                    letterSpacing = (-0.05).sp,
                                    fontWeight = FontWeight.Medium,
                                    fontFamily = SilentSans,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Elevated Multi-Engine Web Search Capsule with clean resting border & focus highlight
                        val capsuleFocusBorder = if (activeTab?.isIncognito == true) CyberPurple else silent.accentInfo
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = silent.cardBackground,
                            border = BorderStroke(
                                width = if (isSearchFocused) 1.5.dp else 1.dp,
                                color = if (isSearchFocused) capsuleFocusBorder else silent.cardBorder
                            ),
                            shadowElevation = 0.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .shadow(
                                    elevation = 6.dp,
                                    shape = RoundedCornerShape(16.dp),
                                    ambientColor = Color(0x140F172A),
                                    spotColor = Color(0x140F172A)
                                )
                                .testTag("dashboard_search_capsule")
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = {
                                    searchQuery = it
                                    viewModel.onSearchInputChanged(it)
                                },
                                interactionSource = searchInteractionSource,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .focusRequester(focusRequester)
                                    .testTag("dashboard_search_input"),
                                placeholder = {
                                    Text(
                                        text = "Search or enter URL",
                                        color = silent.textMuted,
                                        fontSize = 14.sp,
                                        fontFamily = SilentSans,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                            singleLine = true,
                            textStyle = TextStyle(
                                color = silent.textPrimary,
                                fontSize = 14.sp,
                                fontFamily = SilentSans
                            ),
                            leadingIcon = {
                                Box(modifier = Modifier.padding(start = 6.dp)) {
                                    Surface(
                                        onClick = { showEngineMenu = true },
                                        shape = CircleShape,
                                        color = silent.chipSelectedBackground,
                                        border = BorderStroke(1.dp, silent.chipSelectedBorder),
                                        modifier = Modifier
                                            .heightIn(min = 38.dp)
                                            .testTag("dashboard_engine_pill")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(activeSearchEngine.iconLetter, fontSize = 12.sp)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = activeSearchEngine.shortLabel,
                                                color = silent.chipSelectedContent,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = SilentSans,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                            Icon(
                                                imageVector = Icons.Default.ArrowDropDown,
                                                contentDescription = "Select Search Engine",
                                                tint = silent.chipSelectedContent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = showEngineMenu,
                                        onDismissRequest = { showEngineMenu = false },
                                        modifier = Modifier.background(silent.cardBackground)
                                    ) {
                                        SearchEngine.values().forEach { engine ->
                                            val selected = engine == activeSearchEngine
                                            DropdownMenuItem(
                                                modifier = Modifier.testTag("dashboard_engine_option_${engine.id}"),
                                                text = {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                    ) {
                                                        Text(engine.iconLetter, fontSize = 13.sp)
                                                        Text(
                                                            text = engine.displayName,
                                                            color = if (selected) silent.chipSelectedContent else silent.textPrimary,
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                            fontFamily = SilentSans,
                                                            fontSize = 13.sp
                                                        )
                                                    }
                                                },
                                                onClick = {
                                                    viewModel.setSearchEngine(engine)
                                                    showEngineMenu = false
                                                }
                                            )
                                        }
                                    }
                                }
                            },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isFetchingSuggestions) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = silent.accentSuccess,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = {
                                                searchQuery = ""
                                                viewModel.clearSuggestions()
                                            },
                                            modifier = Modifier.size(48.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Clear search",
                                                tint = silent.textMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            if (searchQuery.isNotBlank()) {
                                                focusManager.clearFocus()
                                                viewModel.clearSuggestions()
                                                viewModel.openUrl(searchQuery, activeSearchEngine)
                                            } else {
                                                focusRequester.requestFocus()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (activeTab?.isIncognito == true) CyberPurple else silent.primaryButtonBackground,
                                            contentColor = silent.primaryButtonContent
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .heightIn(min = 40.dp)
                                            .testTag("dashboard_search_go_button")
                                    ) {
                                        Text(
                                            "Go",
                                            color = silent.primaryButtonContent,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = SilentSans,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (searchQuery.isNotBlank()) {
                                        focusManager.clearFocus()
                                        viewModel.clearSuggestions()
                                        viewModel.openUrl(searchQuery, activeSearchEngine)
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color.Transparent,
                                unfocusedBorderColor = Color.Transparent,
                                focusedContainerColor = Color.Transparent,
                                unfocusedContainerColor = Color.Transparent,
                                focusedTextColor = silent.textPrimary,
                                unfocusedTextColor = silent.textPrimary,
                                cursorColor = capsuleFocusBorder
                            )
                        )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Single Clean Centered Routing Status Subtitle
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            if (activeSearchEngine == SearchEngine.SILENT && searchQuery.isNotBlank()) {
                                val previewRoute = remember(searchQuery) {
                                    com.example.data.model.resolveSilentSearchRoute(searchQuery)
                                }
                                val routeLabel = if (previewRoute.isDirectUrl) {
                                    "⚡ Silent Browser → Direct URL"
                                } else {
                                    "⚡ Silent Browser → ${previewRoute.resolvedEngine.displayName}"
                                }
                                Text(
                                    text = routeLabel,
                                    color = Color(previewRoute.resolvedEngine.brandColorHex),
                                    fontSize = 12.sp,
                                    fontFamily = SilentSans,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("dashboard_routed_engine_preview")
                                )
                            } else {
                                val idleRouteLabel = if (activeSearchEngine == SearchEngine.SILENT) {
                                    "Silent Browser · Private multi-engine routing"
                                } else {
                                    "${activeSearchEngine.displayName} · Private direct routing"
                                }
                                Text(
                                    text = idleRouteLabel,
                                    color = silent.textSecondary,
                                    fontSize = 12.sp,
                                    fontFamily = SilentSans,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("dashboard_routed_engine_preview")
                                )
                            }
                        }

                        // Suggestions Dropdown cleanly anchored below Search bar
                        val visibleSuggestions = remember(searchSuggestions, showHomeHistory) {
                            searchSuggestions.filter {
                                showHomeHistory || it.type != com.example.data.network.SuggestionType.HISTORY
                            }.take(5)
                        }
                        if (searchQuery.isNotBlank() && visibleSuggestions.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(silent.cardBackground)
                                    .border(1.dp, silent.cardBorder, RoundedCornerShape(14.dp))
                                    .padding(vertical = 4.dp)
                            ) {
                                visibleSuggestions.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .clickable {
                                                focusManager.clearFocus()
                                                viewModel.clearSuggestions()
                                                viewModel.openUrl(item.url ?: item.text, activeSearchEngine)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = when (item.type) {
                                                com.example.data.network.SuggestionType.DIRECT_URL -> Icons.Default.Language
                                                com.example.data.network.SuggestionType.BOOKMARK -> Icons.Default.Bookmark
                                                com.example.data.network.SuggestionType.HISTORY -> Icons.Default.History
                                                else -> Icons.Default.Search
                                            },
                                            contentDescription = null,
                                            tint = silent.accentSuccess,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = item.text,
                                            color = silent.textPrimary,
                                            fontSize = 13.sp,
                                            fontFamily = SilentSans,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = item.sourceEngine,
                                            color = silent.textMuted,
                                            fontSize = 10.sp,
                                            fontFamily = SilentMono
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val displayShortcuts = (pinnedBookmarks + frequentlyVisited + bookmarks).distinctBy { it.id }.take(10)
                if (showHomeHistory && displayShortcuts.isNotEmpty()) {
                    item {
                        Column(modifier = Modifier.fillMaxWidth().widthIn(max = 680.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pinned & Frequent (${displayShortcuts.size})",
                                color = silent.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = SilentSans
                            )
                            TextButton(
                                onClick = { viewModel.navigateTo(ScreenDestination.BOOKMARKS_HISTORY) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = "Manage Bookmarks",
                                    color = silent.accentSuccess,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = SilentSans
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(displayShortcuts, key = { it.id }) { bookmark ->
                                Row(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(silent.cardBackground)
                                        .border(
                                            1.dp,
                                            if (bookmark.isPinned) silent.accentSuccess else silent.cardBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { viewModel.openBookmark(bookmark) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(if (bookmark.isPinned) silent.badgeSuccessBackground else silent.chipDefaultBackground),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = bookmark.title.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "B",
                                            color = if (bookmark.isPinned) silent.accentSuccess else silent.textPrimary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = bookmark.title,
                                                color = silent.textPrimary,
                                                fontSize = 13.sp,
                                                fontFamily = SilentSans,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            if (bookmark.isPinned) {
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("★", color = silent.accentSuccess, fontSize = 10.sp)
                                            }
                                        }
                                        Text(
                                            text = bookmark.folder,
                                            color = silent.textMuted,
                                            fontSize = 10.sp,
                                            fontFamily = SilentSans
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }
                }

                // 2. Latest News, Trending GitHub & Web Highlights (Opt-In Consent Gated)
                if (!newsFeedEnabled) {
                    if (!newsPromptDismissed) {
                        item(key = "feed_permission_banner") {
                            CyberCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 720.dp)
                                    .testTag("feed_permission_banner"),
                                borderColor = silent.badgeSuccessBorder,
                                backgroundColor = silent.cardBackground
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Article,
                                            contentDescription = "News feed permission",
                                            tint = silent.accentSuccess,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Enable Live Tech & GitHub Feed?",
                                            color = silent.textPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans
                                        )
                                    }
                                    Text(
                                        text = "Hidden by default for zero network leakage. Allow to load Tech News, Trending GitHub repos, and Web Highlights on your Home dashboard.",
                                        color = silent.textSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = SilentSans
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { viewModel.allowAndShowNewsFeed() },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("feed_allow_btn"),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = silent.primaryButtonBackground,
                                                contentColor = silent.primaryButtonContent
                                            ),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = "Allow & Show News",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                fontFamily = SilentSans
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.dismissNewsPrompt() },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("feed_dismiss_btn"),
                                            border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = "Keep Hidden",
                                                color = silent.secondaryButtonContent,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = SilentSans
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "feed_hidden_bar") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 720.dp)
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(silent.cardBackground)
                                    .border(1.dp, silent.cardBorder, RoundedCornerShape(10.dp))
                                    .clickable { viewModel.allowAndShowNewsFeed() }
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("feed_re_enable_btn"),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VisibilityOff,
                                        contentDescription = "Live feed hidden",
                                        tint = silent.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Live Feed Hidden · Zero feed traffic",
                                        color = silent.textSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = SilentSans
                                    )
                                }
                                Text(
                                    text = "Enable",
                                    color = silent.accentSuccess,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = SilentSans
                                )
                            }
                        }
                    }
                } else {
                    val sectionsToDisplay = when (selectedFeedCategory) {
                        DiscoveryCategory.ALL -> BackendFeedSection.entries
                        DiscoveryCategory.TECH_NEWS -> listOf(BackendFeedSection.NEWS)
                        DiscoveryCategory.GITHUB_VIRAL -> listOf(BackendFeedSection.GITHUB)
                        DiscoveryCategory.WEB_HIGHLIGHTS -> listOf(BackendFeedSection.HIGHLIGHTS)
                    }
                    val anySectionLoading = sectionsToDisplay.any { sectionFeeds[it]?.isLoading == true } || isLoadingFeed

                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Discover",
                                        color = silent.textPrimary,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SilentSans
                                    )
                                    Text(
                                        text = buildString {
                                            append(if (doNotTrackEnabled) "DNT Active" else "Direct Mode")
                                            append(" · ")
                                            append(if (antiScamEnabled) "Anti-Scam Filtered" else "Unfiltered")
                                            append(" · ")
                                            append(if (proxySettings.isProxyEnabled) proxySettings.endpointLabel() else "System Network")
                                        },
                                        color = silent.accentSuccess,
                                        fontSize = 11.sp,
                                        fontFamily = SilentSans,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Row(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(CircleShape)
                                            .background(silent.chipDefaultBackground)
                                            .border(1.dp, silent.chipDefaultBorder, CircleShape)
                                            .clickable { viewModel.setNewsFeedEnabled(false) }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                            .testTag("feed_hide_btn"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.VisibilityOff,
                                            contentDescription = "Hide Feed",
                                            tint = silent.textSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(5.dp))
                                        Text(
                                            text = "Hide Feed",
                                            color = silent.textSecondary,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = SilentSans
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(CircleShape)
                                            .background(silent.chipDefaultBackground)
                                            .border(1.dp, silent.chipDefaultBorder, CircleShape)
                                            .clickable {
                                                viewModel.refreshAllFeedSections(forceRefresh = true)
                                                viewModel.loadDiscoveryFeed(forceRefresh = true)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 8.dp)
                                            .testTag("refresh_discovery_feed_btn"),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = "Refresh Feed",
                                            tint = silent.textPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (anySectionLoading) "Syncing..." else "Refresh",
                                            color = silent.textPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            fontFamily = SilentSans
                                        )
                                    }
                                }
                            }

                        // Filter Pills
                        FeedFilterChipRow(
                            filters = DiscoveryCategory.values().map { it.label },
                            selectedFilter = selectedFeedCategory.label,
                            onSelectFilter = { selectedLabel ->
                                val category = DiscoveryCategory.values().firstOrNull { it.label == selectedLabel }
                                if (category != null) {
                                    viewModel.selectFeedCategory(category)
                                }
                            },
                            contentPadding = PaddingValues(0.dp)
                        )
                    }
                }

                sectionsToDisplay.forEach { section ->
                    val sectionState = sectionFeeds[section] ?: SectionFeedUiState(section = section)
                    val fallbackItems = discoveryFeedItems.filter { it.category == section.toDiscoveryCategory() }
                    val displayItems = if (sectionState.items.isNotEmpty()) sectionState.items else fallbackItems

                    item(key = "section_header_${section.key}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                                .padding(top = 4.dp)
                                .testTag("feed_section_header_${section.key}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = section.title,
                                        color = silent.textPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SilentSans
                                    )
                                    StatusBadge(
                                        text = if (sectionState.isLive) "Live" else "Cached",
                                        color = if (sectionState.isLive) silent.accentSuccess else silent.accentInfo
                                    )
                                }
                                Text(
                                    text = "Page ${sectionState.page} of ${sectionState.totalPages} · ${maxOf(sectionState.totalItems, displayItems.size)} stories",
                                    color = silent.textMuted,
                                    fontSize = 11.sp,
                                    fontFamily = SilentMono
                                )
                            }
                            TextButton(
                                onClick = { viewModel.loadFeedSectionPage(section, page = 1, forceRefresh = true) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("feed_section_refresh_${section.key}")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reload ${section.title}", tint = silent.accentSuccess, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (sectionState.isLoading) "Loading" else "Reload",
                                    color = silent.accentSuccess,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = SilentSans
                                )
                            }
                        }
                    }

                    if (!sectionState.errorMessage.isNullOrBlank()) {
                        item(key = "section_err_${section.key}") {
                            CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = sectionState.errorMessage,
                                        color = silent.textSecondary,
                                        fontSize = 11.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { viewModel.loadFeedSectionPage(section, sectionState.page, forceRefresh = true) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Retry", color = silent.accentSuccess, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (sectionState.isLoading && displayItems.isEmpty()) {
                        item(key = "section_loading_${section.key}") {
                            CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        color = silent.accentSuccess,
                                        strokeWidth = 2.dp
                                    )
                                    Text(
                                        text = "Fetching ${section.title} page ${sectionState.page}...",
                                        color = silent.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    } else if (displayItems.isEmpty()) {
                        item(key = "section_empty_${section.key}") {
                            CyberCard(borderColor = silent.cardBorder, backgroundColor = silent.cardBackground) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "No items returned for ${section.title}.",
                                        color = silent.textSecondary,
                                        fontSize = 12.sp
                                    )
                                    Button(
                                        onClick = { viewModel.loadFeedSectionPage(section, 1, forceRefresh = true) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = silent.secondaryButtonBackground,
                                            contentColor = silent.secondaryButtonContent
                                        ),
                                        border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Retry ${section.title}", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    } else {
                        items(displayItems, key = { "${section.key}_${it.id}" }) { item ->
                            CyberFeedCard(
                                categoryLabel = item.source,
                                badgeText = item.metricBadge,
                                title = item.title,
                                subtitleOrSnippet = item.subtitle,
                                imageUrl = item.imageUrl,
                                onCardClick = { viewModel.openUrl(item.url) },
                                modifier = Modifier
                                    .widthIn(max = 720.dp)
                                    .testTag("discovery_feed_item_${section.key}_${item.id}")
                            )
                        }
                    }

                    // Independent Numbered Pagination Bar + Load More Button
                    item(key = "section_pagination_${section.key}") {
                        FeedSectionPaginationControls(
                            state = sectionState,
                            onSelectPage = { targetPage ->
                                viewModel.loadFeedSectionPage(section, page = targetPage, forceRefresh = false)
                            },
                            onSeeMore = {
                                viewModel.seeMoreFeedSection(section)
                            }
                        )
                    }
                }
                }

                // 3. Live Shield Stats Banner (Tappable to open Privacy Dashboard)
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .clickable { viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD) }
                            .testTag("dashboard_shield_stats_row"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CyberCard(
                            modifier = Modifier.weight(1f),
                            borderColor = silent.cardBorder,
                            backgroundColor = silent.cardBackground
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    "Trackers Blocked",
                                    color = silent.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = SilentSans,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "$totalBlocked",
                                    color = silent.accentSuccess,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = SilentMono,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                Text(
                                    "Open Privacy Dashboard",
                                    color = silent.textMuted,
                                    fontSize = 11.sp,
                                    fontFamily = SilentSans
                                )
                            }
                        }

                        CyberCard(
                            modifier = Modifier.weight(1f),
                            borderColor = silent.cardBorder,
                            backgroundColor = silent.cardBackground
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    "Network Routing",
                                    color = silent.textSecondary,
                                    fontSize = 11.sp,
                                    fontFamily = SilentSans,
                                    fontWeight = FontWeight.Medium
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (proxySettings.isProxyEnabled) proxySettings.mode.id.uppercase() else "Direct",
                                    color = if (proxySettings.isProxyEnabled || shieldedIpEnabled) silent.accentInfo else silent.accentWarning,
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = SilentMono
                                )
                                Text(
                                    text = if (proxySettings.isProxyEnabled) "${proxySettings.host}:${proxySettings.port}" else "DNT headers: $dntHeadersSent",
                                    color = silent.textMuted,
                                    fontSize = 11.sp,
                                    fontFamily = SilentSans,
                                    style = TextStyle(fontFeatureSettings = "tnum"),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Privacy Profile switching is available in Command Hub (Hub), First-Run Setup, and Settings.

                // 5. Armed Panic Wipe Button (Hidden on Default Home unless enabled in Settings)
                if (showHomePanicWipe) {
                    item {
                        Button(
                            onClick = { viewModel.panicPurge() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 680.dp)
                                .heightIn(min = 50.dp)
                                .testTag("panic_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = silent.panicArmedBackground,
                                contentColor = silent.panicArmedContent
                            ),
                            border = BorderStroke(1.dp, silent.panicArmedBackground),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Panic Purge",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Panic Wipe — Clear Session & History",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = SilentSans,
                                color = silent.panicArmedContent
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
}

// QuickActionPill removed from Home; quick actions unified inside Command Hub modal.

@Composable
fun CyberFeedCard(
    categoryLabel: String,
    badgeText: String,
    title: String,
    subtitleOrSnippet: String,
    imageUrl: String? = null,
    onCardClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val silent = MaterialTheme.silentColors
    var imageFailed by remember(imageUrl) { mutableStateOf(false) }

    Surface(
        onClick = onCardClick,
        shape = RoundedCornerShape(14.dp),
        color = silent.cardBackground,
        border = BorderStroke(1.dp, silent.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Article,
                        contentDescription = null,
                        tint = silent.accentWarning,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = categoryLabel.uppercase(),
                        color = silent.accentWarning,
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.8.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = silent.badgeSuccessBackground,
                        border = BorderStroke(1.dp, silent.badgeSuccessBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(silent.accentSuccess)
                            )
                            Text(
                                text = badgeText.uppercase(),
                                color = silent.accentSuccess,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp
                                ),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open link",
                        tint = silent.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = title,
                        color = silent.textPrimary,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = 22.sp
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = subtitleOrSnippet,
                        color = silent.textSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!imageUrl.isNullOrBlank() && !imageFailed) {
                    Box(
                        modifier = Modifier
                            .size(width = 88.dp, height = 66.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(silent.chipDefaultBackground)
                            .border(1.dp, silent.cardBorder, RoundedCornerShape(10.dp))
                    ) {
                        AsyncImage(
                            model = imageUrl,
                            contentDescription = "$title preview",
                            contentScale = ContentScale.Crop,
                            onError = { imageFailed = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FeedFilterChipRow(
    filters: List<String>,
    selectedFilter: String,
    onSelectFilter: (String) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp)
) {
    val silent = MaterialTheme.silentColors
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = contentPadding
    ) {
        items(filters, key = { it }) { filter ->
            val isSelected = filter == selectedFilter
            Surface(
                onClick = { onSelectFilter(filter) },
                shape = CircleShape,
                color = if (isSelected) silent.chipSelectedBackground else silent.chipDefaultBackground,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) silent.chipSelectedBorder else silent.chipDefaultBorder
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("feed_filter_$filter")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = filter,
                        color = if (isSelected) silent.chipSelectedContent else silent.chipDefaultContent,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = SilentSans,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun FeedSectionPaginationControls(
    state: SectionFeedUiState,
    onSelectPage: (Int) -> Unit,
    onSeeMore: () -> Unit
) {
    val silent = MaterialTheme.silentColors
    val totalPages = state.totalPages.coerceAtLeast(1)
    val currentPage = state.page.coerceIn(1, totalPages)
    val startPage = (currentPage - 2).coerceAtLeast(1)
    val endPage = (startPage + 4).coerceAtMost(totalPages)
    val adjustedStart = (endPage - 4).coerceAtLeast(1)
    val pageNumbers = (adjustedStart..endPage).toList()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .padding(bottom = 6.dp)
            .testTag("pagination_bar_${state.section.key}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { onSelectPage((currentPage - 1).coerceAtLeast(1)) },
                enabled = currentPage > 1 && !state.isLoading,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, silent.cardBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("page_prev_${state.section.key}")
            ) {
                Text("Previous", fontSize = 12.sp, fontFamily = SilentSans, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            if (adjustedStart > 1) {
                PaginationPageButton(
                    page = 1,
                    isActive = currentPage == 1,
                    enabled = !state.isLoading,
                    sectionKey = state.section.key,
                    onClick = { onSelectPage(1) }
                )
                if (adjustedStart > 2) {
                    Text("…", color = silent.textMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 2.dp))
                }
            }

            pageNumbers.forEach { p ->
                PaginationPageButton(
                    page = p,
                    isActive = p == currentPage,
                    enabled = !state.isLoading,
                    sectionKey = state.section.key,
                    onClick = { onSelectPage(p) }
                )
            }

            if (endPage < totalPages) {
                if (endPage < totalPages - 1) {
                    Text("…", color = silent.textMuted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 2.dp))
                }
                PaginationPageButton(
                    page = totalPages,
                    isActive = currentPage == totalPages,
                    enabled = !state.isLoading,
                    sectionKey = state.section.key,
                    onClick = { onSelectPage(totalPages) }
                )
            }

            OutlinedButton(
                onClick = { onSelectPage((currentPage + 1).coerceAtMost(totalPages)) },
                enabled = currentPage < totalPages && !state.isLoading,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, silent.cardBorder),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("page_next_${state.section.key}")
            ) {
                Text("Next", fontSize = 12.sp, fontFamily = SilentSans, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        if (state.hasMore) {
            OutlinedButton(
                onClick = onSeeMore,
                enabled = !state.isLoading && !state.isLoadingMore,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, silent.accentSuccess.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = silent.secondaryButtonBackground,
                    contentColor = silent.accentSuccess
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("see_more_${state.section.key}")
            ) {
                if (state.isLoadingMore) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = silent.accentSuccess)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Loading Page ${currentPage + 1}...",
                        fontSize = 12.sp,
                        fontFamily = SilentSans,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "Load More ${state.section.title} (Page ${currentPage + 1} of $totalPages)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = SilentSans,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PaginationPageButton(
    page: Int,
    isActive: Boolean,
    enabled: Boolean,
    sectionKey: String,
    onClick: () -> Unit
) {
    val silent = MaterialTheme.silentColors
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = if (isActive) silent.primaryButtonBackground else silent.chipDefaultBackground,
        border = BorderStroke(1.dp, if (isActive) silent.primaryButtonBackground else silent.chipDefaultBorder),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag("page_btn_${sectionKey}_$page")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                text = page.toString(),
                color = if (isActive) silent.primaryButtonContent else silent.textPrimary,
                fontSize = 12.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                fontFamily = SilentMono
            )
        }
    }
}
