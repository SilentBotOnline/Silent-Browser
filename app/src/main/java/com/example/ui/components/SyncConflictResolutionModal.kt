package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SyncProblem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.ConflictTimestampRelation
import com.example.data.model.SyncConflictItem
import com.example.data.model.SyncConflictResolution
import com.example.data.model.SyncConflictResolver
import com.example.ui.theme.SilentMono
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncConflictResolutionModal(
    conflict: SyncConflictItem,
    onResolve: (SyncConflictResolution) -> Unit,
    onDismiss: () -> Unit,
    remainingCount: Int = 1,
    isProcessing: Boolean = false
) {
    val silent = MaterialTheme.silentColors
    val dateFormatter = remember { SimpleDateFormat("MMM dd, yyyy • HH:mm:ss", Locale.getDefault()) }
    val localTimeLabel = remember(conflict.localTimestamp) {
        if (conflict.localTimestamp > 0L) dateFormatter.format(Date(conflict.localTimestamp)) else "No local timestamp"
    }
    val remoteTimeLabel = remember(conflict.remoteTimestamp) {
        if (conflict.remoteTimestamp > 0L) dateFormatter.format(Date(conflict.remoteTimestamp)) else "No remote timestamp"
    }
    val timestampRelation = remember(conflict.localTimestamp, conflict.remoteTimestamp) {
        SyncConflictResolver.classifyTimestampMismatch(
            localTimestamp = conflict.localTimestamp,
            remoteTimestamp = conflict.remoteTimestamp
        )
    }
    val timestampDelta = remember(conflict.localTimestamp, conflict.remoteTimestamp) {
        SyncConflictResolver.formatTimestampDelta(
            localTimestamp = conflict.localTimestamp,
            remoteTimestamp = conflict.remoteTimestamp
        )
    }
    val mergePreview = remember(conflict) {
        SyncConflictResolver.resolveConflict(conflict, SyncConflictResolution.MERGE)
    }
    val localIsAuthoritative = timestampRelation != ConflictTimestampRelation.REMOTE_NEWER

    Dialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = silent.topBarSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, silent.cardBorder),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .testTag("sync_conflict_resolution_modal")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(silent.badgeWarningBackground)
                                .border(1.dp, silent.badgeWarningBorder, RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SyncProblem,
                                contentDescription = "Record Sync Conflict",
                                tint = silent.accentWarning,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Resolve Sync Conflict",
                                    color = silent.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = SilentSans,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (remainingCount > 1) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(silent.badgeWarningBackground)
                                            .border(1.dp, silent.badgeWarningBorder, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "$remainingCount left",
                                            color = silent.accentWarning,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentMono
                                        )
                                    }
                                }
                                AnimatedVisibility(
                                    visible = isProcessing,
                                    enter = fadeIn(tween(220)) + expandHorizontally(tween(220)),
                                    exit = fadeOut(tween(180)) + shrinkHorizontally(tween(180))
                                ) {
                                    StatusBadge(
                                        text = "Syncing...",
                                        color = silent.accentInfo,
                                        isActivePulse = true,
                                        modifier = Modifier.testTag("sync_resolution_dialog_sync_pill")
                                    )
                                }
                            }
                            Text(
                                text = "Compare local and cloud fields to pick a resolution",
                                color = silent.textSecondary,
                                fontSize = 12.sp,
                                fontFamily = SilentSans,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        enabled = !isProcessing,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("sync_resolution_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Conflict Resolution Modal",
                            tint = silent.textMuted
                        )
                    }
                }

                // Target record metadata bar
                Surface(
                    color = silent.cardBackground,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, silent.cardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(silent.badgeWarningBackground)
                                        .border(1.dp, silent.badgeWarningBorder, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = conflict.itemType.replaceFirstChar { it.uppercase(Locale.US) },
                                        color = silent.accentWarning,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SilentSans
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(silent.badgeSuccessBackground)
                                        .border(1.dp, silent.badgeSuccessBorder, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (localIsAuthoritative) timestampRelation.badgeLabel else "This Device Priority",
                                        color = silent.accentSuccess,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SilentSans
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Schedule,
                                    contentDescription = null,
                                    tint = silent.textMuted,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = timestampDelta,
                                    color = silent.textSecondary,
                                    fontSize = 10.sp,
                                    fontFamily = SilentMono
                                )
                            }
                        }

                        Text(
                            text = conflict.url,
                            color = silent.textPrimary,
                            fontSize = 11.sp,
                            fontFamily = SilentMono,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Local Record Panel
                ConflictRecordComparisonCard(
                    badgeLabel = "This Device",
                    timestampLabel = localTimeLabel,
                    timestampMillis = conflict.localTimestamp,
                    titleValue = conflict.localTitle.ifBlank { conflict.url },
                    folderValue = conflict.localFolder,
                    categoryValue = conflict.localCategory,
                    isPinned = conflict.localIsPinned,
                    visitCount = conflict.localVisitCount,
                    itemType = conflict.itemType,
                    isLocal = true,
                    modifier = Modifier.testTag("sync_resolution_local_card")
                )

                // Remote Record Panel
                ConflictRecordComparisonCard(
                    badgeLabel = "Cloud Remote",
                    timestampLabel = remoteTimeLabel,
                    timestampMillis = conflict.remoteTimestamp,
                    titleValue = conflict.remoteTitle.ifBlank { conflict.url },
                    folderValue = conflict.remoteFolder,
                    categoryValue = conflict.remoteCategory,
                    isPinned = conflict.remoteIsPinned,
                    visitCount = conflict.remoteVisitCount,
                    itemType = conflict.itemType,
                    isLocal = false,
                    modifier = Modifier.testTag("sync_resolution_remote_card")
                )

                // Merge Outcome Preview
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        color = silent.chipSelectedBackground,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, silent.chipSelectedBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = null,
                                    tint = silent.chipSelectedContent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Merge Preview",
                                    color = silent.chipSelectedContent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = SilentSans
                                )
                            }
                            Text(
                                text = "Result: ${mergePreview.winnerTitle}",
                                color = silent.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = SilentSans,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Folder: ${mergePreview.winnerFolder} • Category: ${mergePreview.winnerCategory} • Visits: ${mergePreview.winnerVisitCount}",
                                color = silent.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = SilentSans,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                HorizontalDivider(color = silent.barDivider, thickness = 1.dp)

                // Strategy Action Buttons: Keep Local, Use Remote, Merge
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onResolve(SyncConflictResolution.KEEP_LOCAL) },
                            enabled = !isProcessing,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = silent.primaryButtonBackground,
                                contentColor = silent.primaryButtonContent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sync_resolution_keep_local_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Keep Local",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedButton(
                            onClick = { onResolve(SyncConflictResolution.USE_REMOTE) },
                            enabled = !isProcessing,
                            border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = silent.secondaryButtonBackground,
                                contentColor = silent.secondaryButtonContent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sync_resolution_use_remote_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Use Remote",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onResolve(SyncConflictResolution.MERGE) },
                            enabled = !isProcessing,
                            border = BorderStroke(1.dp, silent.chipSelectedBorder),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = silent.chipSelectedBackground,
                                contentColor = silent.chipSelectedContent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("sync_resolution_merge_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.MergeType,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Merge Both Records",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        TextButton(
                            onClick = onDismiss,
                            enabled = !isProcessing,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sync_resolution_cancel_button")
                        ) {
                            Text(
                                text = "Cancel",
                                color = silent.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConflictRecordComparisonCard(
    badgeLabel: String,
    timestampLabel: String,
    timestampMillis: Long,
    titleValue: String,
    folderValue: String,
    categoryValue: String,
    isPinned: Boolean,
    visitCount: Int,
    itemType: String,
    isLocal: Boolean,
    modifier: Modifier = Modifier
) {
    val silent = MaterialTheme.silentColors
    Surface(
        color = if (isLocal) silent.badgeSuccessBackground else silent.screenBackground,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isLocal) silent.badgeSuccessBorder else silent.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = badgeLabel,
                    color = if (isLocal) silent.accentSuccess else silent.accentInfo,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SilentSans
                )
                Text(
                    text = timestampLabel,
                    color = silent.textSecondary,
                    fontSize = 10.sp,
                    fontFamily = SilentMono
                )
            }

            Text(
                text = titleValue,
                color = silent.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = SilentSans,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val metaSummary = when (itemType.lowercase(Locale.US)) {
                    "theme" -> "Preset ID: $folderValue • Timestamp: ${timestampMillis}ms"
                    "bookmark" -> "Folder: $folderValue • Category: $categoryValue • ${if (isPinned) "Pinned" else "Standard"} • Visits: $visitCount"
                    else -> "Category: $categoryValue • Visits: $visitCount • ${timestampMillis}ms"
                }
                Text(
                    text = metaSummary,
                    color = silent.textMuted,
                    fontSize = 11.sp,
                    fontFamily = SilentSans,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
