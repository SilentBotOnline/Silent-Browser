package com.example.ui.components

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.security.PermissionOnboardingManager
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors

/**
 * Clean 2-step First-Run Onboarding & Permission Gate Dialog:
 * Step 1: Accept Terms & activate Silent Privacy Shield
 * Step 2: Grant Notifications (Android 13+) & optional Default Browser role (RoleManager)
 */
@Composable
fun PermissionGateDialog(
    onOpenTerms: () -> Unit = {},
    onComplete: () -> Unit,
    onDismiss: () -> Unit = onComplete
) {
    val context = LocalContext.current
    val silent = MaterialTheme.silentColors

    var step by remember { mutableIntStateOf(1) }
    var termsAccepted by remember { mutableStateOf(true) }
    var notificationsGranted by remember {
        mutableStateOf(PermissionOnboardingManager.hasNotificationPermission(context))
    }
    var isDefaultBrowser by remember {
        mutableStateOf(PermissionOnboardingManager.isDefaultBrowser(context))
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsGranted = granted || PermissionOnboardingManager.hasNotificationPermission(context)
        Toast.makeText(
            context,
            if (notificationsGranted) "Download & security notifications enabled." else "Notifications skipped (can enable later in Settings).",
            Toast.LENGTH_SHORT
        ).show()
    }

    val defaultBrowserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        isDefaultBrowser = PermissionOnboardingManager.isDefaultBrowser(context)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = silent.topBarSurface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("permission_gate_dialog")
            ) {
                Icon(
                    imageVector = Icons.Default.Shield,
                    contentDescription = "Silent Browser Setup",
                    tint = silent.accentSuccess,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = if (step == 1) "Welcome to Silent Browser" else "Permissions & Default Browser",
                        color = silent.textPrimary,
                        fontFamily = SilentSans,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Step $step of 2 · Privacy-First Setup",
                        color = silent.accentInfo,
                        fontFamily = SilentSans,
                        fontSize = 11.5.sp
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (step == 1) {
                    Text(
                        text = "Silent Browser shields every tab with local ad/tracker blocking, DNT: 1 / Sec-GPC headers, HTTPS-Everywhere, and instant proximity Panic Wipe.",
                        color = silent.textSecondary,
                        fontSize = 12.sp
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(silent.cardBackground)
                            .border(1.dp, silent.cardBorder, RoundedCornerShape(10.dp))
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            OnboardingBullet("On-device tracker & scam blocking with zero telemetry")
                            OnboardingBullet("On-demand Camera, Mic & Location prompts per website")
                            OnboardingBullet("App-scoped downloads with zero broad storage permissions")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(silent.cardBackground)
                            .border(
                                1.dp,
                                if (termsAccepted) silent.accentSuccess else silent.cardBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { termsAccepted = !termsAccepted }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = termsAccepted,
                            onCheckedChange = { termsAccepted = it },
                            modifier = Modifier.testTag("onboarding_terms_checkbox"),
                            colors = CheckboxDefaults.colors(
                                checkedColor = silent.accentSuccess,
                                uncheckedColor = silent.textMuted
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Accept Privacy Policy & Terms",
                                color = silent.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tap here to review legal terms & zero-telemetry guarantee",
                                color = silent.accentInfo,
                                fontSize = 10.sp,
                                modifier = Modifier.clickable { onOpenTerms() }
                            )
                        }
                    }
                } else {
                    Text(
                        text = "Grant optional system conveniences below. Camera, Microphone, and Location stay blocked until a website explicitly requests them.",
                        color = silent.textSecondary,
                        fontSize = 12.sp
                    )

                    // 1. Notifications row
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(silent.cardBackground)
                            .border(
                                1.dp,
                                if (notificationsGranted) silent.accentSuccess else silent.cardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Notifications,
                                    contentDescription = "Notifications",
                                    tint = if (notificationsGranted) silent.accentSuccess else silent.accentInfo,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Download & Security Alerts",
                                        color = silent.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (notificationsGranted) "Granted — ready for file & alert notices" else "Optional Android 13+ notification access",
                                        color = silent.textSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            if (!notificationsGranted && PermissionOnboardingManager.isNotificationPermissionRequired()) {
                                OutlinedButton(
                                    onClick = { notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    border = BorderStroke(1.dp, silent.accentInfo),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("onboarding_grant_notifications_button")
                                ) {
                                    Text("Allow Notifications", color = silent.accentInfo, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    // 2. Default Browser prompt
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(silent.cardBackground)
                            .border(
                                1.dp,
                                if (isDefaultBrowser) silent.accentSuccess else silent.cardBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Language,
                                    contentDescription = "Default Browser",
                                    tint = if (isDefaultBrowser) silent.accentSuccess else silent.primaryButtonBackground,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Default Browser",
                                        color = silent.textPrimary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isDefaultBrowser) "Silent Browser is set as default" else "Open web links privately by default (Optional)",
                                        color = silent.textSecondary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                            if (!isDefaultBrowser) {
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            val roleIntent = PermissionOnboardingManager.createRequestDefaultBrowserIntent(context)
                                            defaultBrowserLauncher.launch(roleIntent)
                                        }.onFailure {
                                            Toast.makeText(context, "Open Settings > Apps > Default apps to select Silent Browser.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    border = BorderStroke(1.dp, silent.primaryButtonBackground),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("onboarding_default_browser_button")
                                ) {
                                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Set as Default Browser", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (step == 1) {
                Button(
                    onClick = { step = 2 },
                    enabled = termsAccepted,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.primaryButtonBackground,
                        contentColor = silent.primaryButtonContent
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("onboarding_step1_continue")
                ) {
                    Text("Accept & Continue", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            } else {
                Button(
                    onClick = onComplete,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.primaryButtonBackground,
                        contentColor = silent.primaryButtonContent
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("onboarding_finish_button")
                ) {
                    Text("Start Browsing", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    if (step == 2) step = 1 else onDismiss()
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("onboarding_skip_button")
            ) {
                Text(if (step == 2) "Back" else "Skip", color = silent.textSecondary, fontSize = 12.sp)
            }
        }
    )
}

@Composable
private fun OnboardingBullet(text: String) {
    val silent = MaterialTheme.silentColors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = silent.accentSuccess,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = text,
            color = silent.textPrimary,
            fontSize = 11.sp
        )
    }
}
