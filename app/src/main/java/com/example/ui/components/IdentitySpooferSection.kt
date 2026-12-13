package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.BrowserIdentityState
import com.example.model.RotationMode
import com.example.model.SpoofProfileCatalog
import com.example.model.SpoofProfileId
import com.example.ui.theme.SilentMono
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors

@Composable
fun IdentitySpooferSection(
    state: BrowserIdentityState,
    onSelectProfile: (SpoofProfileId) -> Unit,
    onSelectRotation: (RotationMode) -> Unit,
    onUpdateCustomUserAgent: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val silent = MaterialTheme.silentColors
    var customUaInput by remember(state.customUserAgent) {
        mutableStateOf(
            state.customUserAgent.ifBlank { SpoofProfileCatalog.DEFAULT_CUSTOM_USER_AGENT }
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SpoofProfileCatalog.profiles.forEach { profile ->
            val isActive = profile.id == state.activeProfileId
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("spoof_profile_${profile.id.storageKey}")
                    .clickable(
                        role = Role.RadioButton,
                        onClick = { onSelectProfile(profile.id) }
                    ),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isActive) silent.chipSelectedBorder else silent.cardBorder
                ),
                color = if (isActive) silent.chipSelectedBackground else silent.screenBackground
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = profile.title,
                            color = if (isActive) silent.chipSelectedContent else silent.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = profile.subtitle,
                            color = silent.textMuted,
                            fontSize = 10.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (isActive) {
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusBadge(text = "ACTIVE", color = silent.accentSuccess)
                    }
                }
            }
        }

        if (state.activeProfileId == SpoofProfileId.CUSTOM) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = customUaInput,
                    onValueChange = { customUaInput = it },
                    label = { Text("Custom User-Agent String", color = silent.textSecondary, fontSize = 11.sp) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_user_agent_input"),
                    maxLines = 3,
                    textStyle = TextStyle(
                        color = silent.textPrimary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = silent.accentSuccess,
                        unfocusedBorderColor = silent.cardBorder,
                        focusedContainerColor = silent.screenBackground,
                        unfocusedContainerColor = silent.screenBackground
                    )
                )
                Button(
                    onClick = { onUpdateCustomUserAgent(customUaInput) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("custom_user_agent_apply_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = silent.primaryButtonBackground,
                        contentColor = silent.primaryButtonContent
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Apply Custom User-Agent", fontFamily = SilentSans, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "Orientation & Layout",
            color = silent.accentInfo,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = SilentSans,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RotationMode.entries.forEach { mode ->
                val selected = state.rotationMode == mode
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("rotation_mode_${mode.storageKey}")
                        .clickable(
                            role = Role.Button,
                            onClick = { onSelectRotation(mode) }
                        ),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) silent.chipSelectedBorder else silent.cardBorder
                    ),
                    color = if (selected) silent.chipSelectedBackground else silent.screenBackground
                ) {
                    Column(
                        modifier = Modifier.padding(
                            paddingValues = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) silent.chipSelectedContent else silent.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
