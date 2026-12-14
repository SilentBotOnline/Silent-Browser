package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ActiveSessionInfo
import com.example.data.model.AuditEventInfo
import com.example.data.model.SyncConflictResolver
import com.example.data.model.SyncedSystemSettings
import com.example.data.model.UserProfileState
import com.example.ui.theme.SilentMono
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors

@Composable
fun AccountProfileCard(
    profile: UserProfileState,
    isUpdating: Boolean,
    onRefresh: () -> Unit,
    onSaveProfile: (displayName: String, securityAlerts: Boolean, biometricEnabled: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val silent = MaterialTheme.silentColors
    var displayNameInput by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var alertsEnabled by remember(profile.securityAlertsEnabled) { mutableStateOf(profile.securityAlertsEnabled) }
    var biometricOn by remember(profile.biometricEnabled) { mutableStateOf(profile.biometricEnabled) }
    var localError by remember { mutableStateOf<String?>(null) }

    CyberCard(
        borderColor = silent.cardBorder,
        backgroundColor = silent.cardBackground,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.ManageAccounts,
                        contentDescription = "Profile settings",
                        tint = silent.accentSuccess,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Profile & Preferences",
                            color = silent.textPrimary,
                            fontSize = 15.sp,
                            fontFamily = SilentSans,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ID: ${profile.publicUid.ifBlank { "Pending" }} • v${profile.appVersion}",
                            color = silent.textMuted,
                            fontSize = 10.sp,
                            fontFamily = SilentMono
                        )
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.size(48.dp).testTag("account_refresh_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh account profile",
                        tint = silent.accentInfo
                    )
                }
            }

            HorizontalDivider(color = silent.barDivider, thickness = 1.dp)

            OutlinedTextField(
                value = displayNameInput,
                onValueChange = {
                    displayNameInput = it
                    localError = null
                },
                label = { Text("Display Name", color = silent.textMuted, fontFamily = SilentSans) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("account_profile_display_name_input"),
                textStyle = TextStyle(color = silent.textPrimary, fontFamily = SilentSans),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = silent.chipSelectedBorder,
                    unfocusedBorderColor = silent.cardBorder,
                    focusedContainerColor = silent.screenBackground,
                    unfocusedContainerColor = silent.screenBackground,
                    focusedTextColor = silent.textPrimary,
                    unfocusedTextColor = silent.textPrimary
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Security Email Alerts", color = silent.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Notify on new logins, password updates & 2FA events", color = silent.textMuted, fontSize = 10.sp)
                }
                Switch(
                    checked = alertsEnabled,
                    onCheckedChange = { alertsEnabled = it },
                    modifier = Modifier.testTag("account_profile_security_alerts_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = silent.primaryButtonContent,
                        checkedTrackColor = silent.accentSuccess
                    )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Cloud Biometric Sync Preference", color = silent.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Syncs biometric_enabled vault lock state across profile", color = silent.textMuted, fontSize = 10.sp)
                }
                Switch(
                    checked = biometricOn,
                    onCheckedChange = { biometricOn = it },
                    modifier = Modifier.testTag("account_profile_biometric_switch"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = silent.primaryButtonContent,
                        checkedTrackColor = silent.accentSuccess
                    )
                )
            }

            if (localError != null) {
                Text(localError ?: "", color = silent.accentError, fontSize = 11.sp)
            }

            Button(
                onClick = {
                    val err = SyncConflictResolver.validateProfileDisplayName(displayNameInput)
                    if (err != null) {
                        localError = err
                    } else {
                        onSaveProfile(displayNameInput.trim(), alertsEnabled, biometricOn)
                    }
                },
                enabled = !isUpdating,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("account_save_profile_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = silent.primaryButtonBackground,
                    contentColor = silent.primaryButtonContent
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                if (isUpdating) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = silent.primaryButtonContent, strokeWidth = 2.dp)
                } else {
                    Text("Save Profile Changes", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun PasswordAndTwoFactorCard(
    profile: UserProfileState,
    isUpdating: Boolean,
    onChangePassword: (current: String, next: String, confirm: String, revokeOthers: Boolean, onDone: (Boolean, String) -> Unit) -> Unit,
    onToggleTwoFactor: (enabled: Boolean, currentPassword: String, onDone: (Boolean, String) -> Unit) -> Unit,
    modifier: Modifier = Modifier
) {
    val silent = MaterialTheme.silentColors
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showTwoFactorDialog by remember { mutableStateOf(false) }

    CyberCard(
        borderColor = silent.cardBorder,
        backgroundColor = silent.cardBackground,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Security,
                        contentDescription = "Password and 2FA security",
                        tint = silent.accentSuccess,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Password & Two-Factor Auth", color = silent.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (!profile.passwordChangedAt.isNullOrBlank()) {
                                "Password updated: ${profile.passwordChangedAt}"
                            } else {
                                "Email OTP protection active"
                            },
                            color = silent.textMuted,
                            fontSize = 10.sp
                        )
                    }
                }
                StatusBadge(
                    text = if (profile.twoFactorEnabled) "2FA ON" else "2FA OFF",
                    color = if (profile.twoFactorEnabled) silent.accentSuccess else silent.accentWarning
                )
            }

            HorizontalDivider(color = silent.barDivider, thickness = 1.dp)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showChangePasswordDialog = true },
                    enabled = !isUpdating,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("account_open_change_password_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.secondaryButtonBackground,
                        contentColor = silent.secondaryButtonContent
                    ),
                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Change Password", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = { showTwoFactorDialog = true },
                    enabled = !isUpdating,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("account_toggle_2fa_button"),
                    border = BorderStroke(
                        1.dp,
                        if (profile.twoFactorEnabled) silent.accentWarning else silent.accentSuccess
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = if (profile.twoFactorEnabled) "Disable 2FA" else "Enable 2FA",
                        color = if (profile.twoFactorEnabled) silent.accentWarning else silent.accentSuccess,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showChangePasswordDialog) {
        ChangePasswordDialog(
            isSubmitting = isUpdating,
            onDismiss = { showChangePasswordDialog = false },
            onSubmit = { current, next, confirm, revokeOthers, setError ->
                onChangePassword(current, next, confirm, revokeOthers) { ok, msg ->
                    if (ok) {
                        showChangePasswordDialog = false
                    } else {
                        setError(msg)
                    }
                }
            }
        )
    }

    if (showTwoFactorDialog) {
        TwoFactorConfirmDialog(
            targetEnabled = !profile.twoFactorEnabled,
            isSubmitting = isUpdating,
            onDismiss = { showTwoFactorDialog = false },
            onConfirm = { password, setError ->
                onToggleTwoFactor(!profile.twoFactorEnabled, password) { ok, msg ->
                    if (ok) {
                        showTwoFactorDialog = false
                    } else {
                        setError(msg)
                    }
                }
            }
        )
    }
}

