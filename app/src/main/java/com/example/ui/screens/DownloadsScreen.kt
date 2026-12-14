package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.download.ApkInstallerHelper
import com.example.data.model.DownloadCategory
import com.example.data.model.DownloadItem
import com.example.data.model.DownloadStatus
import com.example.ui.components.ApkVerificationDialog
import com.example.ui.components.CyberCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.SilentMono
import com.example.ui.theme.SilentSans
import com.example.ui.theme.cyberAtmosphericBrush
import com.example.ui.theme.silentColors
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.ScreenDestination
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DownloadsScreen(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val silent = MaterialTheme.silentColors
    val themePreset by viewModel.selectedThemePreset.collectAsState()
    val downloads by viewModel.downloads.collectAsState()
    val downloadPrefs by viewModel.downloadPrefs.collectAsState()

    var selectedCategory by remember { mutableStateOf(DownloadCategory.ALL) }
    var verifyApkTarget by remember { mutableStateOf<DownloadItem?>(null) }
    var showAddUrlDialog by remember { mutableStateOf(false) }
    var directUrlInput by remember { mutableStateOf("") }
    var customLocationInput by remember(downloadPrefs.downloadLocationUri) {
        mutableStateOf(downloadPrefs.downloadLocationUri)
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            viewModel.setDownloadLocation(treeUri.toString())
            Toast.makeText(context, "Download folder updated", Toast.LENGTH_SHORT).show()
        }
    }

    val filteredDownloads = remember(downloads, selectedCategory) {
        when (selectedCategory) {
            DownloadCategory.ALL -> downloads
            else -> downloads.filter { it.category == selectedCategory }
        }
    }
    val hasCompletedOrFailed = remember(downloads) {
        downloads.any {
            it.status == DownloadStatus.COMPLETED ||
                it.status == DownloadStatus.CANCELLED ||
                it.status == DownloadStatus.FAILED
        }
    }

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
            Column(modifier = Modifier.background(silent.topBarSurface).statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.navigateTo(ScreenDestination.BROWSER) },
                        modifier = Modifier.size(48.dp).testTag("downloads_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = silent.textPrimary
                        )
                    }

                    Text(
                        text = "Downloads",
                        color = silent.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SilentSans,
                        modifier = Modifier.weight(1f).padding(start = 4.dp)
                    )

                    TextButton(
                        onClick = { viewModel.clearCompletedDownloads() },
                        enabled = hasCompletedOrFailed,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("downloads_clear_completed_btn")
                    ) {
                        Text(
                            text = "Clear Completed",
                            color = if (hasCompletedOrFailed) silent.primaryButtonBackground else silent.textMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = SilentSans
                        )
                    }

                    IconButton(
                        onClick = { showAddUrlDialog = true },
                        modifier = Modifier.size(48.dp).testTag("test_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Download from URL",
                            tint = silent.primaryButtonBackground
                        )
                    }
                }

                // Category Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DownloadCategory.entries.forEach { category ->
                        val isSelected = selectedCategory == category
                        val count = remember(downloads, category) {
                            if (category == DownloadCategory.ALL) downloads.size
                            else downloads.count { it.category == category }
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isSelected) silent.chipSelectedBackground
                                    else silent.chipDefaultBackground
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) silent.chipSelectedBorder else silent.cardBorder,
                                    CircleShape
                                )
                                .clickable { selectedCategory = category }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                                .testTag("downloads_filter_${category.name.lowercase(Locale.US)}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${category.label} ($count)",
                                color = if (isSelected) silent.chipSelectedContent else silent.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                fontFamily = SilentSans
                            )
                        }
                    }
                }
                HorizontalDivider(color = silent.barDivider, thickness = 0.5.dp)
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .testTag("downloads_lazy_column"),
            contentPadding = PaddingValues(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Save Folder Summary Strip
            item(key = "downloads_storage_banner") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = silent.cardBackground,
                    border = BorderStroke(1.dp, silent.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(silent.accentInfo.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Folder,
                                contentDescription = "Save Folder",
                                tint = silent.accentInfo,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Saving to ${downloadPrefs.downloadLocationLabel}",
                                color = silent.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = SilentSans
                            )
                            Text(
                                text = buildString {
                                    append(if (downloadPrefs.askWhereToSave) "Ask before saving" else "Instant save")
                                    if (downloadPrefs.wifiOnlyDownloads) append(" · Wi-Fi only")
                                    if (downloadPrefs.smartVideoSniffer) append(" · Video detector ON")
                                },
                                color = silent.textMuted,
                                fontSize = 11.sp,
                                fontFamily = SilentSans,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        OutlinedButton(
                            onClick = { runCatching { folderPickerLauncher.launch(null) } },
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .testTag("downloads_change_folder_btn"),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Folder",
                                color = silent.primaryButtonBackground,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = SilentSans
                            )
                        }
                    }
                }
            }

            if (filteredDownloads.isEmpty()) {
                item(key = "downloads_empty_state") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = silent.cardBackground,
                        border = BorderStroke(1.dp, silent.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .padding(top = 12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = when (selectedCategory) {
                                    DownloadCategory.VIDEOS -> Icons.Default.Movie
                                    DownloadCategory.APKS -> Icons.Default.Android
                                    else -> Icons.Default.Download
                                },
                                contentDescription = null,
                                tint = silent.textMuted,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = when (selectedCategory) {
                                    DownloadCategory.ALL -> "No downloads yet"
                                    DownloadCategory.VIDEOS -> "No videos downloaded yet"
                                    DownloadCategory.APKS -> "No APK packages yet"
                                    DownloadCategory.FILES -> "No audio or files downloaded yet"
                                },
                                color = silent.textPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = SilentSans
                            )
                            Text(
                                text = "Files, website videos, and verified packages downloaded while browsing will appear here.",
                                color = silent.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = SilentSans
                            )
                        }
                    }
                }
            } else {
                items(filteredDownloads, key = { it.id }) { item ->
                    DownloadItemCard(
                        modifier = Modifier.widthIn(max = 720.dp),
                        item = item,
                        onPause = { viewModel.pauseDownload(item.id) },
                        onResume = { viewModel.resumeDownload(item.id) },
                        onCancel = { viewModel.cancelDownload(item.id) },
                        onDelete = { viewModel.deleteDownload(item.id) },
                        onPrimaryAction = {
                            if (item.isApkPackage) {
                                verifyApkTarget = item
                            } else {
                                ApkInstallerHelper.openNonApkDownloadedFile(context, item).onFailure { err ->
                                    Toast.makeText(
                                        context,
                                        err.localizedMessage ?: "No app found to open ${item.fileName}",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        onShare = {
                            ApkInstallerHelper.shareDownloadedFile(context, item).onFailure {
                                Toast.makeText(context, "Unable to share ${item.fileName}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        }
    }

    if (showAddUrlDialog) {
        AlertDialog(
            onDismissRequest = { showAddUrlDialog = false },
            containerColor = silent.cardBackground,
            title = {
                Text(
                    text = "Direct Download & Folder",
                    color = silent.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SilentSans
                )
            },
            text = {
                Column(
                    modifier = Modifier.imePadding(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = directUrlInput,
                        onValueChange = { directUrlInput = it },
                        modifier = Modifier.fillMaxWidth().testTag("direct_download_url_input"),
                        label = { Text("File URL", color = silent.textSecondary) },
                        placeholder = { Text("https://example.com/file.zip", color = silent.textMuted) },
                        singleLine = true,
                        textStyle = TextStyle(color = silent.textPrimary, fontSize = 12.sp, fontFamily = SilentMono),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = silent.primaryButtonBackground,
                            unfocusedBorderColor = silent.cardBorder,
                            focusedContainerColor = silent.screenBackground,
                            unfocusedContainerColor = silent.screenBackground
                        )
                    )

                    OutlinedTextField(
                        value = customLocationInput,
                        onValueChange = { customLocationInput = it },
                        modifier = Modifier.fillMaxWidth().testTag("download_location_input"),
                        label = { Text("Directory / SAF URI", color = silent.textSecondary) },
                        singleLine = true,
                        textStyle = TextStyle(color = silent.textPrimary, fontSize = 11.5.sp, fontFamily = SilentMono),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = silent.accentInfo,
                            unfocusedBorderColor = silent.cardBorder,
                            focusedContainerColor = silent.screenBackground,
                            unfocusedContainerColor = silent.screenBackground
                        )
                    )

                    OutlinedButton(
                        onClick = {
                            if (customLocationInput.isNotBlank()) {
                                viewModel.setDownloadLocation(customLocationInput.trim())
                                Toast.makeText(context, "Save location updated", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp).testTag("save_download_location_button"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Save Directory Path", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (directUrlInput.isNotBlank()) {
                            viewModel.requestWebDownload(url = directUrlInput.trim())
                            directUrlInput = ""
                            showAddUrlDialog = false
                        }
                    },
                    modifier = Modifier.testTag("start_direct_download_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.primaryButtonBackground,
                        contentColor = silent.primaryButtonContent
                    )
                ) {
                    Text("Download", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddUrlDialog = false }) {
                    Text("Close", color = silent.textSecondary)
                }
            }
        )
    }

    verifyApkTarget?.let { apkItem ->
        ApkVerificationDialog(
            item = apkItem,
            onDismiss = { verifyApkTarget = null },
            onOpenSourcePage = {
                verifyApkTarget = null
                ApkInstallerHelper.openExternalSourceUrl(context, apkItem.url).onFailure {
                    Toast.makeText(context, "Could not open external source link", Toast.LENGTH_SHORT).show()
                }
            },
            onOpenDownloadsFolder = {
                verifyApkTarget = null
                ApkInstallerHelper.openDownloadsFolder(context).onFailure {
                    Toast.makeText(context, "System Files app unavailable", Toast.LENGTH_SHORT).show()
                }
            }
        )
    }
}

@Composable
fun DownloadItemCard(
    item: DownloadItem,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit,
    onPrimaryAction: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val silent = MaterialTheme.silentColors
    var showOverflowMenu by remember { mutableStateOf(false) }

    val statusColor = when (item.status) {
        DownloadStatus.DOWNLOADING -> silent.accentInfo
        DownloadStatus.COMPLETED -> silent.accentSuccess
        DownloadStatus.PAUSED -> silent.accentWarning
        else -> silent.accentError
    }
    val (categoryIcon, categoryTint) = when {
        item.isApkPackage -> Icons.Default.Android to silent.accentWarning
        item.isAudioMedia -> Icons.Default.MusicNote to silent.accentSuccess
        item.isVideoMedia -> Icons.Default.Movie to CyberBlue
        else -> Icons.Default.Description to silent.accentInfo
    }
    val formattedDate = remember(item.timestamp) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(item.timestamp))
    }

    CyberCard(
        modifier = modifier,
        borderColor = if (item.status == DownloadStatus.DOWNLOADING) statusColor else silent.cardBorder,
        backgroundColor = silent.cardBackground
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 44dp Category Icon Badge
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(categoryTint.copy(alpha = 0.14f))
                        .border(1.dp, categoryTint.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon,
                        contentDescription = item.category.label,
                        tint = categoryTint,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Middle Metadata Column
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = item.fileName,
                        color = silent.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontFamily = SilentSans
                    )

                    val sizeLabel = if (item.totalBytes > 0L) {
                        if (item.status == DownloadStatus.DOWNLOADING) {
                            "${ApkInstallerHelper.formatFileSize(item.downloadedBytes)} / ${ApkInstallerHelper.formatFileSize(item.totalBytes)}"
                        } else {
                            ApkInstallerHelper.formatFileSize(item.totalBytes)
                        }
                    } else if (item.downloadedBytes > 0L) {
                        ApkInstallerHelper.formatFileSize(item.downloadedBytes)
                    } else {
                        item.status.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        StatusBadge(
                            text = item.resolvedFormatBadge,
                            color = categoryTint,
                            isPulsing = false
                        )
                        Text(
                            text = buildString {
                                append(sizeLabel)
                                append(" · ")
                                append(formattedDate)
                                if (item.sourceDomain.isNotBlank()) {
                                    append(" · ")
                                    append(item.sourceDomain)
                                }
                            },
                            color = silent.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontFamily = SilentSans
                        )
                    }

                    if (item.status == DownloadStatus.DOWNLOADING) {
                        Text(
                            text = String.format(Locale.US, "%d%% · %.0f KB/s", item.progressPercent, item.speedKbps),
                            color = silent.accentInfo,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = SilentMono
                        )
                    } else if (item.status != DownloadStatus.COMPLETED) {
                        StatusBadge(
                            text = item.status.name.lowercase(Locale.US).replaceFirstChar { it.uppercase() },
                            color = statusColor,
                            isPulsing = false
                        )
                    }
                }

                // Right-Aligned Primary Action Pill + Overflow Menu
                Row(verticalAlignment = Alignment.CenterVertically) {
                    when (item.status) {
                        DownloadStatus.COMPLETED -> {
                            if (onPrimaryAction != null) {
                                Button(
                                    onClick = onPrimaryAction,
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (item.isApkPackage) silent.accentWarning.copy(alpha = 0.16f)
                                        else silent.primaryButtonBackground,
                                        contentColor = if (item.isApkPackage) silent.accentWarning
                                        else silent.primaryButtonContent
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 38.dp)
                                        .testTag(
                                            if (item.isApkPackage) "download_verify_apk_btn_${item.id}"
                                            else "download_open_btn_${item.id}"
                                        )
                                ) {
                                    Icon(
                                        imageVector = if (item.isApkPackage) Icons.Default.VerifiedUser else Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (item.isApkPackage) "Verify" else "Open",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SilentSans
                                    )
                                }
                            }
                        }
                        DownloadStatus.DOWNLOADING -> {
                            IconButton(onClick = onPause, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Default.Pause, contentDescription = "Pause", tint = silent.accentWarning, modifier = Modifier.size(20.dp))
                            }
                        }
                        DownloadStatus.PAUSED -> {
                            IconButton(onClick = onResume, modifier = Modifier.size(44.dp)) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Resume", tint = silent.accentInfo, modifier = Modifier.size(20.dp))
                            }
                        }
                        else -> Unit
                    }

                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.size(44.dp).testTag("download_item_menu_btn_${item.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "More download options",
                                tint = silent.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            if (item.status == DownloadStatus.COMPLETED && onPrimaryAction != null) {
                                DropdownMenuItem(
                                    text = { Text(if (item.isApkPackage) "Verify APK Source" else "Open File") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (item.isApkPackage) Icons.Default.VerifiedUser else Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {
                                        showOverflowMenu = false
                                        onPrimaryAction()
                                    }
                                )
                            }
                            if (item.status == DownloadStatus.COMPLETED && onShare != null) {
                                DropdownMenuItem(
                                    text = { Text("Share") },
                                    leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onShare()
                                    }
                                )
                            }
                            if (item.status == DownloadStatus.DOWNLOADING) {
                                DropdownMenuItem(
                                    text = { Text("Pause") },
                                    leadingIcon = { Icon(Icons.Default.Pause, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onPause()
                                    }
                                )
                            }
                            if (item.status == DownloadStatus.PAUSED) {
                                DropdownMenuItem(
                                    text = { Text("Resume") },
                                    leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onResume()
                                    }
                                )
                            }
                            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED) {
                                DropdownMenuItem(
                                    text = { Text("Cancel") },
                                    leadingIcon = { Icon(Icons.Default.Close, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onCancel()
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Delete", color = silent.accentError) },
                                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = silent.accentError) },
                                onClick = {
                                    showOverflowMenu = false
                                    onDelete()
                                }
                            )
                        }
                    }
                }
            }

            if (item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.PAUSED) {
                LinearProgressIndicator(
                    progress = { item.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = statusColor,
                    trackColor = silent.barDivider
                )
            }

            if (item.isApkPackage && !item.sha256Hex.isNullOrBlank()) {
                Surface(
                    color = silent.screenBackground,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, silent.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "SHA-256: ${item.sha256Hex.take(12)}…${item.sha256Hex.takeLast(8)}",
                        color = silent.accentSuccess,
                        fontSize = 10.5.sp,
                        fontFamily = SilentMono,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            if (!item.errorMessage.isNullOrBlank() && item.status == DownloadStatus.FAILED) {
                Text(
                    text = item.errorMessage,
                    color = silent.accentError,
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
