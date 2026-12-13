package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.SilentMono
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors

private data class TermsClause(
    val number: String,
    val title: String,
    val body: String
)

private val FULL_TERMS_CLAUSES = listOf(
    TermsClause(
        number = "01",
        title = "Acceptance of Terms & Account Agreement",
        body = "By agreeing to these Terms & Conditions during Silent Sync account creation, you confirm your binding acceptance of these Terms and the Privacy Policy published by Silent Bot LLC. Declining prevents account registration and automated cloud email dispatch."
    ),
    TermsClause(
        number = "02",
        title = "License Grant & Open Distribution",
        body = "Silent Browser is published by Silent Bot LLC under applicable open-source licensing terms (GPL-3.0 where applicable). You receive a non-exclusive license to run, audit, and evaluate the software across Android, Windows Desktop, and the official web portals."
    ),
    TermsClause(
        number = "03",
        title = "2FA Authorization & Security Update Emails",
        body = "Accepting these Terms authorizes Silent Bot LLC to send 6-digit Two-Factor Authentication (2FA) login codes (valid for 15 minutes with a 60-second resend cooldown), registration confirmations, and critical security release briefings from support@silentbrowser.silentbot.online over Hostinger SSL/TLS SMTP."
    ),
    TermsClause(
        number = "04",
        title = "Local-First Privacy & Zero Telemetry",
        body = "Silent Browser does not sell browsing history, build advertising profiles, or collect behavioral telemetry. Outbound HTTP requests enforce Sec-GPC: 1 and DNT: 1 headers, while Password Vault secrets remain encrypted on-device with AES-256-GCM backed by Android Keystore / DPAPI."
    ),
    TermsClause(
        number = "05",
        title = "Cross-Device Sync & Encrypted Backup Portability",
        body = "Synchronized bookmarks and non-sensitive preferences use local-first timestamp conflict resolution (Keep Local, Use Remote, Merge). Offline AES-256-GCM encrypted backup files are hashed locally via SHA-256 for read-only security auditing."
    ),
    TermsClause(
        number = "06",
        title = "Acceptable & Lawful Use",
        body = "You agree to use Silent Browser lawfully and in compliance with the terms of third-party websites you visit. Defensive ad/tracker shields, Punycode protection, and HTTPS upgrades run locally on your device."
    ),
    TermsClause(
        number = "07",
        title = "Disclaimer of Warranties & Liability",
        body = "Silent Browser is provided \"AS IS\" without express or implied warranties of merchantability or fitness for a particular purpose. Silent Bot LLC is not liable for third-party feed or search engine availability or user-misplaced backup passphrases."
    ),
    TermsClause(
        number = "08",
        title = "Support Desk & Contact Information",
        body = "For privacy inquiries, security disclosures, or account assistance, contact Silent Bot LLC at silentbrowser@silentbot.online, support@silentbrowser.silentbot.online, or +1 (530) 481-6886."
    )
)

@Composable
fun FullTermsConditionsDialog(
    confirmLabel: String = "Accept Terms",
    onAcceptAndClose: () -> Unit,
    onDeclineAndClose: () -> Unit,
    onDismiss: () -> Unit
) {
    val silent = MaterialTheme.silentColors
    var visible by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        visible = true
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = silent.cardBackground,
                tonalElevation = 8.dp,
                border = BorderStroke(1.dp, silent.accentSuccess.copy(alpha = 0.38f)),
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .widthIn(max = 580.dp)
                    .heightIn(max = 640.dp)
                    .testTag("full_terms_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    silent.accentSuccess.copy(alpha = 0.08f),
                                    silent.cardBackground,
                                    silent.cardBackground
                                )
                            )
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                color = silent.accentSuccess.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(999.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = silent.accentSuccess,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Silent Bot LLC · Legal Agreement",
                                        color = silent.accentSuccess,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = SilentSans
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Full Terms & Conditions",
                                color = silent.textPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = SilentSans
                            )
                            Text(
                                text = "Effective Nov 28, 2026 · Version 8.0",
                                color = silent.textMuted,
                                fontSize = 11.sp,
                                fontFamily = SilentSans
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("full_terms_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close Full Terms & Conditions",
                                tint = silent.textSecondary
                            )
                        }
                    }

                    HorizontalDivider(color = silent.cardBorder)

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FULL_TERMS_CLAUSES.forEach { clause ->
                            Surface(
                                color = silent.screenBackground,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, silent.cardBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = clause.number,
                                            color = silent.accentSuccess,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentMono
                                        )
                                        Text(
                                            text = clause.title,
                                            color = silent.textPrimary,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = SilentSans
                                        )
                                    }
                                    Text(
                                        text = clause.body,
                                        color = silent.textSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 18.sp,
                                        fontFamily = SilentSans
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = silent.cardBorder)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDeclineAndClose,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("full_terms_decline_button"),
                            border = BorderStroke(1.dp, silent.cardBorder),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "Decline",
                                color = silent.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontFamily = SilentSans,
                                fontSize = 13.sp
                            )
                        }

                        Button(
                            onClick = onAcceptAndClose,
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .testTag("full_terms_accept_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = silent.primaryButtonBackground,
                                contentColor = silent.primaryButtonContent
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = confirmLabel,
                                fontWeight = FontWeight.Bold,
                                fontFamily = SilentSans,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
