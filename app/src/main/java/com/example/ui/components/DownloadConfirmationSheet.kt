package com.example.ui.components

import android.net.Uri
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.download.ApkInstallerHelper
import com.example.data.download.DetectedMediaStream
import com.example.data.download.DownloadPreferencesStore
import com.example.data.download.MediaSnifferBridge
import com.example.data.download.PendingDownloadRequest
import com.example.data.download.VideoQualityOption
import com.example.data.download.VideoQualityTier
import com.example.data.model.DownloadCategory
import com.example.data.model.DownloadItem
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.SilentMono
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadConfirmationBottomSheet(
    request: PendingDownloadRequest,
    currentLocationUri: String,
    currentLocationLabel: String,
    onDismiss: () -> Unit,
    onConfirmDownload: (fileName: String, locationUri: String, alwaysSaveWithoutAsking: Boolean, selectedQuality: VideoQualityOption?) -> Unit
) {
    val context = LocalContext.current
    val silent = MaterialTheme.silentColors
    var editableFileName by remember(request.id) { mutableStateOf(request.suggestedFileName) }
    var selectedLocationUri by remember(request.id, currentLocationUri) { mutableStateOf(currentLocationUri) }
    var selectedLocationLabel by remember(request.id, currentLocationLabel) { mutableStateOf(currentLocationLabel) }
    var alwaysSaveToFolder by remember(request.id) { mutableStateOf(false) }
    var selectedOption by remember(request.id) {
        mutableStateOf(
            request.qualityOptions.firstOrNull { it.tier == request.selectedQualityTier && it.isAvailable }
                ?: request.qualityOptions.firstOrNull { it.isAvailable }
        )
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            val uriStr = treeUri.toString()
            selectedLocationUri = uriStr
            selectedLocationLabel = DownloadPreferencesStore.resolveFolderLabel(context, uriStr)
        }
    }

    val isApk = request.category == DownloadCategory.APKS ||
        ApkInstallerHelper.isApkFile(editableFileName, request.mimeType)
    val isVideo = request.category == DownloadCategory.VIDEOS
    val isAudioSelected = selectedOption?.tier == VideoQualityTier.AUDIO_ONLY
    val effectiveSizeBytes = selectedOption?.estimatedBytes ?: request.contentLength
    val (typeBadgeLabel, typeIcon, typeAccent) = when {
        isApk -> Triple("APK Package", Icons.Default.Android, silent.accentWarning)
        isAudioSelected -> Triple("Audio · M4A", Icons.Default.MusicNote, silent.accentSuccess)
        isVideo -> Triple(
            selectedOption?.tier?.shortLabel?.let { "Video · $it" }
                ?: if (request.detectedResolution.isNotBlank()) "Video · ${request.detectedResolution}" else "Video",
            Icons.Default.Movie,
            CyberBlue
        )
        else -> Triple("Audio / File", Icons.Default.Description, silent.accentInfo)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = silent.cardBackground,
        contentColor = silent.textPrimary,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .imePadding()
                .navigationBarsPadding()
                .testTag("download_confirmation_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(typeAccent.copy(alpha = 0.14f))
                            .border(1.dp, typeAccent.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = typeIcon,
                            contentDescription = typeBadgeLabel,
                            tint = typeAccent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Confirm Download",
                            color = silent.textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )
                        Text(
                            text = buildString {
                                append(if (request.sourceDomain.isNotBlank()) request.sourceDomain else "Web source")
                                append(" · ")
                                append(
                                    if (effectiveSizeBytes > 0L) ApkInstallerHelper.formatFileSize(effectiveSizeBytes)
                                    else "Size detected on transfer"
                                )
                            },
                            color = silent.textSecondary,
                            fontSize = 11.5.sp,
                            fontFamily = SilentSans,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                StatusBadge(text = typeBadgeLabel, color = typeAccent)
            }

            if (isApk) {
                Surface(
                    color = silent.badgeWarningBackground,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, silent.badgeWarningBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = silent.accentWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "SHA-256 checksum will be verified on completion. Only download APKs from trusted publishers.",
                            color = silent.textPrimary,
                            fontSize = 11.sp,
                            fontFamily = SilentSans
                        )
                    }
                }
            }

            OutlinedTextField(
                value = editableFileName,
                onValueChange = { editableFileName = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("download_confirm_filename_input"),
                label = { Text("File Name", color = silent.textSecondary, fontSize = 12.sp) },
                singleLine = true,
                textStyle = TextStyle(
                    color = silent.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = SilentMono
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = silent.primaryButtonBackground,
                    unfocusedBorderColor = silent.cardBorder,
                    focusedContainerColor = silent.screenBackground,
                    unfocusedContainerColor = silent.screenBackground
                )
            )

            if (isVideo && request.qualityOptions.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Quality & Format",
                        color = silent.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = SilentSans
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("download_confirm_quality_row"),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        request.qualityOptions.forEach { option ->
                            val isSelected = selectedOption?.tier == option.tier
                            val isEnabled = option.isAvailable
                            val bg = when {
                                !isEnabled -> silent.screenBackground.copy(alpha = 0.55f)
                                isSelected -> silent.chipSelectedBackground
                                else -> silent.screenBackground
                            }
                            val borderColor = when {
                                !isEnabled -> silent.cardBorder.copy(alpha = 0.45f)
                                isSelected -> silent.chipSelectedBorder
                                else -> silent.cardBorder
                            }
                            val titleColor = when {
                                !isEnabled -> silent.textMuted
                                isSelected -> silent.chipSelectedContent
                                else -> silent.textPrimary
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bg)
                                    .border(1.dp, borderColor, RoundedCornerShape(10.dp))
                                    .clickable(enabled = isEnabled) {
                                        selectedOption = option
                                        editableFileName = MediaSnifferBridge.applyQualityToFileName(
                                            editableFileName,
                                            option.tier
                                        )
                                    }
                                    .padding(horizontal = 4.dp, vertical = 8.dp)
                                    .testTag("quality_chip_${option.tier.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = option.tier.shortLabel,
                                    color = titleColor,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = SilentSans,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isEnabled) option.formattedEstimatedSize else "N/A",
                                    color = if (isEnabled && isSelected) silent.primaryButtonBackground else silent.textMuted,
                                    fontSize = 9.5.sp,
                                    fontFamily = SilentMono,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Save Location Selector Chip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(silent.screenBackground)
                    .border(1.dp, silent.cardBorder, RoundedCornerShape(12.dp))
                    .clickable { runCatching { folderPickerLauncher.launch(null) } }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("download_confirm_folder_chip"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = "Save Location",
                        tint = silent.accentInfo,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Save Location",
                            color = silent.textMuted,
                            fontSize = 10.5.sp,
                            fontFamily = SilentSans
                        )
                        Text(
                            text = selectedLocationLabel,
                            color = silent.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            fontFamily = SilentSans,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = "Change",
                    color = silent.primaryButtonBackground,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SilentSans
                )
            }

            // Always save without asking checkbox
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { alwaysSaveToFolder = !alwaysSaveToFolder }
                    .padding(horizontal = 4.dp)
                    .testTag("download_confirm_always_save_checkbox"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = alwaysSaveToFolder,
                    onCheckedChange = { alwaysSaveToFolder = it },
                    colors = CheckboxDefaults.colors(
                        checkedColor = silent.primaryButtonBackground,
                        uncheckedColor = silent.textMuted
                    )
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Always save to this folder without asking",
                    color = silent.textPrimary,
                    fontSize = 12.5.sp,
                    fontFamily = SilentSans
                )
            }

            HorizontalDivider(color = silent.barDivider, thickness = 0.5.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("download_confirm_cancel_btn"),
                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = silent.secondaryButtonBackground,
                        contentColor = silent.secondaryButtonContent
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Cancel", fontWeight = FontWeight.SemiBold, fontFamily = SilentSans)
                }

                Button(
                    onClick = {
                        onConfirmDownload(
                            editableFileName.trim().ifBlank { request.suggestedFileName },
                            selectedLocationUri,
                            alwaysSaveToFolder,
                            selectedOption
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("download_confirm_start_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.primaryButtonBackground,
                        contentColor = silent.primaryButtonContent
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Download Now", fontWeight = FontWeight.Bold, fontFamily = SilentSans)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectedVideosSheet(
    streams: List<DetectedMediaStream>,
    onDismiss: () -> Unit,
    onDownloadStream: (DetectedMediaStream) -> Unit
) {
    val silent = MaterialTheme.silentColors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
                .testTag("detected_videos_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Detected Page Videos (${streams.size})",
                color = silent.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = SilentSans
            )
            streams.forEachIndexed { index, stream ->
                Surface(
                    color = silent.screenBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, silent.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDownloadStream(stream) }
                        .testTag("detected_video_item_$index")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(CyberBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Movie, contentDescription = null, tint = CyberBlue, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stream.title.ifBlank { "Page Video" },
                                color = silent.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stream.url,
                                color = silent.textMuted,
                                fontSize = 10.5.sp,
                                fontFamily = SilentMono,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        StatusBadge(text = stream.shortBadgeLabel, color = CyberBlue)
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Download Video",
                            tint = silent.primaryButtonBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun ApkVerificationDialog(
    item: DownloadItem,
    onDismiss: () -> Unit,
    onOpenSourcePage: () -> Unit,
    onOpenDownloadsFolder: () -> Unit
) {
    val silent = MaterialTheme.silentColors
    val meta = remember(item) { ApkInstallerHelper.buildPackageMetadata(item) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = silent.cardBackground,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Android, contentDescription = null, tint = silent.accentSuccess, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "APK Security & Verification",
                    color = silent.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SilentSans
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = meta.fileName,
                    color = silent.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = SilentMono
                )
                Text(
                    text = "Size: ${meta.formattedSize} · Source: ${meta.sourceDomain}",
                    color = silent.textSecondary,
                    fontSize = 11.5.sp,
                    fontFamily = SilentSans
                )
                Surface(
                    color = silent.screenBackground,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, silent.cardBorder)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("SHA-256 Checksum Preview", color = silent.textMuted, fontSize = 10.sp)
                        Text(
                            text = meta.sha256Preview,
                            color = silent.accentSuccess,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentMono
                        )
                    }
                }
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = silent.accentWarning, modifier = Modifier.size(16.dp).padding(top = 2.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = meta.safetyNote,
                        color = silent.textSecondary,
                        fontSize = 11.sp,
                        fontFamily = SilentSans
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onOpenSourcePage,
                colors = ButtonDefaults.buttonColors(
                    containerColor = silent.primaryButtonBackground,
                    contentColor = silent.primaryButtonContent
                ),
                modifier = Modifier.testTag("apk_verify_open_source_btn")
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("View Official Source", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onOpenDownloadsFolder) {
                    Text("Files App", color = silent.accentInfo)
                }
                TextButton(onClick = onDismiss) {
                    Text("Close", color = silent.textMuted)
                }
            }
        }
    )
}
