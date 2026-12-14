package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SyncConflictResolver
import com.example.data.model.SyncedSystemSettings
import com.example.data.security.BiometricAvailability
import com.example.data.security.BiometricVaultAuthenticator
import com.example.ui.components.AccountProfileCard
import com.example.ui.components.ActiveSessionsCard
import com.example.ui.components.BrowserBottomBar
import com.example.ui.components.CyberCard
import com.example.ui.components.EmailSentConfirmationDialog
import com.example.ui.components.FullTermsConditionsDialog
import com.example.ui.components.PasswordAndTwoFactorCard
import com.example.ui.components.StatusBadge
import com.example.ui.components.SyncConflictResolutionModal
import com.example.ui.components.SyncedSystemSettingsCard
import com.example.ui.theme.SilentMono
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.ScreenDestination

@Composable
fun AccountScreen(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isLoggedIn by viewModel.isLoggedIn.collectAsState()
    val userEmail by viewModel.userEmail.collectAsState()
    val isSyncing by viewModel.isSyncing.collectAsState()
    val syncStatusMessage by viewModel.syncStatusMessage.collectAsState()
    val syncConflicts by viewModel.syncConflicts.collectAsState()
    val cloudEndpoint by viewModel.cloudEndpoint.collectAsState()
    val authUiState by viewModel.authUiState.collectAsState()
    val biometricEnabled by viewModel.biometricEnabled.collectAsState()
    val userProfile by viewModel.userProfile.collectAsState()
    val activeSessions by viewModel.activeSessions.collectAsState()
    val securityAuditEvents by viewModel.securityAuditEvents.collectAsState()
    val isUpdatingAccount by viewModel.isUpdatingAccount.collectAsState()
    val accountActionFeedback by viewModel.accountActionFeedback.collectAsState()
    val tabs by viewModel.tabs.collectAsState()

    val themePreset by viewModel.selectedThemePreset.collectAsState()
    val activeSearchEngine by viewModel.activeSearchEngine.collectAsState()
    val adblockEnabled by viewModel.adblockEnabled.collectAsState()
    val dntEnabled by viewModel.doNotTrackEnabled.collectAsState()
    val fingerprintShield by viewModel.fingerprintShieldEnabled.collectAsState()
    val httpsEverywhere by viewModel.httpsEverywhereEnabled.collectAsState()
    val javascriptEnabled by viewModel.javascriptEnabled.collectAsState()
    val blockThirdPartyCookies by viewModel.thirdPartyCookiesBlocked.collectAsState()
    val antiScamEnabled by viewModel.antiScamProtectionEnabled.collectAsState()
    val cleanStealthMode by viewModel.cleanStealthMode.collectAsState()
    val suggestionsEnabled by viewModel.suggestionsEnabled.collectAsState()
    val alwaysIncognito by viewModel.alwaysIncognito.collectAsState()
    val autoPurgeTabClosure by viewModel.autoPurgeOnTabClosure.collectAsState()
    val autofillEnabled by viewModel.autofillEnabled.collectAsState()
    val proximityPanicEnabled by viewModel.proximityPanicEnabled.collectAsState()
    val newsFeedEnabled by viewModel.newsFeedEnabled.collectAsState()
    val newsFeedUpdatedAt by viewModel.newsFeedUpdatedAt.collectAsState()
    val newsFeedRefreshMinutes by viewModel.newsFeedRefreshMinutes.collectAsState()
    val startupBehavior by viewModel.startupBehavior.collectAsState()

    val settingsSnapshot = SyncedSystemSettings(
        themeId = themePreset.id,
        searchEngineId = activeSearchEngine.id,
        adblockEnabled = adblockEnabled,
        dntEnabled = dntEnabled,
        gpcEnabled = dntEnabled,
        fingerprintShield = fingerprintShield,
        httpsEverywhere = httpsEverywhere,
        javascriptEnabled = javascriptEnabled,
        blockThirdPartyCookies = blockThirdPartyCookies,
        antiScamEnabled = antiScamEnabled,
        cleanStealthMode = cleanStealthMode,
        suggestionsEnabled = suggestionsEnabled,
        alwaysIncognito = alwaysIncognito,
        autoPurgeTabClosure = autoPurgeTabClosure,
        autofillEnabled = autofillEnabled,
        biometricEnabled = biometricEnabled,
        proximityPanicEnabled = proximityPanicEnabled,
        webrtcLeakGuard = fingerprintShield,
        newsFeedEnabled = newsFeedEnabled,
        newsFeedUpdatedAt = newsFeedUpdatedAt,
        newsFeedRefreshMinutes = newsFeedRefreshMinutes,
        startupBehavior = startupBehavior
    )

    var displayNameInput by remember { mutableStateOf("") }
    var emailInput by remember { mutableStateOf(userEmail) }
    var passwordInput by remember { mutableStateOf("") }
    var isRegisterMode by remember { mutableStateOf(false) }
    var termsAccepted by remember { mutableStateOf(false) }
    var showFullTermsDialog by remember { mutableStateOf(false) }
    var pendingRegisterAfterTerms by remember { mutableStateOf(false) }
    var activeResolutionConflictId by remember { mutableStateOf<String?>(null) }

    val silent = MaterialTheme.silentColors

    fun authenticateAndPerform(
        actionName: String,
        allowFallbackWhenUnavailable: Boolean = true,
        onAuthenticated: () -> Unit
    ) {
        if (!biometricEnabled && allowFallbackWhenUnavailable) {
            onAuthenticated()
            return
        }
        BiometricVaultAuthenticator.authenticate(
            context = context,
            title = "Silent Browser Biometric Security",
            subtitle = "Confirm identity to authorize $actionName",
            onSuccess = {
                Toast.makeText(context, "Identity verified successfully.", Toast.LENGTH_SHORT).show()
                onAuthenticated()
            },
            onError = { _, errString ->
                Toast.makeText(context, "Authentication cancelled: $errString", Toast.LENGTH_SHORT).show()
            },
            onFailed = {
                Toast.makeText(context, "Biometric unrecognized. Please try again.", Toast.LENGTH_SHORT).show()
            },
            onUnavailable = { availability ->
                if (allowFallbackWhenUnavailable) {
                    onAuthenticated()
                } else {
                    val msg = when (availability) {
                        BiometricAvailability.NONE_ENROLLED -> "No fingerprint, face unlock, or device PIN is enrolled."
                        BiometricAvailability.NO_HARDWARE -> "No biometric hardware available on this device."
                        else -> "Biometric authentication unavailable ($availability)."
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    BackHandler {
        viewModel.navigateTo(ScreenDestination.BROWSER)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = silent.screenBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(silent.topBarSurface)
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.navigateTo(ScreenDestination.BROWSER) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = silent.textPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = "Account & Sync",
                            color = silent.textPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )
                        Text(
                            text = "Profile, two-factor auth, cloud sync & vault",
                            color = silent.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = SilentSans
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val infiniteTransition = rememberInfiniteTransition(label = "sync_spin")
                    val syncRotation by infiniteTransition.animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(1200, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "sync_rotation"
                    )

                    IconButton(
                        onClick = {
                            authenticateAndPerform("Cloud Sync (Push & Pull)") {
                                viewModel.syncAllData()
                            }
                        },
                        enabled = !isSyncing,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("account_top_sync_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = if (isSyncing) "Synchronizing Cloud..." else "Cloud Sync Now",
                            tint = if (isSyncing) silent.accentWarning else silent.accentSuccess,
                            modifier = Modifier
                                .size(20.dp)
                                .then(if (isSyncing) Modifier.rotate(syncRotation) else Modifier)
                        )
                    }

                    IconButton(
                        onClick = { viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD) },
                        modifier = Modifier.size(48.dp).testTag("account_top_privacy_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Privacy Shields",
                            tint = silent.accentSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.navigateTo(ScreenDestination.SETTINGS) },
                        modifier = Modifier.size(48.dp).testTag("account_top_settings_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "System Settings",
                            tint = silent.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        },
        bottomBar = {
            BrowserBottomBar(
                openTabsCount = tabs.size,
                isHomeSelected = false,
                isAccountSelected = true,
                onHome = { viewModel.navigateTo(ScreenDestination.DASHBOARD) },
                onBookmarks = { viewModel.navigateTo(ScreenDestination.BOOKMARKS_HISTORY) },
                onTabs = { viewModel.navigateTo(ScreenDestination.TABS_OVERVIEW) },
                onAccount = { /* Already on Account */ }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .imePadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Account Card
            item {
                CyberCard(
                    modifier = Modifier.widthIn(max = 720.dp),
                    borderColor = if (isLoggedIn) silent.accentSuccess else silent.cardBorder,
                    backgroundColor = silent.cardBackground
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = null,
                                    tint = if (isLoggedIn) silent.accentSuccess else silent.textPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (isLoggedIn) {
                                            userProfile.displayName.ifBlank { "Authenticated Account" }
                                        } else {
                                            "Sign In or Register"
                                        },
                                        color = silent.textPrimary,
                                        fontSize = 15.sp,
                                        fontFamily = SilentSans,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isLoggedIn) userEmail else "Sync bookmarks & settings across mobile & desktop",
                                        color = silent.textSecondary,
                                        fontSize = 12.sp,
                                        fontFamily = SilentSans
                                    )
                                }
                            }

                            StatusBadge(
                                text = when {
                                    isSyncing -> "Syncing..."
                                    isLoggedIn -> "Active"
                                    else -> "Offline"
                                },
                                color = when {
                                    isSyncing -> silent.accentInfo
                                    isLoggedIn -> silent.accentSuccess
                                    else -> silent.accentWarning
                                },
                                isPulsing = isSyncing || isLoggedIn,
                                isActivePulse = isSyncing,
                                modifier = Modifier.testTag("account_sync_status_pill")
                            )
                        }

                        HorizontalDivider(color = silent.barDivider, thickness = 1.dp)

                        if (!isLoggedIn && authUiState.isAwaiting2fa) {
                            Text(
                                text = "Enter the 6-digit 2FA authorization code dispatched to ${authUiState.pending2faEmail.ifBlank { emailInput }}.",
                                color = silent.textSecondary,
                                fontSize = 12.sp
                            )
                            OutlinedTextField(
                                value = authUiState.twoFactorCode,
                                onValueChange = { viewModel.updateAuthTwoFactorCode(it) },
                                label = { Text("6-Digit 2FA Code", color = silent.textMuted) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("account_2fa_code_input"),
                                textStyle = TextStyle(color = silent.textPrimary, fontFamily = FontFamily.Monospace),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = silent.chipSelectedBorder,
                                    unfocusedBorderColor = silent.cardBorder,
                                    focusedContainerColor = silent.cardBackground,
                                    unfocusedContainerColor = silent.cardBackground,
                                    focusedTextColor = silent.textPrimary,
                                    unfocusedTextColor = silent.textPrimary
                                )
                            )
                            if (authUiState.resendCooldownSeconds > 0) {
                                LinearProgressIndicator(
                                    progress = { authUiState.resendCooldownSeconds / 60f },
                                    color = silent.primaryButtonBackground,
                                    trackColor = silent.cardBorder,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.verifyTwoFactorCode() },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("account_verify_2fa_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.primaryButtonBackground,
                                        contentColor = silent.primaryButtonContent
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "Verify 2FA Code",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val resendReady = !authUiState.isSubmitting && authUiState.resendCooldownSeconds == 0
                                OutlinedButton(
                                    onClick = { viewModel.resendTwoFactorCode() },
                                    enabled = resendReady,
                                    modifier = Modifier.height(48.dp).testTag("account_resend_2fa_button"),
                                    border = BorderStroke(
                                        1.dp,
                                        if (resendReady) silent.secondaryButtonBorder else silent.cardBorder
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = if (authUiState.resendCooldownSeconds > 0) {
                                            "Resend (${authUiState.resendCooldownSeconds}s)"
                                        } else {
                                            "Resend Code"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                OutlinedButton(
                                    onClick = { viewModel.cancelAuthTwoFactor() },
                                    modifier = Modifier.height(48.dp),
                                    border = BorderStroke(1.dp, silent.cardBorder),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "Back",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else if (!isLoggedIn) {
                            if (isRegisterMode) {
                                OutlinedTextField(
                                    value = displayNameInput,
                                    onValueChange = { displayNameInput = it },
                                    label = { Text("Display Name (optional)", color = silent.textMuted, fontFamily = SilentSans) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("account_display_name_input"),
                                    textStyle = TextStyle(color = silent.textPrimary, fontFamily = SilentSans),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = silent.chipSelectedBorder,
                                        unfocusedBorderColor = silent.cardBorder,
                                        focusedContainerColor = silent.cardBackground,
                                        unfocusedContainerColor = silent.cardBackground,
                                        focusedTextColor = silent.textPrimary,
                                        unfocusedTextColor = silent.textPrimary
                                    )
                                )
                            }

                            OutlinedTextField(
                                value = emailInput,
                                onValueChange = { emailInput = it },
                                label = { Text("Email Address", color = silent.textMuted, fontFamily = SilentSans) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("account_email_input"),
                                textStyle = TextStyle(color = silent.textPrimary, fontFamily = SilentSans),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = silent.chipSelectedBorder,
                                    unfocusedBorderColor = silent.cardBorder,
                                    focusedContainerColor = silent.cardBackground,
                                    unfocusedContainerColor = silent.cardBackground,
                                    focusedTextColor = silent.textPrimary,
                                    unfocusedTextColor = silent.textPrimary
                                )
                            )

                            OutlinedTextField(
                                value = passwordInput,
                                onValueChange = { passwordInput = it },
                                label = { Text("Password (min 6 chars)", color = silent.textMuted) },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth().testTag("account_password_input"),
                                textStyle = TextStyle(color = silent.textPrimary, fontFamily = FontFamily.Monospace),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = silent.chipSelectedBorder,
                                    unfocusedBorderColor = silent.cardBorder,
                                    focusedContainerColor = silent.cardBackground,
                                    unfocusedContainerColor = silent.cardBackground,
                                    focusedTextColor = silent.textPrimary,
                                    unfocusedTextColor = silent.textPrimary
                                )
                            )

                            if (isRegisterMode) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { termsAccepted = !termsAccepted }
                                        .padding(end = 6.dp)
                                        .testTag("account_terms_agreement_row"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = termsAccepted,
                                        onCheckedChange = { termsAccepted = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = silent.primaryButtonBackground,
                                            uncheckedColor = silent.textSecondary,
                                            checkmarkColor = silent.primaryButtonContent
                                        ),
                                        modifier = Modifier.testTag("account_terms_checkbox")
                                    )
                                    Text(
                                        text = "I agree to the ",
                                        color = silent.textSecondary,
                                        fontSize = 12.sp
                                    )
                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                pendingRegisterAfterTerms = false
                                                showFullTermsDialog = true
                                            }
                                            .padding(horizontal = 4.dp)
                                            .testTag("account_view_full_terms_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Terms & Conditions",
                                            color = silent.accentSuccess,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        if (emailInput.isBlank() || passwordInput.length < 6) {
                                            Toast.makeText(context, "Please enter a valid email and at least 6 password characters", Toast.LENGTH_SHORT).show()
                                            return@Button
                                        }
                                        if (isRegisterMode && !termsAccepted) {
                                            pendingRegisterAfterTerms = true
                                            showFullTermsDialog = true
                                            return@Button
                                        }
                                        authenticateAndPerform("Account Authentication") {
                                            if (isRegisterMode) {
                                                viewModel.registerUser(
                                                    email = emailInput,
                                                    pass = passwordInput,
                                                    endpoint = cloudEndpoint,
                                                    agreeTerms = termsAccepted,
                                                    displayName = displayNameInput
                                                )
                                            } else {
                                                viewModel.loginUser(emailInput, passwordInput, cloudEndpoint)
                                            }
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("account_auth_submit_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.primaryButtonBackground,
                                        contentColor = silent.primaryButtonContent
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = silent.primaryButtonContent, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isRegisterMode) "Register Account" else "Sign In",
                                        color = silent.primaryButtonContent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                OutlinedButton(
                                    onClick = { isRegisterMode = !isRegisterMode },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                    border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = silent.secondaryButtonBackground,
                                        contentColor = silent.secondaryButtonContent
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = if (isRegisterMode) "Switch to Sign In" else "Create Account",
                                        color = silent.secondaryButtonContent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        authenticateAndPerform("Cloud Sync (Push & Pull)") {
                                            viewModel.syncAllData()
                                        }
                                    },
                                    enabled = !isSyncing,
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("account_sync_now_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = silent.primaryButtonBackground,
                                        contentColor = silent.primaryButtonContent
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = silent.primaryButtonContent, strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Default.CloudSync, contentDescription = null, tint = silent.primaryButtonContent, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Sync Now",
                                            color = silent.primaryButtonContent,
                                            fontFamily = SilentSans,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = { viewModel.logoutUser() },
                                    modifier = Modifier.height(48.dp),
                                    border = BorderStroke(1.dp, silent.panicArmedBackground),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = "Sign Out",
                                        color = silent.panicArmedBackground,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        if (accountActionFeedback != null) {
                            val (okFeedback, feedbackText) = accountActionFeedback!!
                            Text(
                                text = feedbackText,
                                color = if (okFeedback) silent.accentSuccess else silent.accentError,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (okFeedback) silent.badgeSuccessBackground else silent.cardBackground)
                                    .border(
                                        1.dp,
                                        if (okFeedback) silent.badgeSuccessBorder else silent.accentError,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .padding(8.dp)
                            )
                        }

                        if (syncStatusMessage != null) {
                            Text(
                                text = syncStatusMessage ?: "",
                                color = silent.accentSuccess,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(silent.badgeSuccessBackground)
                                    .border(1.dp, silent.badgeSuccessBorder, RoundedCornerShape(8.dp))
                                    .padding(8.dp)
                            )
                        }

                        if (syncConflicts.isNotEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(silent.badgeWarningBackground.copy(alpha = 0.25f))
                                    .border(1.dp, silent.badgeWarningBorder, RoundedCornerShape(10.dp))
                                    .padding(10.dp)
                                    .testTag("account_sync_conflicts_card"),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.SyncProblem,
                                            contentDescription = null,
                                            tint = silent.accentWarning,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Pending Sync Conflicts (${syncConflicts.size})",
                                            color = silent.accentWarning,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { activeResolutionConflictId = syncConflicts.firstOrNull()?.id },
                                        border = BorderStroke(1.dp, silent.badgeWarningBorder),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("account_review_first_conflict_button")
                                    ) {
                                        Text(
                                            text = "Resolve",
                                            color = silent.accentWarning,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }

                                syncConflicts.forEachIndexed { idx, conflictItem ->
                                    val deltaText = SyncConflictResolver.formatTimestampDelta(
                                        localTimestamp = conflictItem.localTimestamp,
                                        remoteTimestamp = conflictItem.remoteTimestamp
                                    )
                                    Surface(
                                        color = silent.cardBackground,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, silent.cardBorder),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { activeResolutionConflictId = conflictItem.id }
                                            .testTag("account_conflict_row_$idx")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${conflictItem.itemType.uppercase()} • ${conflictItem.localTitle.ifBlank { conflictItem.url }}",
                                                    color = silent.textPrimary,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = deltaText,
                                                    color = silent.textSecondary,
                                                    fontSize = 10.sp,
                                                    fontFamily = FontFamily.Monospace,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Inspect",
                                                color = silent.accentWarning,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Quick System & Privacy Controls (positioned inside AccountScreen)
            item {
                CyberCard(
                    modifier = Modifier.widthIn(max = 720.dp),
                    borderColor = silent.cardBorder,
                    backgroundColor = silent.cardBackground
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "System & Privacy Controls",
                            color = silent.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.navigateTo(ScreenDestination.SETTINGS) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("account_system_settings_btn"),
                                border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Settings, contentDescription = null, tint = silent.accentInfo, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Settings",
                                    color = silent.secondaryButtonContent,
                                    fontFamily = SilentSans,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.navigateTo(ScreenDestination.PRIVACY_DASHBOARD) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("account_privacy_shields_btn"),
                                border = BorderStroke(1.dp, silent.cardBorder),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = silent.accentSuccess, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Privacy Shields",
                                    color = silent.textPrimary,
                                    fontFamily = SilentSans,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (isLoggedIn) {
                // Your favorites Section with Edit Pencil & Exact 8 Rows (Exclusive to Logged-In Users)
                item {
                    var isEditingFavorites by remember { mutableStateOf(false) }

                    CyberCard(
                        modifier = Modifier.widthIn(max = 720.dp),
                        borderColor = silent.accentSuccess.copy(alpha = 0.6f),
                        backgroundColor = silent.cardBackground
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Your Favorites",
                                        color = silent.textPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SilentSans
                                    )
                                    Text(
                                        text = "Cloud-synced workspace shortcuts",
                                        color = silent.accentSuccess,
                                        fontSize = 11.sp,
                                        fontFamily = SilentSans
                                    )
                                }
                                IconButton(
                                    onClick = { isEditingFavorites = !isEditingFavorites },
                                    modifier = Modifier.size(48.dp).testTag("favorites_edit_pencil_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit favorites order and selection",
                                        tint = if (isEditingFavorites) silent.accentSuccess else silent.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            data class FavoriteTileModel(
                                val id: String,
                                val title: String,
                                val fullTitle: String,
                                val icon: ImageVector,
                                val onClick: () -> Unit
                            )

                            val favoriteRows = listOf(
                                listOf(
                                    FavoriteTileModel("account", "Account", "Account", Icons.Default.Person) { viewModel.navigateTo(ScreenDestination.ACCOUNT) },
                                    FavoriteTileModel("drive", "My Drive", "My Drive", Icons.Default.Folder) { viewModel.openUrl("https://drive.google.com") },
                                    FavoriteTileModel("photo", "My Photo", "My Photo", Icons.Default.Photo) { viewModel.openUrl("https://photos.google.com") },
                                    FavoriteTileModel("setting", "Setting", "Setting", Icons.Default.Settings) { viewModel.navigateTo(ScreenDestination.SETTINGS) },
                                    FavoriteTileModel("mailbox", "MailBox", "MailBox", Icons.Default.Email) { viewModel.openUrl("https://mail.google.com") }
                                ),
                                listOf(
                                    FavoriteTileModel("vids", "Vids", "Vids", Icons.Default.Movie) { viewModel.openUrl("https://www.youtube.com") },
                                    FavoriteTileModel("sheets", "Sheets", "Sheets", Icons.Default.TableChart) { viewModel.openUrl("https://sheets.google.com") },
                                    FavoriteTileModel("notedoc", "Note Doc", "Note Doc", Icons.Default.Description) { viewModel.openUrl("https://docs.google.com") },
                                    FavoriteTileModel("activity", "My Activity ...", "My Activity Center", Icons.Default.History) { viewModel.navigateTo(ScreenDestination.ACCOUNT) }
                                ),
                                listOf(
                                    FavoriteTileModel("chatbox", "SilentChatBox", "SilentChatBox", Icons.AutoMirrored.Filled.Chat) { viewModel.toggleCommandHub() },
                                    FavoriteTileModel("smsagent", "Silent SMSAgent", "Silent SMSAgent", Icons.AutoMirrored.Filled.Message) { viewModel.openUrl("https://messages.google.com") },
                                    FavoriteTileModel("multiprofile", "Silent MultiProfile", "Silent MultiProfile", Icons.Default.Group) { viewModel.navigateTo(ScreenDestination.ACCOUNT) }
                                ),
                                listOf(
                                    FavoriteTileModel("books", "Books", "Books", Icons.Default.Book) { viewModel.openUrl("https://books.google.com") },
                                    FavoriteTileModel("voice", "Voice", "Voice", Icons.Default.Mic) { viewModel.openUrl("https://translate.google.com") },
                                    FavoriteTileModel("webstore", "Softoware Web Store", "Softoware Web Store", Icons.Default.Extension) { viewModel.navigateTo(ScreenDestination.EXTENSIONS) }
                                ),
                                listOf(
                                    FavoriteTileModel("cloudcmd", "Cloud cmd", "Cloud cmd", Icons.Default.Terminal) { viewModel.navigateTo(ScreenDestination.DEVOPS_CENTER) },
                                    FavoriteTileModel("password", "Password ...", "Password Manager", Icons.Default.VpnKey) { viewModel.navigateTo(ScreenDestination.PASSWORD_VAULT) },
                                    FavoriteTileModel("analytics", "Account Analytics", "Account Analytics", Icons.Default.Analytics) { viewModel.navigateTo(ScreenDestination.ACCOUNT) }
                                ),
                                listOf(
                                    FavoriteTileModel("blogger", "Blogger", "Blogger", Icons.AutoMirrored.Filled.Article) { viewModel.openUrl("https://www.blogger.com") },
                                    FavoriteTileModel("youtube", "YouTube ...", "YouTube Music", Icons.Default.MusicNote) { viewModel.openUrl("https://music.youtube.com") },
                                    FavoriteTileModel("wallet", "Wallet", "Wallet", Icons.Default.AccountBalanceWallet) { viewModel.navigateTo(ScreenDestination.PASSWORD_VAULT) }
                                ),
                                listOf(
                                    FavoriteTileModel("notebooklm", "NotebookLM", "NotebookLM", Icons.AutoMirrored.Filled.MenuBook) { viewModel.openUrl("https://notebooklm.google.com") },
                                    FavoriteTileModel("tasks", "Google Tasks", "Google Tasks", Icons.Default.CheckCircle) { viewModel.openUrl("https://tasks.google.com") }
                                ),
                                listOf(
                                    FavoriteTileModel("contacts", "Contacts", "Contacts", Icons.Default.Contacts) { viewModel.openUrl("https://contacts.google.com") },
                                    FavoriteTileModel("travel", "Travel", "Travel", Icons.Default.Flight) { viewModel.openUrl("https://travel.google.com") },
                                    FavoriteTileModel("forms", "Forms", "Forms", Icons.Default.Poll) { viewModel.openUrl("https://forms.google.com") },
                                    FavoriteTileModel("meet", "MY Meet", "MY Meet", Icons.Default.VideoCall) { viewModel.openUrl("https://meet.google.com") },
                                    FavoriteTileModel("translate", "Translate", "Translate", Icons.Default.Translate) { viewModel.openUrl("https://translate.google.com") }
                                )
                            )

                            favoriteRows.forEachIndexed { rowIndex, rowTiles ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    rowTiles.forEach { tile ->
                                        Surface(
                                            onClick = tile.onClick,
                                            shape = RoundedCornerShape(8.dp),
                                            color = silent.chipDefaultBackground,
                                            border = BorderStroke(1.dp, if (isEditingFavorites) silent.accentSuccess else silent.chipDefaultBorder),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("account_favorite_tile_${tile.id}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.Center
                                            ) {
                                                Icon(
                                                    imageVector = tile.icon,
                                                    contentDescription = tile.fullTitle,
                                                    tint = silent.accentSuccess,
                                                    modifier = Modifier.size(15.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = tile.title,
                                                    color = silent.textPrimary,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    repeat(5 - rowTiles.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    AccountProfileCard(
                        profile = userProfile,
                        isUpdating = isUpdatingAccount,
                        modifier = Modifier.widthIn(max = 720.dp),
                        onRefresh = { viewModel.refreshUserProfile() },
                        onSaveProfile = { name, alerts, bio ->
                            viewModel.updateUserProfile(name, alerts, bio) { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }

                item {
                    PasswordAndTwoFactorCard(
                        profile = userProfile,
                        isUpdating = isUpdatingAccount,
                        modifier = Modifier.widthIn(max = 720.dp),
                        onChangePassword = { current, next, confirm, revokeOthers, onDone ->
                            authenticateAndPerform("Change Account Password") {
                                viewModel.changeUserPassword(current, next, confirm, revokeOthers) { ok, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    onDone(ok, msg)
                                }
                            }
                        },
                        onToggleTwoFactor = { targetEnabled, currentPw, onDone ->
                            authenticateAndPerform("Update 2FA Setting") {
                                viewModel.toggleRemoteTwoFactor(targetEnabled, currentPw) { ok, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    onDone(ok, msg)
                                }
                            }
                        }
                    )
                }

                item {
                    SyncedSystemSettingsCard(
                        snapshot = settingsSnapshot,
                        isUpdating = isUpdatingAccount,
                        isSyncing = isSyncing,
                        modifier = Modifier.widthIn(max = 720.dp),
                        onPushSettings = {
                            viewModel.pushSystemSettingsToCloud { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onPullSettings = {
                            viewModel.pullAndApplyCloudSettings { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        onOpenFullSettings = { viewModel.navigateTo(ScreenDestination.SETTINGS) }
                    )
                }

                item {
                    ActiveSessionsCard(
                        sessions = activeSessions,
                        auditEvents = securityAuditEvents,
                        isUpdating = isUpdatingAccount,
                        modifier = Modifier.widthIn(max = 720.dp),
                        onRefreshSessions = { viewModel.fetchActiveSessions() },
                        onRevokeOtherSessions = { sessionId ->
                            viewModel.revokeOtherSessions(sessionId) { _, msg ->
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }

            // Biometric Vault & Security Status Card
            item {
                CyberCard(
                    modifier = Modifier.widthIn(max = 720.dp),
                    borderColor = silent.cardBorder,
                    backgroundColor = silent.cardBackground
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
                                Icon(Icons.Default.Fingerprint, contentDescription = null, tint = silent.accentSuccess, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text("Biometric Vault Security", color = silent.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("Mapped to biometric_enabled setting", color = silent.textMuted, fontSize = 10.sp)
                                }
                            }
                            Switch(
                                checked = biometricEnabled,
                                onCheckedChange = { target ->
                                    if (BiometricVaultAuthenticator.checkAvailability(context) == BiometricAvailability.AVAILABLE) {
                                        authenticateAndPerform("Biometric Vault Lock Setting", allowFallbackWhenUnavailable = false) {
                                            viewModel.setBiometricEnabled(target)
                                        }
                                    } else {
                                        viewModel.setBiometricEnabled(target)
                                    }
                                },
                                modifier = Modifier.testTag("account_biometric_enabled_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = silent.primaryButtonContent,
                                    checkedTrackColor = silent.accentSuccess,
                                    uncheckedThumbColor = silent.textMuted,
                                    uncheckedTrackColor = silent.chipDefaultBackground
                                )
                            )
                        }

                        Text(
                            text = "BiometricPrompt API integration enforces hardware fingerprint, face unlock, or device credential before unlocking the Password Vault or executing cross-device sync.",
                            color = silent.textSecondary,
                            fontSize = 11.sp
                        )

                        Button(
                            onClick = {
                                authenticateAndPerform("Vault Security Check", allowFallbackWhenUnavailable = false) {
                                    Toast.makeText(context, "Biometric Vault Verified & Secure!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = silent.secondaryButtonBackground,
                                contentColor = silent.secondaryButtonContent
                            ),
                            border = BorderStroke(1.dp, silent.secondaryButtonBorder),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.VpnKey, contentDescription = null, tint = silent.secondaryButtonContent, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Test Biometric Authentication",
                                color = silent.secondaryButtonContent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    if (authUiState.showEmailSentModal) {
        EmailSentConfirmationDialog(
            recipientEmail = authUiState.pending2faEmail.ifBlank { emailInput },
            title = authUiState.emailSentTitle,
            detail = authUiState.emailSentDetail,
            resendCooldownSeconds = authUiState.resendCooldownSeconds,
            onContinueToCode = { viewModel.dismissEmailSentModal() }
        )
    }

    if (showFullTermsDialog) {
        FullTermsConditionsDialog(
            confirmLabel = if (pendingRegisterAfterTerms) "Accept & Create Account" else "Accept Terms",
            onAcceptAndClose = {
                val shouldContinueRegister = pendingRegisterAfterTerms
                termsAccepted = true
                pendingRegisterAfterTerms = false
                showFullTermsDialog = false
                if (shouldContinueRegister && emailInput.isNotBlank() && passwordInput.length >= 6) {
                    authenticateAndPerform("Account Authentication") {
                        viewModel.registerUser(emailInput, passwordInput, cloudEndpoint, true, displayNameInput)
                    }
                }
            },
            onDeclineAndClose = {
                termsAccepted = false
                pendingRegisterAfterTerms = false
                showFullTermsDialog = false
            },
            onDismiss = {
                pendingRegisterAfterTerms = false
                showFullTermsDialog = false
            }
        )
    }

    val activeResolutionConflict = activeResolutionConflictId?.let { targetId ->
        syncConflicts.find { it.id == targetId }
    }
    if (activeResolutionConflict != null) {
        SyncConflictResolutionModal(
            conflict = activeResolutionConflict,
            remainingCount = syncConflicts.size,
            isProcessing = isSyncing,
            onResolve = { resolution ->
                val nextConflict = syncConflicts.firstOrNull { it.id != activeResolutionConflict.id }
                viewModel.resolveSyncConflict(activeResolutionConflict.id, resolution)
                activeResolutionConflictId = nextConflict?.id
            },
            onDismiss = { activeResolutionConflictId = null }
        )
    }
}
