package com.example.ui.components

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AuthSheetMode
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors
import com.example.ui.viewmodel.BrowserViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountAuthModal(
    viewModel: BrowserViewModel
) {
    val authState by viewModel.authUiState.collectAsState()
    val silent = MaterialTheme.silentColors
    var showFullTermsDialog by remember { mutableStateOf(false) }
    var pendingRegisterAfterTerms by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = silent.primaryButtonBackground,
        unfocusedBorderColor = silent.cardBorder,
        focusedTextColor = silent.textPrimary,
        unfocusedTextColor = silent.textPrimary,
        focusedLabelColor = silent.primaryButtonBackground,
        unfocusedLabelColor = silent.textSecondary,
        focusedContainerColor = silent.screenBackground,
        unfocusedContainerColor = silent.screenBackground,
        cursorColor = silent.primaryButtonBackground
    )

    ModalBottomSheet(
        onDismissRequest = { if (!authState.isSubmitting) viewModel.dismissAccountAuthModal() },
        containerColor = silent.topBarSurface,
        contentColor = silent.textPrimary,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .navigationBarsPadding()
                .imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.CloudSync,
                        contentDescription = null,
                        tint = silent.primaryButtonBackground,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (authState.mode == AuthSheetMode.SIGN_IN) {
                                "Sign In to Cloud Sync"
                            } else {
                                "Create Sync Account"
                            },
                            color = silent.textPrimary,
                            fontSize = 17.sp,
                            fontFamily = SilentSans,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Sync bookmarks, history & privacy settings across devices",
                            color = silent.textSecondary,
                            fontFamily = SilentSans,
                            fontSize = 12.sp
                        )
                    }
                }
                IconButton(
                    onClick = { if (!authState.isSubmitting) viewModel.dismissAccountAuthModal() },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("auth_modal_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close authentication modal",
                        tint = silent.textMuted
                    )
                }
            }

            // 3-Step Visual Workflow Indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(silent.cardBackground)
                    .border(1.dp, silent.cardBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val step = if (authState.isAwaiting2fa) 2 else 1
                listOf(1 to "1. Credentials", 2 to "2. Email & 2FA", 3 to "3. Verified").forEach { (idx, label) ->
                    val active = step == idx
                    val completed = step > idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                when {
                                    active -> silent.primaryButtonBackground.copy(alpha = 0.16f)
                                    completed -> silent.badgeSuccessBackground
                                    else -> silent.screenBackground
                                }
                            )
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = when {
                                active -> silent.primaryButtonBackground
                                completed -> silent.accentSuccess
                                else -> silent.textMuted
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Mode Segmented Toggle (SIGN_IN vs CREATE_ACCOUNT)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(silent.cardBackground)
                    .border(1.dp, silent.cardBorder, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    AuthSheetMode.SIGN_IN to "Sign In",
                    AuthSheetMode.CREATE_ACCOUNT to "Create Account"
                ).forEach { (mode, label) ->
                    val selected = authState.mode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) silent.primaryButtonBackground else silent.cardBackground)
                            .clickable(enabled = !authState.isSubmitting && !authState.isAwaiting2fa) {
                                viewModel.setAuthSheetMode(mode)
                            }
                            .testTag(
                                if (mode == AuthSheetMode.SIGN_IN) "auth_mode_signin_tab"
                                else "auth_mode_create_tab"
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) silent.primaryButtonContent else silent.textSecondary,
                            fontSize = 13.sp,
                            fontFamily = SilentSans,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (authState.errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_modal_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = authState.errorMessage ?: "",
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (authState.statusMessage != null) {
                Surface(
                    color = silent.badgeSuccessBackground,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, silent.badgeSuccessBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_modal_status_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            tint = silent.accentSuccess,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = authState.statusMessage ?: "",
                            color = silent.accentSuccess,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (authState.isAwaiting2fa) {
                Surface(
                    color = silent.cardBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, silent.primaryButtonBackground),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_2fa_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "2FA Authorization Code Required",
                            color = silent.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Enter the 6-digit code dispatched to ${authState.pending2faEmail.ifBlank { authState.email }}.",
                            color = silent.textSecondary,
                            fontSize = 12.sp
                        )
                        OutlinedTextField(
                            value = authState.twoFactorCode,
                            onValueChange = { viewModel.updateAuthTwoFactorCode(it) },
                            label = { Text("6-Digit 2FA Code") },
                            singleLine = true,
                            enabled = !authState.isSubmitting,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { viewModel.verifyTwoFactorCode() }
                            ),
                            colors = fieldColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_2fa_code_input")
                        )
                        Button(
                            onClick = { viewModel.verifyTwoFactorCode() },
                            enabled = !authState.isSubmitting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = silent.primaryButtonBackground,
                                contentColor = silent.primaryButtonContent
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("auth_verify_2fa_button")
                        ) {
                            Text(
                                text = if (authState.isSubmitting) "Verifying..." else "Verify 2FA Code",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                        if (authState.resendCooldownSeconds > 0) {
                            LinearProgressIndicator(
                                progress = { authState.resendCooldownSeconds / 60f },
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
                            val resendEnabled = !authState.isSubmitting && authState.resendCooldownSeconds == 0
                            OutlinedButton(
                                onClick = { viewModel.resendTwoFactorCode() },
                                enabled = resendEnabled,
                                border = BorderStroke(
                                    1.dp,
                                    if (resendEnabled) silent.secondaryButtonBorder else silent.cardBorder
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("auth_resend_2fa_button")
                            ) {
                                Text(
                                    text = if (authState.resendCooldownSeconds > 0) {
                                        "Resend (${authState.resendCooldownSeconds}s)"
                                    } else {
                                        "Resend Code"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.cancelAuthTwoFactor() },
                                enabled = !authState.isSubmitting,
                                border = BorderStroke(1.dp, silent.cardBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("auth_cancel_2fa_button")
                            ) {
                                Text("Back", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                if (authState.mode == AuthSheetMode.CREATE_ACCOUNT) {
                    OutlinedTextField(
                        value = authState.displayName,
                        onValueChange = { viewModel.updateAuthDisplayName(it) },
                        label = { Text("Display Name (Optional)") },
                        leadingIcon = {
                            Icon(Icons.Default.Person, contentDescription = null, tint = silent.textMuted)
                        },
                        singleLine = true,
                        enabled = !authState.isSubmitting,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_display_name_input")
                    )
                }

                OutlinedTextField(
                    value = authState.email,
                    onValueChange = { viewModel.updateAuthEmail(it) },
                    label = { Text("Email Address") },
                    leadingIcon = {
                        Icon(Icons.Default.Email, contentDescription = null, tint = silent.textMuted)
                    },
                    singleLine = true,
                    enabled = !authState.isSubmitting,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_email_input")
                )

                OutlinedTextField(
                    value = authState.password,
                    onValueChange = { viewModel.updateAuthPassword(it) },
                    label = { Text("Password (min 6 characters)") },
                    leadingIcon = {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = silent.textMuted)
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { viewModel.toggleAuthPasswordVisibility() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (authState.isPasswordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (authState.isPasswordVisible) "Hide password" else "Show password",
                                tint = silent.textMuted
                            )
                        }
                    },
                    visualTransformation = if (authState.isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    enabled = !authState.isSubmitting,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (authState.mode == AuthSheetMode.CREATE_ACCOUNT) ImeAction.Next else ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (authState.mode == AuthSheetMode.SIGN_IN) {
                                viewModel.submitAccountAuth()
                            }
                        }
                    ),
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auth_password_input")
                )

                if (authState.mode == AuthSheetMode.CREATE_ACCOUNT) {
                    OutlinedTextField(
                        value = authState.confirmPassword,
                        onValueChange = { viewModel.updateAuthConfirmPassword(it) },
                        label = { Text("Confirm Password") },
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = silent.textMuted)
                        },
                        visualTransformation = if (authState.isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        enabled = !authState.isSubmitting,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { viewModel.submitAccountAuth() }
                        ),
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_confirm_password_input")
                    )

                    // Clean inline Terms & Conditions agreement row (no Allow/Unallow box)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !authState.isSubmitting) {
                                viewModel.setAuthTermsAccepted(!authState.termsAccepted)
                            }
                            .padding(end = 6.dp)
                            .testTag("auth_terms_agreement_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = authState.termsAccepted,
                            onCheckedChange = { checked ->
                                viewModel.setAuthTermsAccepted(checked)
                            },
                            enabled = !authState.isSubmitting,
                            colors = CheckboxDefaults.colors(
                                checkedColor = silent.primaryButtonBackground,
                                uncheckedColor = silent.textSecondary,
                                checkmarkColor = silent.primaryButtonContent
                            ),
                            modifier = Modifier.testTag("auth_terms_checkbox")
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
                                .clickable(enabled = !authState.isSubmitting) {
                                    pendingRegisterAfterTerms = false
                                    showFullTermsDialog = true
                                }
                                .padding(horizontal = 4.dp)
                                .testTag("auth_view_full_terms_button"),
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

                Text(
                    text = "Local device records remain your source of truth during cross-device conflict resolution.",
                    color = silent.textMuted,
                    fontSize = 11.sp
                )

                Button(
                    onClick = {
                        if (authState.mode == AuthSheetMode.CREATE_ACCOUNT && !authState.termsAccepted) {
                            val precheckError = com.example.data.model.SyncConflictResolver.validateAuthInput(
                                authState.copy(termsAccepted = true)
                            )
                            if (precheckError == null) {
                                pendingRegisterAfterTerms = true
                                showFullTermsDialog = true
                                return@Button
                            }
                        }
                        viewModel.submitAccountAuth()
                    },
                    enabled = !authState.isSubmitting,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.primaryButtonBackground,
                        contentColor = silent.primaryButtonContent,
                        disabledContainerColor = silent.primaryButtonBackground.copy(alpha = 0.55f),
                        disabledContentColor = silent.primaryButtonContent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("auth_submit_button")
                ) {
                    if (authState.isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = silent.primaryButtonContent
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = if (authState.mode == AuthSheetMode.SIGN_IN) "Sending 2FA Code..." else "Creating Account...",
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans,
                            fontSize = 14.sp
                        )
                    } else {
                        Text(
                            text = if (authState.mode == AuthSheetMode.SIGN_IN) "Sign In (2FA) & Sync" else "Create Account & Sync",
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
        }
    }

    if (authState.showEmailSentModal) {
        EmailSentConfirmationDialog(
            recipientEmail = authState.pending2faEmail.ifBlank { authState.email },
            title = authState.emailSentTitle,
            detail = authState.emailSentDetail,
            resendCooldownSeconds = authState.resendCooldownSeconds,
            onContinueToCode = { viewModel.dismissEmailSentModal() }
        )
    }

    if (showFullTermsDialog) {
        FullTermsConditionsDialog(
            confirmLabel = if (pendingRegisterAfterTerms) "Accept & Create Account" else "Accept Terms",
            onAcceptAndClose = {
                val shouldContinueRegister = pendingRegisterAfterTerms
                viewModel.setAuthTermsAccepted(true)
                pendingRegisterAfterTerms = false
                showFullTermsDialog = false
                if (shouldContinueRegister) {
                    viewModel.submitAccountAuth(termsAcceptedOverride = true)
                }
            },
            onDeclineAndClose = {
                viewModel.setAuthTermsAccepted(false)
                pendingRegisterAfterTerms = false
                showFullTermsDialog = false
            },
            onDismiss = {
                pendingRegisterAfterTerms = false
                showFullTermsDialog = false
            }
        )
    }
}
