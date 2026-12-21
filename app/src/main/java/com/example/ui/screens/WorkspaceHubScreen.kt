package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DevicePresetId
import com.example.model.STANDARD_MAX_THREADS
import com.example.model.StoreMarketplace
import com.example.model.StoreStatus
import com.example.model.WorkspaceRole
import com.example.ui.theme.CyberBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.SilentSans
import com.example.ui.theme.silentColors
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.ScreenDestination

private val ObsidianPanelBg = Color(0xFF080C14)
private val ObsidianCardBg = Color(0xFF0D1422)
private val ObsidianTextPrimary = Color(0xFFE2E8F0)
private val ObsidianTextMuted = Color(0xFF94A3B8)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkspaceHubScreen(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val silent = MaterialTheme.silentColors
    val profiles by viewModel.isolatedProfiles.collectAsState()
    val members by viewModel.workspaceMembers.collectAsState()
    val stores by viewModel.storeIdentities.collectAsState()
    val auditLogs by viewModel.workspaceAuditLogs.collectAsState()
    val threadPool by viewModel.threadPoolState.collectAsState()
    val selectedWorkspace by viewModel.selectedClientWorkspace.collectAsState()
    val notice by viewModel.workspaceNoticeMessage.collectAsState()

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var recalibrateConfirmId by remember { mutableStateOf<String?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonInput by remember { mutableStateOf("") }

    // Create Profile inputs
    var profileNameInput by remember { mutableStateOf("") }
    var profilePreset by remember { mutableStateOf(DevicePresetId.ANDROID_PIXEL) }
    var profileWorkspaceInput by remember { mutableStateOf("Personal Workspace") }
    var profileProxyNote by remember { mutableStateOf("") }

    // Member inputs
    var memberNameInput by remember { mutableStateOf("") }
    var memberEmailInput by remember { mutableStateOf("") }
    var memberRole by remember { mutableStateOf(WorkspaceRole.OPERATOR) }
    var memberWorkspaceInput by remember { mutableStateOf("Personal Workspace") }

    // Store inputs
    var storeNameInput by remember { mutableStateOf("") }
    var storeMarketplace by remember { mutableStateOf(StoreMarketplace.SHOPIFY) }
    var storeUrlInput by remember { mutableStateOf(StoreMarketplace.SHOPIFY.defaultUrl) }
    var storeWorkspaceInput by remember { mutableStateOf("Personal Workspace") }
    var storeProfileId by remember { mutableStateOf("default") }
    var storeStatus by remember { mutableStateOf(StoreStatus.ACTIVE) }

    BackHandler {
        viewModel.navigateTo(ScreenDestination.DASHBOARD)
    }

    val allWorkspaces = remember(profiles, members, stores) {
        buildSet {
            add("all")
            add("Personal Workspace")
            profiles.forEach { add(it.clientWorkspace) }
            members.forEach { add(it.clientWorkspace) }
            stores.forEach { add(it.clientWorkspace) }
        }.toList()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = silent.screenBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Workspace & Isolation Studio",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = SilentSans,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Zero-Drift Fingerprints · ${threadPool.standardMaxThreads} Threads Standard · Optional Proxy",
                            fontSize = 11.sp,
                            color = silent.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = { viewModel.navigateTo(ScreenDestination.DASHBOARD) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("workspace_hub_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Home")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = silent.topBarSurface,
                    titleContentColor = silent.textPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
            ) {
                if (!notice.isNullOrBlank()) {
                    Surface(
                        color = ObsidianPanelBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = notice ?: "",
                                color = CyberCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.clearWorkspaceNotice() }) {
                                Text("OK", color = ObsidianTextPrimary)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    allWorkspaces.forEach { ws ->
                        val active = ws.equals(selectedWorkspace, ignoreCase = true)
                        FilterChip(
                            selected = active,
                            onClick = { viewModel.setWorkspaceFilter(ws) },
                            label = {
                                Text(
                                    text = if (ws == "all") "All Workspaces" else ws,
                                    fontSize = 11.sp
                                )
                            }
                        )
                    }
                }

                TabRow(
                    selectedTabIndex = selectedTabIndex,
                    containerColor = silent.topBarSurface,
                    contentColor = silent.accentInfo
                ) {
                    Tab(
                        selected = selectedTabIndex == 0,
                        onClick = { selectedTabIndex = 0 },
                        modifier = Modifier.testTag("workspace_tab_profiles"),
                        text = { Text("Profiles (${profiles.size})", fontSize = 12.sp, maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTabIndex == 1,
                        onClick = { selectedTabIndex = 1 },
                        modifier = Modifier.testTag("workspace_tab_working_mode"),
                        text = { Text("Team & Audit (${members.size})", fontSize = 12.sp, maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTabIndex == 2,
                        onClick = { selectedTabIndex = 2 },
                        modifier = Modifier.testTag("workspace_tab_multistore"),
                        text = { Text("Multi-Store (${stores.size})", fontSize = 12.sp, maxLines = 1) }
                    )
                }

                when (selectedTabIndex) {
                    0 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Surface(
                                    color = ObsidianPanelBg,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Create Isolated Device Identity",
                                                color = CyberCyan,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Pool: ${threadPool.activeThreads}/$STANDARD_MAX_THREADS Threads",
                                                color = ObsidianTextMuted,
                                                fontSize = 11.sp,
                                                fontFamily = FontFamily.Monospace
                                            )
                                        }

                                        OutlinedTextField(
                                            value = profileNameInput,
                                            onValueChange = { profileNameInput = it },
                                            label = { Text("Profile Name") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            DevicePresetId.entries.forEach { preset ->
                                                FilterChip(
                                                    selected = profilePreset == preset,
                                                    onClick = { profilePreset = preset },
                                                    label = { Text(preset.label, fontSize = 11.sp) }
                                                )
                                            }
                                        }

                                        OutlinedTextField(
                                            value = profileWorkspaceInput,
                                            onValueChange = { profileWorkspaceInput = it },
                                            label = { Text("Client Workspace") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        OutlinedTextField(
                                            value = profileProxyNote,
                                            onValueChange = { profileProxyNote = it },
                                            label = { Text("Optional Proxy Note (user-configured only)") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    if (profileNameInput.isBlank()) {
                                                        Toast.makeText(context, "Enter a profile name", Toast.LENGTH_SHORT).show()
                                                        return@Button
                                                    }
                                                    viewModel.createIsolatedProfile(
                                                        name = profileNameInput,
                                                        presetId = profilePreset,
                                                        clientWorkspace = profileWorkspaceInput,
                                                        proxyNote = profileProxyNote
                                                    )
                                                    profileNameInput = ""
                                                    profileProxyNote = ""
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = CyberCyan,
                                                    contentColor = ObsidianPanelBg
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Create Container", fontWeight = FontWeight.Bold)
                                            }

                                            OutlinedButton(
                                                onClick = { showImportDialog = true },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Import Bundle")
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    val ids = profiles.take(STANDARD_MAX_THREADS).map { it.id }
                                                    viewModel.launchProfilesBatch(ids)
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Batch (${minOf(profiles.size, STANDARD_MAX_THREADS)})")
                                            }
                                        }
                                    }
                                }
                            }

                            items(profiles, key = { it.id }) { prof ->
                                val isMobile = prof.deviceMode.isMobile
                                Surface(
                                    color = ObsidianCardBg,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (prof.accessRevoked) Color(0xFFEF4444) else CyberBlue.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                Icon(
                                                    imageVector = if (isMobile) Icons.Default.PhoneAndroid else Icons.Default.Computer,
                                                    contentDescription = "Profile device mode",
                                                    tint = if (isMobile) CyberCyan else CyberBlue,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column {
                                                    Text(
                                                        text = prof.name,
                                                        color = ObsidianTextPrimary,
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 14.sp
                                                    )
                                                    Text(
                                                        text = "${prof.clientWorkspace} · ${prof.partitionName}",
                                                        color = ObsidianTextMuted,
                                                        fontSize = 11.sp
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(999.dp),
                                                color = if (prof.accessRevoked) Color(0x33EF4444) else Color(0x2200F2FE)
                                            ) {
                                                Text(
                                                    text = if (prof.accessRevoked) "REVOKED" else "ZERO-DRIFT LOCKED",
                                                    color = if (prof.accessRevoked) Color(0xFFFCA5A5) else CyberCyan,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = "Device: ${prof.fingerprint.deviceId} · WebGL: ${prof.fingerprint.webglHash} · Canvas: ${prof.fingerprint.canvasHash}\nTZ: ${prof.fingerprint.timezone} · ${prof.fingerprint.screenWidth}x${prof.fingerprint.screenHeight} @${prof.fingerprint.deviceScaleFactor}x · ${prof.storageFootprintKb} KB",
                                            color = ObsidianTextMuted,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { viewModel.launchIsolatedProfile(prof.id) },
                                                enabled = !prof.accessRevoked,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = CyberCyan,
                                                    contentColor = ObsidianPanelBg
                                                ),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Launch", fontWeight = FontWeight.Bold)
                                            }

                                            OutlinedButton(
                                                onClick = { viewModel.cloneIsolatedProfile(prof.id) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Clone", color = ObsidianTextPrimary)
                                            }

                                            OutlinedButton(
                                                onClick = { viewModel.clearIsolatedProfileCache(prof.id) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Clear Cache", color = ObsidianTextPrimary)
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    val bundle = viewModel.exportProfileBundleJson(prof.id)
                                                    if (!bundle.isNullOrBlank()) {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                        cm.setPrimaryClip(ClipData.newPlainText("Silent Profile Bundle", bundle))
                                                        Toast.makeText(context, "Copied safe JSON bundle to clipboard", Toast.LENGTH_SHORT).show()
                                                    }
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Export JSON", color = ObsidianTextPrimary)
                                            }

                                            OutlinedButton(
                                                onClick = { recalibrateConfirmId = prof.id },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Recalibrate", color = ObsidianTextPrimary)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Surface(
                                    color = ObsidianPanelBg,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Group, contentDescription = null, tint = CyberCyan)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Team Role Assignment & Instant Revoke",
                                                color = CyberCyan,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        OutlinedTextField(
                                            value = memberNameInput,
                                            onValueChange = { memberNameInput = it },
                                            label = { Text("Operator Name") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = memberEmailInput,
                                            onValueChange = { memberEmailInput = it },
                                            label = { Text("Operator Email") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        OutlinedTextField(
                                            value = memberWorkspaceInput,
                                            onValueChange = { memberWorkspaceInput = it },
                                            label = { Text("Client Workspace") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            WorkspaceRole.entries.forEach { r ->
                                                FilterChip(
                                                    selected = memberRole == r,
                                                    onClick = { memberRole = r },
                                                    label = { Text(r.label, fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                        Button(
                                            onClick = {
                                                if (memberNameInput.isBlank() || memberEmailInput.isBlank()) {
                                                    Toast.makeText(context, "Name & email required", Toast.LENGTH_SHORT).show()
                                                    return@Button
                                                }
                                                viewModel.upsertWorkspaceMember(
                                                    displayName = memberNameInput,
                                                    email = memberEmailInput,
                                                    role = memberRole,
                                                    clientWorkspace = memberWorkspaceInput
                                                )
                                                memberNameInput = ""
                                                memberEmailInput = ""
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianPanelBg),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        ) {
                                            Text("Assign Governance Role", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            items(members, key = { it.id }) { m ->
                                Surface(
                                    color = ObsidianCardBg,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, if (m.isRevoked) Color(0xFFEF4444) else CyberBlue.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${m.displayName} (${m.role.label})",
                                                color = ObsidianTextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp
                                            )
                                            Text(
                                                text = "${m.email} · ${m.clientWorkspace}",
                                                color = ObsidianTextMuted,
                                                fontSize = 11.sp
                                            )
                                        }
                                        if (m.isRevoked) {
                                            OutlinedButton(
                                                onClick = { viewModel.restoreWorkspaceMember(m.id) },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Restore", color = CyberCyan)
                                            }
                                        } else {
                                            Button(
                                                onClick = { viewModel.revokeWorkspaceMember(m.id) },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text("Instant Revoke")
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Text(
                                    text = "Audit Log (${auditLogs.size})",
                                    color = silent.accentInfo,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }

                            items(auditLogs.take(40), key = { it.id }) { entry ->
                                Surface(
                                    color = ObsidianPanelBg,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, CyberBlue.copy(alpha = 0.2f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(
                                            text = "${entry.action.storageKey} · ${entry.targetLabel}",
                                            color = CyberCyan,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = entry.detail,
                                            color = ObsidianTextMuted,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Surface(
                                    color = ObsidianPanelBg,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Store, contentDescription = null, tint = CyberCyan)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Multi-Store Identity Isolation",
                                                color = CyberCyan,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }

                                        OutlinedTextField(
                                            value = storeNameInput,
                                            onValueChange = { storeNameInput = it },
                                            label = { Text("Storefront Name") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            StoreMarketplace.entries.forEach { mp ->
                                                FilterChip(
                                                    selected = storeMarketplace == mp,
                                                    onClick = {
                                                        storeMarketplace = mp
                                                        storeUrlInput = mp.defaultUrl
                                                    },
                                                    label = { Text(mp.label, fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = storeUrlInput,
                                            onValueChange = { storeUrlInput = it },
                                            label = { Text("Store Admin URL") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Text("Bind to Isolated Profile:", color = ObsidianTextMuted, fontSize = 11.sp)
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            profiles.forEach { prof ->
                                                FilterChip(
                                                    selected = storeProfileId == prof.id,
                                                    onClick = { storeProfileId = prof.id },
                                                    label = { Text(prof.name, fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            StoreStatus.entries.forEach { st ->
                                                FilterChip(
                                                    selected = storeStatus == st,
                                                    onClick = { storeStatus = st },
                                                    label = { Text(st.label, fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                        OutlinedTextField(
                                            value = storeWorkspaceInput,
                                            onValueChange = { storeWorkspaceInput = it },
                                            label = { Text("Client Workspace") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Button(
                                            onClick = {
                                                if (storeNameInput.isBlank() || storeUrlInput.isBlank()) {
                                                    Toast.makeText(context, "Store name & URL required", Toast.LENGTH_SHORT).show()
                                                    return@Button
                                                }
                                                viewModel.saveMultiStoreIdentity(
                                                    storeName = storeNameInput,
                                                    marketplace = storeMarketplace,
                                                    storeUrl = storeUrlInput,
                                                    clientWorkspace = storeWorkspaceInput,
                                                    profileId = storeProfileId,
                                                    status = storeStatus
                                                )
                                                storeNameInput = ""
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianPanelBg),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        ) {
                                            Text("Bind Storefront Identity", fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            items(stores, key = { it.id }) { st ->
                                Surface(
                                    color = ObsidianCardBg,
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CyberBlue.copy(alpha = 0.4f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = st.storeName,
                                                    color = ObsidianTextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp
                                                )
                                                Text(
                                                    text = "${st.marketplace.label} · ${st.status.label} · Profile: ${st.profileId}",
                                                    color = ObsidianTextMuted,
                                                    fontSize = 11.sp
                                                )
                                            }
                                            IconButton(
                                                onClick = { viewModel.deleteMultiStoreIdentity(st.id) },
                                                modifier = Modifier.size(48.dp)
                                            ) {
                                                Icon(Icons.Default.Delete, contentDescription = "Remove store", tint = ObsidianTextMuted)
                                            }
                                        }
                                        Button(
                                            onClick = { viewModel.launchMultiStoreIdentity(st.id) },
                                            colors = ButtonDefaults.buttonColors(containerColor = CyberCyan, contentColor = ObsidianPanelBg),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Launch Isolated Store Session", fontWeight = FontWeight.Bold)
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

    recalibrateConfirmId?.let { targetId ->
        AlertDialog(
            onDismissRequest = { recalibrateConfirmId = null },
            title = { Text("Recalibrate Hardware Fingerprint?") },
            text = {
                Text(
                    "Silent profiles lock hardware & canvas hashes across sessions to prevent drift detection. Only recalibrate when creating a brand-new clean device identity."
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.recalibrateIsolatedProfile(targetId)
                    recalibrateConfirmId = null
                }) {
                    Text("Recalibrate")
                }
            },
            dismissButton = {
                TextButton(onClick = { recalibrateConfirmId = null }) {
                    Text("Keep Stable")
                }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Safe Profile Bundle (JSON)") },
            text = {
                OutlinedTextField(
                    value = importJsonInput,
                    onValueChange = { importJsonInput = it },
                    label = { Text("Paste silent-browser-profile-bundle-v1 JSON") },
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val ok = viewModel.importProfileBundleJson(importJsonInput)
                    if (ok) {
                        importJsonInput = ""
                        showImportDialog = false
                    } else {
                        Toast.makeText(context, "Invalid JSON bundle format", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("Import")
                }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
