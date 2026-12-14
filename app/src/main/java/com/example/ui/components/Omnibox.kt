package com.example.ui.components

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BrowserTab
import com.example.data.model.SearchEngine
import com.example.data.network.SearchSuggestion
import com.example.data.network.SuggestionType
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.CyberOrange
import com.example.ui.theme.CyberPurple
import com.example.ui.theme.SilentMono
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors

@Composable
fun Omnibox(
    activeTab: BrowserTab?,
    openTabsCount: Int,
    currentSearchEngine: SearchEngine,
    suggestions: List<SearchSuggestion>,
    isFetchingSuggestions: Boolean,
    isIncognito: Boolean = false,
    cleanStealthMode: Boolean = true,
    onToggleIncognito: () -> Unit = {},
    onSearchEngineSelected: (SearchEngine) -> Unit,
    onUrlSubmit: (String) -> Unit,
    onSearchWithEngine: (query: String, engine: SearchEngine) -> Unit,
    onQueryChanged: (String) -> Unit,
    onClearSuggestions: () -> Unit,
    onReload: () -> Unit,
    onStopLoading: () -> Unit = {},
    onOpenDashboard: () -> Unit = {},
    onOpenTabsOverview: () -> Unit,
    onOpenMenu: () -> Unit,
    doNotTrackEnabled: Boolean = true,
    adblockEnabled: Boolean = true,
    blockedCount: Int = 0,
    onToggleAdblock: () -> Unit = {},
    onOpenPrivacyDashboard: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val silent = MaterialTheme.silentColors
    var textInput by remember { mutableStateOf(activeTab?.url ?: "") }
    var isFocused by remember { mutableStateOf(false) }
    var showEngineMenu by remember { mutableStateOf(false) }
    var showShieldPopover by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab?.url) {
        if (!isFocused) {
            textInput = activeTab?.url ?: ""
        }
    }

    val currentUrl = activeTab?.url.orEmpty().trim()
    val hasActiveUrl = currentUrl.isNotBlank() && currentUrl != "about:blank"
    val isHttps = currentUrl.startsWith("https://", ignoreCase = true)
    val isHttp = currentUrl.startsWith("http://", ignoreCase = true)
    val currentHost = remember(currentUrl) {
        if (!hasActiveUrl) {
            "Silent Start"
        } else {
            runCatching { android.net.Uri.parse(currentUrl).host }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?: currentUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(silent.topBarSurface)
    ) {
        // Consolidated Single 48dp Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Privacy Shield / Lock status icon (tapping opens compact Site Shield & DNT/GPC popover)
            Box {
                IconButton(
                    onClick = { showShieldPopover = true },
                    modifier = Modifier
                        .size(width = 40.dp, height = 48.dp)
                        .testTag("omnibox_shield_button")
                ) {
                    val shieldTint = when {
                        isIncognito -> CyberPurple
                        isHttp && !adblockEnabled -> silent.accentWarning
                        adblockEnabled || isHttps -> silent.accentSuccess
                        else -> silent.textMuted
                    }
                    Icon(
                        imageVector = when {
                            isIncognito -> Icons.Default.VisibilityOff
                            isHttps && adblockEnabled -> Icons.Default.Shield
                            isHttps -> Icons.Default.Lock
                            else -> Icons.Default.Shield
                        },
                        contentDescription = "Site Shield and Privacy Controls",
                        tint = shieldTint,
                        modifier = Modifier.size(20.dp)
                    )
                }

                DropdownMenu(
                    expanded = showShieldPopover,
                    onDismissRequest = { showShieldPopover = false },
                    modifier = Modifier
                        .width(268.dp)
                        .background(silent.cardBackground)
                        .testTag("omnibox_shield_popover")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentHost,
                                color = silent.textPrimary,
                                fontFamily = SilentSans,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            StatusBadge(
                                text = when {
                                    isIncognito -> "PRIVATE"
                                    isHttps -> "HTTPS"
                                    isHttp -> "HTTP"
                                    else -> "SHIELD"
                                },
                                color = when {
                                    isIncognito -> CyberPurple
                                    isHttps -> silent.accentSuccess
                                    isHttp -> silent.accentWarning
                                    else -> silent.accentInfo
                                },
                                isPulsing = false
                            )
                        }

                        Text(
                            text = buildString {
                                append(if (doNotTrackEnabled) "DNT: 1 • Sec-GPC: 1" else "DNT/GPC: Off")
                                append(" · ")
                                append("$blockedCount blocked")
                            },
                            color = if (doNotTrackEnabled) silent.accentSuccess else silent.textMuted,
                            fontFamily = SilentMono,
                            fontSize = 11.sp
                        )
                    }

                    HorizontalDivider(color = silent.barDivider, thickness = 0.5.dp)

                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Ad & Tracker Shield",
                                    color = silent.textPrimary,
                                    fontFamily = SilentSans,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = if (adblockEnabled) "ON" else "OFF",
                                    color = if (adblockEnabled) silent.accentSuccess else silent.textMuted,
                                    fontFamily = SilentSans,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        onClick = { onToggleAdblock() },
                        modifier = Modifier.testTag("omnibox_shield_adblock_item")
                    )

                    DropdownMenuItem(
                        text = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Private Browsing Mode",
                                    color = if (isIncognito) CyberPurple else silent.textPrimary,
                                    fontFamily = SilentSans,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = if (isIncognito) "ON" else "OFF",
                                    color = if (isIncognito) CyberPurple else silent.textMuted,
                                    fontFamily = SilentSans,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        },
                        onClick = {
                            showShieldPopover = false
                            onToggleIncognito()
                        },
                        modifier = Modifier.testTag("omnibox_shield_incognito_item")
                    )

                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Open Privacy Dashboard",
                                color = silent.accentInfo,
                                fontFamily = SilentSans,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        onClick = {
                            showShieldPopover = false
                            onOpenPrivacyDashboard()
                        },
                        modifier = Modifier.testTag("omnibox_shield_privacy_item")
                    )
                }
            }

            // Center: Clean URL / Search Pill (expands for typing & engine selection on focus)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(silent.cardBackground)
                    .border(
                        width = if (isFocused) 1.5.dp else 1.dp,
                        color = when {
                            isFocused && isIncognito -> CyberPurple
                            isFocused -> silent.primaryButtonBackground
                            isIncognito -> CyberPurple.copy(alpha = 0.55f)
                            else -> silent.cardBorder
                        },
                        shape = RoundedCornerShape(20.dp)
                    )
                    .padding(start = 10.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Show Search Engine picker when typing or blank, keep passive reading bar ultra-clean
                if (isFocused || !hasActiveUrl) {
                    Box {
                        Row(
                            modifier = Modifier
                                .heightIn(min = 32.dp)
                                .clip(CircleShape)
                                .background(Color(currentSearchEngine.brandColorHex).copy(alpha = 0.14f))
                                .clickable { showEngineMenu = true }
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentSearchEngine.iconLetter,
                                color = Color(currentSearchEngine.brandColorHex),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = SilentSans
                            )
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Select Search Engine",
                                tint = Color(currentSearchEngine.brandColorHex),
                                modifier = Modifier.size(14.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showEngineMenu,
                            onDismissRequest = { showEngineMenu = false },
                            modifier = Modifier.background(silent.topBarSurface)
                        ) {
                            SearchEngine.values().forEach { engine ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(engine.iconLetter, fontSize = 14.sp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = engine.displayName,
                                                color = if (engine == currentSearchEngine) silent.primaryButtonBackground else silent.textPrimary,
                                                fontWeight = if (engine == currentSearchEngine) FontWeight.Bold else FontWeight.Normal,
                                                fontFamily = SilentSans
                                            )
                                        }
                                    },
                                    onClick = {
                                        onSearchEngineSelected(engine)
                                        showEngineMenu = false
                                    }
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))
                }

                // URL / Search Input Field
                BasicTextField(
                    value = textInput,
                    onValueChange = {
                        textInput = it
                        onQueryChanged(it)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .onFocusChanged { focusState ->
                            isFocused = focusState.isFocused
                            if (focusState.isFocused) {
                                onQueryChanged(textInput)
                            } else {
                                onClearSuggestions()
                            }
                        }
                        .testTag("omnibox_input"),
                    singleLine = true,
                    textStyle = TextStyle(
                        color = if (!isFocused && textInput.isNotEmpty()) Color.Transparent else silent.textPrimary,
                        fontSize = 13.5.sp,
                        fontFamily = if (isFocused || textInput.contains("://") || textInput.contains(".")) SilentMono else SilentSans
                    ),
                    cursorBrush = SolidColor(silent.primaryButtonBackground),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            focusManager.clearFocus()
                            onClearSuggestions()
                            onUrlSubmit(textInput)
                        }
                    ),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (textInput.isEmpty()) {
                                val placeholderText = if (isIncognito) {
                                    "Private Search or address"
                                } else if (cleanStealthMode && currentSearchEngine == SearchEngine.SILENT) {
                                    "Search or enter address"
                                } else {
                                    "Search ${currentSearchEngine.displayName} or URL"
                                }
                                Text(
                                    text = placeholderText,
                                    color = silent.textMuted,
                                    fontFamily = SilentSans,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            } else if (!isFocused) {
                                Text(
                                    text = textInput,
                                    color = silent.textPrimary,
                                    fontFamily = if (textInput.contains("://") || textInput.contains(".")) SilentMono else SilentSans,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            innerTextField()
                        }
                    }
                )

                if (isFetchingSuggestions) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = silent.primaryButtonBackground,
                        strokeWidth = 1.5.dp
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }

                if (isFocused && textInput.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            textInput = ""
                            onQueryChanged("")
                        },
                        modifier = Modifier.size(width = 40.dp, height = 40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear Address",
                            tint = silent.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else if (activeTab?.isLoading == true) {
                    IconButton(
                        onClick = onStopLoading,
                        modifier = Modifier
                            .size(width = 40.dp, height = 40.dp)
                            .testTag("omnibox_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Stop Loading",
                            tint = silent.accentError,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = onReload,
                        modifier = Modifier
                            .size(width = 40.dp, height = 40.dp)
                            .testTag("omnibox_reload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Reload Page",
                            tint = silent.primaryButtonBackground,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Right: Tab switcher pill
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenTabsOverview() }
                    .testTag("tabs_overview_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(silent.cardBackground)
                        .border(1.5.dp, silent.textPrimary, RoundedCornerShape(7.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = openTabsCount.coerceAtLeast(1).let { if (it > 99) "99" else "$it" },
                        color = silent.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        fontFamily = SilentMono
                    )
                }
            }

            // Right: Overflow / Command Menu button
            IconButton(
                onClick = onOpenMenu,
                modifier = Modifier
                    .size(width = 40.dp, height = 48.dp)
                    .testTag("browser_menu_button")
            ) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "Browser Menu",
                    tint = silent.textPrimary
                )
            }
        }

        // Subtle Silent Search Auto-Route Indicator Pill (only shown while search field is focused)
        val routed = activeTab?.routedEngine
        if (isFocused && activeTab?.searchEngine == SearchEngine.SILENT && routed != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(routed.brandColorHex).copy(alpha = 0.12f))
                        .border(0.75.dp, Color(routed.brandColorHex).copy(alpha = 0.38f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                        .testTag("omnibox_routed_engine_badge")
                ) {
                    Text(
                        text = "⚡ Silent Search → ${routed.displayName}",
                        color = Color(routed.brandColorHex),
                        fontFamily = SilentSans,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Quick Search Engine Bar while typing
        AnimatedVisibility(
            visible = isFocused && textInput.isNotBlank(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(silent.cardBackground)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Search with:",
                        color = silent.textMuted,
                        fontFamily = SilentSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )

                    SearchEngine.values().forEach { engine ->
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(Color(engine.brandColorHex).copy(alpha = 0.14f))
                                .border(1.dp, Color(engine.brandColorHex).copy(alpha = 0.45f), CircleShape)
                                .clickable {
                                    focusManager.clearFocus()
                                    onClearSuggestions()
                                    onSearchWithEngine(textInput, engine)
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(engine.iconLetter, fontSize = 11.sp)
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = engine.displayName,
                                    color = Color(engine.brandColorHex),
                                    fontFamily = SilentSans,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        // Search Suggestions Overlay Card
        AnimatedVisibility(
            visible = isFocused && suggestions.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(silent.screenBackground)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                CyberCard(
                    borderColor = silent.cardBorder,
                    backgroundColor = silent.cardBackground
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Search Suggestions",
                                color = silent.primaryButtonBackground,
                                fontFamily = SilentSans,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${suggestions.size} results",
                                color = silent.textMuted,
                                fontFamily = SilentSans,
                                fontSize = 11.sp
                            )
                        }

                        HorizontalDivider(color = silent.barDivider, thickness = 0.5.dp)

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                        ) {
                            itemsIndexed(suggestions) { index, item ->
                                val (icon, iconTint) = when (item.type) {
                                    SuggestionType.DIRECT_URL -> Pair(Icons.Default.Language, silent.accentInfo)
                                    SuggestionType.BOOKMARK -> Pair(Icons.Default.Bookmark, silent.accentSuccess)
                                    SuggestionType.HISTORY -> Pair(Icons.Default.History, CyberBlue)
                                    SuggestionType.QUERY -> Pair(Icons.Default.Search, silent.textSecondary)
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable {
                                            focusManager.clearFocus()
                                            onClearSuggestions()
                                            onUrlSubmit(item.url ?: item.text)
                                        }
                                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                                        .testTag("suggestion_item_$index"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = iconTint,
                                        modifier = Modifier.size(18.dp)
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.text,
                                            color = silent.textPrimary,
                                            fontFamily = SilentSans,
                                            fontSize = 13.5.sp,
                                            fontWeight = if (item.type == SuggestionType.QUERY) FontWeight.Normal else FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.url != null && item.url != item.text) {
                                            Text(
                                                text = item.url,
                                                color = silent.textMuted,
                                                fontFamily = SilentMono,
                                                fontSize = 10.5.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(6.dp))

                                    StatusBadge(
                                        text = item.sourceEngine,
                                        color = when (item.type) {
                                            SuggestionType.BOOKMARK -> silent.accentSuccess
                                            SuggestionType.HISTORY -> CyberBlue
                                            SuggestionType.DIRECT_URL -> silent.accentInfo
                                            SuggestionType.QUERY -> CyberOrange
                                        },
                                        isPulsing = false
                                    )

                                    IconButton(
                                        onClick = {
                                            textInput = item.text
                                            onQueryChanged(item.text)
                                        },
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.NorthWest,
                                            contentDescription = "Insert into search bar",
                                            tint = silent.textMuted,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