@Composable
fun SyncedSystemSettingsCard(
    snapshot: SyncedSystemSettings,
    isUpdating: Boolean,
    onPushSettings: () -> Unit,
    onPullSettings: () -> Unit,
    onOpenFullSettings: () -> Unit,
    modifier: Modifier = Modifier,
    isSyncing: Boolean = false
) {
    val silent = MaterialTheme.silentColors
    val syncActive = isSyncing || isUpdating
    CyberCard(
        borderColor = silent.cardBorder,
        backgroundColor = silent.cardBackground,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Synced system settings",
                        tint = silent.accentInfo,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("System Settings Cloud Sync", color = silent.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("Theme, Search, Shields, Incognito, Vault & Panic flags", color = silent.textMuted, fontSize = 10.sp)
                    }
                }
                StatusBadge(
                    text = if (syncActive) "SYNCING..." else snapshot.themeId.uppercase(),
                    color = silent.accentInfo,
                    isActivePulse = syncActive,
                    modifier = Modifier.testTag("account_settings_sync_pill")
                )
            }

            HorizontalDivider(color = silent.barDivider, thickness = 1.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(silent.screenBackground)
                    .border(1.dp, silent.cardBorder, RoundedCornerShape(8.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SettingSummaryRow("Search Engine", snapshot.searchEngineId.uppercase())
                SettingSummaryRow("Startup Mode", snapshot.startupBehavior.replace('_', ' ').uppercase())
                SettingSummaryRow("Live Tech & GitHub Feed", if (snapshot.newsFeedEnabled) "ENABLED (${snapshot.newsFeedRefreshMinutes}m)" else "HIDDEN (OPT-IN)")
                SettingSummaryRow("AdBlock + Tracker Shield", if (snapshot.adblockEnabled) "ON" else "OFF")
                SettingSummaryRow("DNT & GPC Headers", if (snapshot.dntEnabled) "ON" else "OFF")
                SettingSummaryRow("Fingerprint & WebRTC Guard", if (snapshot.fingerprintShield) "ON" else "OFF")
                SettingSummaryRow("HTTPS Everywhere & Anti-Scam", if (snapshot.httpsEverywhere && snapshot.antiScamEnabled) "ON" else "CUSTOM")
                SettingSummaryRow("Always Incognito / Auto-Purge", "${if (snapshot.alwaysIncognito) "ON" else "OFF"} / ${if (snapshot.autoPurgeTabClosure) "ON" else "OFF"}")
                SettingSummaryRow("Biometric Vault / Proximity Panic", "${if (snapshot.biometricEnabled) "ON" else "OFF"} / ${if (snapshot.proximityPanicEnabled) "ON" else "OFF"}")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPushSettings,
                    enabled = !syncActive,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("account_push_settings_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.primaryButtonBackground,
                        contentColor = silent.primaryButtonContent
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Push Settings", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onPullSettings,
                    enabled = !syncActive,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("account_pull_settings_button"),
                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Apply Cloud", color = silent.secondaryButtonContent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedButton(
                onClick = onOpenFullSettings,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("account_open_full_settings_button"),
                border = BorderStroke(1.dp, silent.cardBorder),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Customize All Browser System Settings", color = silent.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun ActiveSessionsCard(
    sessions: List<ActiveSessionInfo>,
    auditEvents: List<AuditEventInfo>,
    isUpdating: Boolean,
    onRefreshSessions: () -> Unit,
    onRevokeOtherSessions: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val silent = MaterialTheme.silentColors
    val hasOtherSessions = sessions.any { !it.isCurrent }

    CyberCard(
        borderColor = silent.cardBorder,
        backgroundColor = silent.cardBackground,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Devices,
                        contentDescription = "Active device sessions",
                        tint = silent.accentSuccess,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text("Active Sessions & Audit Log", color = silent.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("${sessions.size.coerceAtLeast(1)} active session(s)", color = silent.textMuted, fontSize = 10.sp)
                    }
                }
                IconButton(
                    onClick = onRefreshSessions,
                    modifier = Modifier.size(48.dp).testTag("account_refresh_sessions_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Refresh sessions", tint = silent.accentInfo)
                }
            }

            HorizontalDivider(color = silent.barDivider, thickness = 1.dp)

            if (sessions.isEmpty()) {
                Text(
                    text = "Current Android session is active. Tap refresh to view connected devices.",
                    color = silent.textSecondary,
                    fontSize = 11.sp
                )
            } else {
                sessions.forEach { session ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(silent.screenBackground)
                            .border(
                                1.dp,
                                if (session.isCurrent) silent.accentSuccess.copy(alpha = 0.55f) else silent.cardBorder,
                                RoundedCornerShape(8.dp)
                            )
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = session.deviceName,
                                color = silent.textPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${session.platform.uppercase()} • ${session.ipAddress.ifBlank { "—" }} • ${session.lastUsedAt}",
                                color = silent.textMuted,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        if (session.isCurrent) {
                            StatusBadge(text = "CURRENT", color = silent.accentSuccess)
                        } else {
                            TextButton(
                                onClick = { onRevokeOtherSessions(session.id) },
                                enabled = !isUpdating,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Revoke", color = silent.accentError, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (hasOtherSessions) {
                OutlinedButton(
                    onClick = { onRevokeOtherSessions(0L) },
                    enabled = !isUpdating,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("account_revoke_other_sessions_button"),
                    border = BorderStroke(1.dp, silent.accentError.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Sign Out All Other Devices", color = silent.accentError, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (auditEvents.isNotEmpty()) {
                HorizontalDivider(color = silent.barDivider, thickness = 1.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.History, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Recent Security Events", color = silent.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                auditEvents.take(5).forEach { ev ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = ev.eventType.removePrefix("user."),
                            color = silent.textPrimary,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            text = "${ev.platform.uppercase()} • ${ev.createdAt}",
                            color = silent.textMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSummaryRow(label: String, value: String) {
    val silent = MaterialTheme.silentColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = silent.textSecondary, fontSize = 11.sp)
        Text(value, color = silent.accentSuccess, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ChangePasswordDialog(
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (current: String, next: String, confirm: String, revokeOthers: Boolean, setError: (String) -> Unit) -> Unit
) {
    val silent = MaterialTheme.silentColors
    var currentPw by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirmPw by remember { mutableStateOf("") }
    var revokeOthers by remember { mutableStateOf(true) }
    var showPasswords by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val visual = if (showPasswords) VisualTransformation.None else PasswordVisualTransformation()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = silent.cardBackground,
        title = { Text("Change Account Password", color = silent.textPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = currentPw,
                    onValueChange = { currentPw = it; errorMsg = null },
                    label = { Text("Current Password") },
                    singleLine = true,
                    visualTransformation = visual,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_current_password_input")
                )
                OutlinedTextField(
                    value = newPw,
                    onValueChange = { newPw = it; errorMsg = null },
                    label = { Text("New Password (min 6 chars)") },
                    singleLine = true,
                    visualTransformation = visual,
                    modifier = Modifier.fillMaxWidth().testTag("dialog_new_password_input")
                )
                OutlinedTextField(
                    value = confirmPw,
                    onValueChange = { confirmPw = it; errorMsg = null },
                    label = { Text("Confirm New Password") },
                    singleLine = true,
                    visualTransformation = visual,
                    trailingIcon = {
                        IconButton(
                            onClick = { showPasswords = !showPasswords },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (showPasswords) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password visibility"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_confirm_password_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sign out other devices", color = silent.textSecondary, fontFamily = SilentSans, fontSize = 12.sp)
                    Switch(checked = revokeOthers, onCheckedChange = { revokeOthers = it })
                }
                if (errorMsg != null) {
                    Text(errorMsg ?: "", color = silent.accentError, fontFamily = SilentSans, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val err = SyncConflictResolver.validatePasswordChange(currentPw, newPw, confirmPw)
                    if (err != null) {
                        errorMsg = err
                    } else {
                        onSubmit(currentPw, newPw, confirmPw, revokeOthers) { serverErr ->
                            errorMsg = serverErr
                        }
                    }
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = silent.primaryButtonBackground,
                    contentColor = silent.primaryButtonContent
                ),
                modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_submit_password_change_button")
            ) {
                Text("Update Password", fontFamily = SilentSans, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = silent.textSecondary, fontFamily = SilentSans)
            }
        }
    )
}

@Composable
private fun TwoFactorConfirmDialog(
    targetEnabled: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (currentPassword: String, setError: (String) -> Unit) -> Unit
) {
    val silent = MaterialTheme.silentColors
    var currentPw by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = silent.cardBackground,
        title = {
            Text(
                text = if (targetEnabled) "Enable Two-Factor Auth?" else "Disable Two-Factor Auth?",
                color = silent.textPrimary,
                fontFamily = SilentSans,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Confirm your current account password to turn 2FA ${if (targetEnabled) "ON" else "OFF"}.",
                    color = silent.textSecondary,
                    fontFamily = SilentSans,
                    fontSize = 12.sp
                )
                OutlinedTextField(
                    value = currentPw,
                    onValueChange = { currentPw = it; errorMsg = null },
                    label = { Text("Current Password") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("dialog_2fa_password_input")
                )
                if (errorMsg != null) {
                    Text(errorMsg ?: "", color = silent.accentError, fontFamily = SilentSans, fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (currentPw.isBlank()) {
                        errorMsg = "Current password is required."
                    } else {
                        onConfirm(currentPw) { serverErr ->
                            errorMsg = serverErr
                        }
                    }
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = silent.primaryButtonBackground,
                    contentColor = silent.primaryButtonContent
                ),
                modifier = Modifier.heightIn(min = 48.dp).testTag("dialog_confirm_2fa_button")
            ) {
                Text(if (targetEnabled) "Enable 2FA" else "Disable 2FA", fontFamily = SilentSans, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancel", color = silent.textSecondary, fontFamily = SilentSans)
            }
        }
    )
}
